package com.carenest.backend.service.impl;

import com.carenest.backend.service.impl.MedicalRecordParserService.ParsedMedicalData;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Service;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Tạo và đọc file bảng tính Excel (.xlsx) chứa thông tin bệnh án đã phân tách
 * (SpO2, Nhịp tim/Mạch thống nhất theo bpm, tiền sử tim mạch và ngưỡng cảnh báo tính sẵn)
 * để lưu trữ lên fake-gcs-server.
 */
@Service
public class MedicalSheetExportService {
    public static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final int DEFAULT_MIN_HEART_RATE = 50;
    public static final int DEFAULT_MAX_HEART_RATE = 100;
    public static final int DEFAULT_MIN_SPO2 = 94;
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern CELL_REF_PATTERN = Pattern.compile("^([A-Z]+)(\\d+)$");

    public record SheetMetrics(
            String patientName,
            Double spo2,
            Integer averageHeartRate,
            Integer minHeartRate,
            Integer maxHeartRate,
            Integer minSpo2,
            Boolean cardiovascularHistory,
            String cardiovascularNote,
            String diagnosis) {
    }

    public record SuggestedThresholds(
            int minHeartRateSetup,
            int maxHeartRateSetup,
            int minSpo2Setup) {
    }

    public SheetMetrics readMetricsFromXlsx(byte[] xlsxBytes) {
        if (xlsxBytes == null || xlsxBytes.length == 0) {
            return emptySheetMetrics();
        }
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(xlsxBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
                    byte[] xmlBytes = zis.readAllBytes();
                    return parseSheet1Xml(xmlBytes);
                }
            }
        } catch (Exception ignored) {
            return emptySheetMetrics();
        }
        return emptySheetMetrics();
    }

    private static SheetMetrics emptySheetMetrics() {
        return new SheetMetrics(
                null,
                null,
                null,
                DEFAULT_MIN_HEART_RATE,
                DEFAULT_MAX_HEART_RATE,
                DEFAULT_MIN_SPO2,
                false,
                "Không ghi nhận tiền sử bệnh tim mạch",
                null);
    }

    public SuggestedThresholds computeSuggestedThresholds(
            Double spo2,
            Integer averageHeartRate,
            boolean hasCardiovascularHistory) {
        int minSpo2 = spo2 != null
                ? Math.max(70, Math.min(100, (int) Math.round(spo2) - 4))
                : DEFAULT_MIN_SPO2;
        if (averageHeartRate == null) {
            return new SuggestedThresholds(DEFAULT_MIN_HEART_RATE, DEFAULT_MAX_HEART_RATE, minSpo2);
        }
        double lowFactor = hasCardiovascularHistory ? 0.85 : 0.8;
        double highFactor = hasCardiovascularHistory ? 1.2 : 1.3;
        int minHr = Math.max(30, Math.min(200, (int) Math.round(averageHeartRate * lowFactor)));
        int maxHr = Math.max(Math.max(40, minHr + 10), Math.min(250, (int) Math.round(averageHeartRate * highFactor)));
        return new SuggestedThresholds(minHr, maxHr, minSpo2);
    }

    private SheetMetrics parseSheet1Xml(byte[] xmlBytes) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setNamespaceAware(false);
        var doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
        NodeList cells = doc.getElementsByTagName("c");
        Map<String, String> row1 = new HashMap<>();
        Map<String, String> row2 = new HashMap<>();
        for (int i = 0; i < cells.getLength(); i++) {
            Element cell = (Element) cells.item(i);
            String ref = cell.getAttribute("r");
            if (ref == null) {
                continue;
            }
            Matcher m = CELL_REF_PATTERN.matcher(ref);
            if (!m.matches()) {
                continue;
            }
            String col = m.group(1);
            String rowNum = m.group(2);
            String text = cell.getTextContent();
            if (text == null) {
                continue;
            }
            if ("1".equals(rowNum)) {
                row1.put(col, text.trim());
            } else if ("2".equals(rowNum)) {
                row2.put(col, text.trim());
            }
        }

        String colIHeader = row1.getOrDefault("I", "").toLowerCase(Locale.ROOT);
        boolean isLegacyLayout = colIHeader.contains("mạch") && !colIHeader.contains("thấp");

        String patientName = normalizeCellText(row2.get("D"));
        Double spo2 = parseNullableDouble(row2.get("G"));
        if (isLegacyLayout) {
            Integer hr = parseNullableInt(row2.get("H"));
            Integer pulse = parseNullableInt(row2.get("I"));
            Integer avgHr = MedicalRecordParserService.resolveAverageHeartRate(hr, pulse);
            String diagnosis = normalizeCellText(row2.get("M"));
            var cardio = MedicalRecordParserService.detectCardiovascularHistory(diagnosis);
            SuggestedThresholds s = computeSuggestedThresholds(spo2, avgHr, cardio.hasHistory());
            return new SheetMetrics(
                    patientName,
                    spo2,
                    avgHr,
                    s.minHeartRateSetup(),
                    s.maxHeartRateSetup(),
                    s.minSpo2Setup(),
                    cardio.hasHistory(),
                    cardio.note(),
                    diagnosis);
        }

        Integer avgHr = parseNullableInt(row2.get("H"));
        Integer minHr = parseNullableInt(row2.get("I"));
        Integer maxHr = parseNullableInt(row2.get("J"));
        Integer minSpo2 = parseNullableInt(row2.get("K"));
        String diagnosis = normalizeCellText(row2.get("O"));
        String cardioNote = normalizeCellText(row2.get("P"));
        boolean hasCardio = cardioNote != null
                && cardioNote.toLowerCase(Locale.ROOT).startsWith("có tiền sử");
        if (minHr == null || maxHr == null || minSpo2 == null) {
            SuggestedThresholds fallback = computeSuggestedThresholds(spo2, avgHr, hasCardio);
            if (minHr == null) minHr = fallback.minHeartRateSetup();
            if (maxHr == null) maxHr = fallback.maxHeartRateSetup();
            if (minSpo2 == null) minSpo2 = fallback.minSpo2Setup();
        }
        return new SheetMetrics(
                patientName,
                spo2,
                avgHr,
                minHr,
                maxHr,
                minSpo2,
                hasCardio,
                cardioNote != null ? cardioNote : "Không ghi nhận tiền sử bệnh tim mạch",
                diagnosis);
    }

    private static String normalizeCellText(String val) {
        if (val == null || val.isBlank() || "Chưa ghi nhận".equalsIgnoreCase(val.trim())) {
            return null;
        }
        return val.trim();
    }

    private static Double parseNullableDouble(String val) {
        String clean = normalizeCellText(val);
        if (clean == null) return null;
        try {
            return Double.parseDouble(clean.replace(',', '.'));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static Integer parseNullableInt(String val) {
        String clean = normalizeCellText(val);
        if (clean == null) return null;
        try {
            return Integer.parseInt(clean);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public byte[] buildMedicalSheetXlsx(
            String recordId,
            String elderId,
            String originalFileName,
            LocalDateTime uploadedAt,
            ParsedMedicalData data) {
        String uploadedStr = uploadedAt != null ? uploadedAt.format(TS_FMT) : LocalDateTime.now().format(TS_FMT);

        Integer avgHr = data.averageHeartRate();
        SuggestedThresholds suggested = computeSuggestedThresholds(
                data.spo2(), avgHr, data.cardiovascularHistory());
        String cardioNote = (data.cardiovascularNote() != null && !data.cardiovascularNote().isBlank())
                ? data.cardiovascularNote()
                : (data.cardiovascularHistory()
                        ? "Có tiền sử bệnh tim mạch"
                        : "Không ghi nhận tiền sử bệnh tim mạch");

        String spo2Cell = data.spo2() != null ? formatNum(data.spo2()) : "Chưa ghi nhận";
        String avgHrCell = avgHr != null ? String.valueOf(avgHr) : "Chưa ghi nhận";

        List<List<Cell>> sheet1Rows = List.of(
                List.of(
                        str("ID Hồ sơ", true),
                        str("ID Người cao tuổi", true),
                        str("Tên file bệnh án", true),
                        str("Bệnh nhân", true),
                        str("Giới tính", true),
                        str("Năm sinh / Tuổi", true),
                        str("SpO2 (%)", true),
                        str("Nhịp tim trung bình (bpm)", true),
                        str("Nhịp tim thấp (bpm)", true),
                        str("Nhịp tim cao (bpm)", true),
                        str("Ngưỡng SpO2 (%)", true),
                        str("Huyết áp", true),
                        str("Nhịp thở", true),
                        str("Nhiệt độ", true),
                        str("Chẩn đoán", true),
                        str("Tiền sử tim mạch", true),
                        str("Thời điểm tải lên", true)
                ),
                List.of(
                        str(nonNull(recordId), false),
                        str(nonNull(elderId), false),
                        str(nonNull(originalFileName), false),
                        str(orNotRecorded(data.patientName()), false),
                        str(orNotRecorded(data.gender()), false),
                        str(orNotRecorded(data.ageInfo()), false),
                        data.spo2() != null ? num(formatNum(data.spo2())) : str("Chưa ghi nhận", false),
                        avgHr != null ? num(String.valueOf(avgHr)) : str("Chưa ghi nhận", false),
                        num(String.valueOf(suggested.minHeartRateSetup())),
                        num(String.valueOf(suggested.maxHeartRateSetup())),
                        num(String.valueOf(suggested.minSpo2Setup())),
                        str(orNotRecorded(data.bloodPressure()), false),
                        str(orNotRecorded(data.respiratoryRate()), false),
                        str(orNotRecorded(data.temperature()), false),
                        str(orNotRecorded(data.diagnosis()), false),
                        str(cardioNote, false),
                        str(uploadedStr, false)
                )
        );

        List<List<Cell>> sheet2Rows = List.of(
                List.of(str("Hạng mục chỉ số chính", true), str("Giá trị", true), str("Đơn vị", true)),
                List.of(str("SpO2", false), data.spo2() != null ? num(spo2Cell) : str(spo2Cell, false), str("%", false)),
                List.of(str("Nhịp tim trung bình (Mạch)", false), avgHr != null ? num(avgHrCell) : str(avgHrCell, false), str("bpm", false)),
                List.of(str("Nhịp tim thấp (Ngưỡng cảnh báo)", false), num(String.valueOf(suggested.minHeartRateSetup())), str("bpm", false)),
                List.of(str("Nhịp tim cao (Ngưỡng cảnh báo)", false), num(String.valueOf(suggested.maxHeartRateSetup())), str("bpm", false)),
                List.of(str("Ngưỡng SpO2 cảnh báo", false), num(String.valueOf(suggested.minSpo2Setup())), str("%", false)),
                List.of(str("Tiền sử tim mạch", false), str(cardioNote, false), str("", false)),
                List.of(str("Huyết áp", false), str(orNotRecorded(data.bloodPressure()), false), str("mmHg", false)),
                List.of(str("Nhịp thở", false), str(orNotRecorded(data.respiratoryRate()), false), str("lần/phút", false)),
                List.of(str("Nhiệt độ", false), str(orNotRecorded(data.temperature()), false), str("°C", false)),
                List.of(str("Bệnh nhân", false), str(orNotRecorded(data.patientName()), false), str("", false)),
                List.of(str("Chẩn đoán", false), str(orNotRecorded(data.diagnosis()), false), str("", false))
        );

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeEntry(zos, "[Content_Types].xml", contentTypesXml());
            writeEntry(zos, "_rels/.rels", rootRelsXml());
            writeEntry(zos, "xl/workbook.xml", workbookXml());
            writeEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml());
            writeEntry(zos, "xl/styles.xml", stylesXml());
            writeEntry(zos, "xl/worksheets/sheet1.xml", worksheetXml(sheet1Rows));
            writeEntry(zos, "xl/worksheets/sheet2.xml", worksheetXml(sheet2Rows));
            zos.finish();
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tạo file sheet bệnh án (.xlsx)", ex);
        }
    }

    private record Cell(String value, boolean isNumber, boolean isHeader) {
    }

    private static Cell str(String value, boolean isHeader) {
        return new Cell(value == null ? "" : value, false, isHeader);
    }

    private static Cell num(String numericLiteral) {
        return new Cell(numericLiteral, true, false);
    }

    private static String nonNull(String v) {
        return v == null ? "" : v;
    }

    private static String orNotRecorded(String v) {
        return (v == null || v.isBlank()) ? "Chưa ghi nhận" : v;
    }

    private static String formatNum(double value) {
        return value == Math.floor(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static void writeEntry(ZipOutputStream zos, String name, String xml) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(xml.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String contentTypesXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>
                """;
    }

    private static String rootRelsXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>
                """;
    }

    private static String workbookXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="ChiSoBenhAn" sheetId="1" r:id="rId1"/>
                    <sheet name="BaChiSoChinh" sheetId="2" r:id="rId2"/>
                  </sheets>
                </workbook>
                """;
    }

    private static String workbookRelsXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
                  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
                </Relationships>
                """;
    }

    private static String stylesXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <fonts count="2">
                    <font><sz val="11"/><name val="Calibri"/></font>
                    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
                  </fonts>
                  <fills count="3">
                    <fill><patternFill patternType="none"/></fill>
                    <fill><patternFill patternType="gray125"/></fill>
                    <fill><patternFill patternType="solid"><fgColor rgb="FF005C55"/></patternFill></fill>
                  </fills>
                  <borders count="1">
                    <border><left/><right/><top/><bottom/><diagonal/></border>
                  </borders>
                  <cellStyleXfs count="1">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                  </cellStyleXfs>
                  <cellXfs count="2">
                    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
                    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
                  </cellXfs>
                </styleSheet>
                """;
    }

    private static String worksheetXml(List<List<Cell>> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sb.append("  <sheetData>\n");
        for (int r = 0; r < rows.size(); r++) {
            int rowNum = r + 1;
            sb.append("    <row r=\"").append(rowNum).append("\">\n");
            List<Cell> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                String ref = colLetter(c) + rowNum;
                Cell cell = row.get(c);
                String styleAttr = cell.isHeader() ? " s=\"1\"" : "";
                if (cell.isNumber()) {
                    sb.append("      <c r=\"").append(ref).append("\"").append(styleAttr)
                            .append("><v>").append(escapeXml(cell.value())).append("</v></c>\n");
                } else {
                    sb.append("      <c r=\"").append(ref).append("\" t=\"inlineStr\"").append(styleAttr)
                            .append("><is><t>").append(escapeXml(cell.value())).append("</t></is></c>\n");
                }
            }
            sb.append("    </row>\n");
        }
        sb.append("  </sheetData>\n");
        sb.append("</worksheet>\n");
        return sb.toString();
    }

    private static String colLetter(int index) {
        StringBuilder sb = new StringBuilder();
        int n = index;
        while (n >= 0) {
            sb.insert(0, (char) ('A' + (n % 26)));
            n = (n / 26) - 1;
        }
        return sb.toString();
    }

    private static String escapeXml(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&apos;");
                default -> {
                    if (ch >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') {
                        out.append(ch);
                    }
                }
            }
        }
        return out.toString();
    }
}
