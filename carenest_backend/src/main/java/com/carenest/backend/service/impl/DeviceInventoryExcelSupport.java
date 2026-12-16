package com.carenest.backend.service.impl;

import com.carenest.backend.entity.DeviceInventory;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.enums.DeviceInventoryStatus;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Generates an OpenXML (.xlsx) workbook for device inventory including DB-generated UUID IDs,
 * import timestamps, and elder match timestamps.
 */
public final class DeviceInventoryExcelSupport {
    public static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final Pattern SEQUENTIAL_ELDER_ID =
            Pattern.compile("^e0{7}-0{4}-0{4}-0{4}-0*(\\d+)$", Pattern.CASE_INSENSITIVE);

    private DeviceInventoryExcelSupport() {}

    public static String formatShortUserId(String elderId) {
        if (elderId == null || elderId.isBlank()) {
            return "";
        }
        String clean = elderId.trim().toLowerCase(Locale.ROOT);
        Matcher m = SEQUENTIAL_ELDER_ID.matcher(clean);
        if (m.matches()) {
            try {
                long num = Long.parseLong(m.group(1));
                return String.format("u%03d", num);
            } catch (NumberFormatException ignored) {
                // fall through to deterministic fallback
            }
        }
        if (clean.matches("^u\\d+$")) {
            try {
                return String.format("u%03d", Long.parseLong(clean.substring(1)));
            } catch (NumberFormatException ignored) {
                return clean;
            }
        }
        return String.format("u%03d", Math.floorMod(clean.hashCode(), 900) + 100);
    }

    public static byte[] buildWorkbook(List<DeviceInventory> items) {
        List<List<String>> rows = new ArrayList<>(items.size() + 1);
        rows.add(List.of(
                "Tên thiết bị",
                "Seri",
                "ID thiết bị",
                "Loại",
                "ID hồ sơ người dùng",
                "Tên người dùng",
                "Trạng thái kho",
                "Ngày giờ nhập kho",
                "Thời điểm match"));

        for (DeviceInventory item : items) {
            Elder elder = item.getAssignedElder();
            rows.add(List.of(
                    nonNull(item.getModelName()),
                    nonNull(item.getSerialNumber()),
                    nonNull(item.getId()),
                    item.getDeviceType() != null ? item.getDeviceType().name() : "",
                    elder != null ? formatShortUserId(elder.getId()) : "",
                    elder != null ? nonNull(elder.getFullName()) : "",
                    formatStatus(item.getInventoryStatus()),
                    formatTs(item.getCreatedAt()),
                    formatTs(item.getAssignedAt())));
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeEntry(zos, "[Content_Types].xml", contentTypesXml());
            writeEntry(zos, "_rels/.rels", rootRelsXml());
            writeEntry(zos, "xl/workbook.xml", workbookXml());
            writeEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml());
            writeEntry(zos, "xl/styles.xml", stylesXml());
            writeEntry(zos, "xl/worksheets/sheet1.xml", worksheetXml(rows));
            zos.finish();
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tạo file Excel kho thiết bị", ex);
        }
    }

    private static String formatStatus(DeviceInventoryStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case IN_STOCK -> "Sẵn sàng (Free)";
            case ASSIGNED -> "Đã gán người dùng";
            case MAINTENANCE -> "Bảo trì";
        };
    }

    private static String formatTs(LocalDateTime ts) {
        return ts == null ? "" : TS_FMT.format(ts);
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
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
                    <sheet name="KhoThietBi" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """;
    }

    private static String workbookRelsXml() {
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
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

    private static String worksheetXml(List<List<String>> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sb.append("  <cols>\n");
        int[] widths = {28, 18, 38, 14, 38, 24, 20, 22, 22};
        for (int i = 0; i < widths.length; i++) {
            sb.append("    <col min=\"").append(i + 1).append("\" max=\"").append(i + 1)
                    .append("\" width=\"").append(widths[i]).append("\" customWidth=\"1\"/>\n");
        }
        sb.append("  </cols>\n");
        sb.append("  <sheetData>\n");
        for (int r = 0; r < rows.size(); r++) {
            int rowNum = r + 1;
            String styleAttr = r == 0 ? " s=\"1\"" : "";
            sb.append("    <row r=\"").append(rowNum).append("\">\n");
            List<String> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                String ref = colLetter(c) + rowNum;
                sb.append("      <c r=\"").append(ref).append("\" t=\"inlineStr\"").append(styleAttr)
                        .append("><is><t>").append(escapeXml(row.get(c))).append("</t></is></c>\n");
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
