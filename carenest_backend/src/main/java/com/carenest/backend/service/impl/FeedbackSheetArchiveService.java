package com.carenest.backend.service.impl;

import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ResourceNotFoundException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Lưu trữ lịch sử feedback vào bảng tính Excel (.xlsx) trên Docker fake-gcs-server
 * trước khi xóa khỏi database.
 *
 * <p>Cấu trúc 7 cột theo yêu cầu:
 * ID | Loại feedback | ID người feedback | Tên người feedback | Chi tiết | Tình trạng | Người xử lý (Vai trò)
 */
@Service
@RequiredArgsConstructor
public class FeedbackSheetArchiveService {
    public static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final String ARCHIVE_OBJECT_KEY = "feedbacks/feedback_archive.xlsx";
    public static final String ARCHIVE_FILE_NAME = "feedback_archive.xlsx";

    private static final Pattern CELL_REF_PATTERN = Pattern.compile("^([A-Z]+)(\\d+)$");
    private final FeedbackArchiveStorage storage;
    private final Object lock = new Object();

    public record FeedbackArchiveRow(
            String id,
            String feedbackType,
            String senderId,
            String senderName,
            String details,
            String statusLabel,
            String handlerWithRole) {
    }

    public String appendFeedback(FeedbackArchiveRow newRow) {
        synchronized (lock) {
            List<FeedbackArchiveRow> rows = readExistingRowsFromStorage();
            List<FeedbackArchiveRow> updated = new ArrayList<>(rows.size() + 1);
            boolean replaced = false;
            for (FeedbackArchiveRow existing : rows) {
                if (existing.id() != null && existing.id().equals(newRow.id())) {
                    updated.add(newRow);
                    replaced = true;
                } else {
                    updated.add(existing);
                }
            }
            if (!replaced) {
                updated.add(newRow);
            }
            byte[] xlsxBytes = buildXlsx(updated);
            return storage.store(ARCHIVE_OBJECT_KEY, XLSX_CONTENT_TYPE, xlsxBytes);
        }
    }

    public byte[] downloadArchiveSheet() {
        try {
            byte[] bytes = storage.download(ARCHIVE_OBJECT_KEY);
            if (bytes != null && bytes.length > 0) {
                return bytes;
            }
        } catch (ResourceNotFoundException ignored) {
            // Chưa có dòng nào được lưu -> trả về file mẫu chỉ có dòng tiêu đề.
        }
        return buildXlsx(List.of());
    }

    public String bucketName() {
        return storage.bucketName();
    }

    public static String formatFeedbackCategory(FeedbackCategory category) {
        if (category == null) {
            return "AI/Hệ thống";
        }
        return switch (category) {
            case AI -> "AI/Hệ thống (AI)";
            case SYSTEM -> "AI/Hệ thống (Hệ thống)";
            case CAREGIVER -> "Dịch vụ (Người chăm sóc)";
            case DEVICE_REQUEST -> "Dịch vụ (Thiết bị)";
        };
    }

    public static String formatStatus(FeedbackStatus status) {
        if (status == FeedbackStatus.RESOLVED || status == FeedbackStatus.REVIEWED) {
            return "Đã xử lý";
        }
        return "Chưa xử lý";
    }

    public static String formatHandlerWithRole(String handlerName, UserRole role) {
        String cleanName = (handlerName == null || handlerName.isBlank()) ? "Không rõ" : handlerName.trim();
        if (role == null) {
            return cleanName;
        }
        String roleLabel = switch (role) {
            case ADMIN -> "Admin";
            case MANAGER -> "Manager";
            case STAFF -> "Staff";
            case FAMILY_MEMBER -> "Người giám hộ";
            case CAREGIVER -> "Người chăm sóc";
            case ELDER -> "Người cao tuổi";
        };
        return cleanName + " (" + roleLabel + ")";
    }

    public List<FeedbackArchiveRow> readRowsFromXlsx(byte[] xlsxBytes) {
        if (xlsxBytes == null || xlsxBytes.length == 0) {
            return List.of();
        }
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(xlsxBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
                    return parseSheet1Xml(zis.readAllBytes());
                }
            }
        } catch (Exception ignored) {
            return List.of();
        }
        return List.of();
    }

    private List<FeedbackArchiveRow> readExistingRowsFromStorage() {
        try {
            byte[] existingBytes = storage.download(ARCHIVE_OBJECT_KEY);
            return readRowsFromXlsx(existingBytes);
        } catch (ResourceNotFoundException ex) {
            return List.of();
        }
    }

    private List<FeedbackArchiveRow> parseSheet1Xml(byte[] xmlBytes) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setNamespaceAware(false);
        var doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
        NodeList cells = doc.getElementsByTagName("c");
        Map<Integer, Map<String, String>> byRow = new LinkedHashMap<>();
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
            int rowNum = Integer.parseInt(m.group(2));
            if (rowNum < 2) {
                continue;
            }
            String text = cell.getTextContent();
            byRow.computeIfAbsent(rowNum, k -> new LinkedHashMap<>())
                    .put(col, text == null ? "" : text);
        }

        List<FeedbackArchiveRow> result = new ArrayList<>(byRow.size());
        for (Map<String, String> rowMap : byRow.values()) {
            String id = rowMap.getOrDefault("A", "");
            if (id.isBlank() && rowMap.getOrDefault("E", "").isBlank()) {
                continue;
            }
            result.add(new FeedbackArchiveRow(
                    id,
                    rowMap.getOrDefault("B", ""),
                    rowMap.getOrDefault("C", ""),
                    rowMap.getOrDefault("D", ""),
                    rowMap.getOrDefault("E", ""),
                    rowMap.getOrDefault("F", ""),
                    rowMap.getOrDefault("G", "")));
        }
        return result;
    }

    public byte[] buildXlsx(List<FeedbackArchiveRow> dataRows) {
        List<List<Cell>> sheetRows = new ArrayList<>(dataRows.size() + 1);
        sheetRows.add(List.of(
                str("ID", true),
                str("Loại feedback", true),
                str("ID người feedback", true),
                str("Tên người feedback", true),
                str("Chi tiết", true),
                str("Tình trạng", true),
                str("Người xử lý (Vai trò)", true)
        ));
        for (FeedbackArchiveRow row : dataRows) {
            sheetRows.add(List.of(
                    str(row.id(), false),
                    str(row.feedbackType(), false),
                    str(row.senderId(), false),
                    str(row.senderName(), false),
                    str(row.details(), false),
                    str(row.statusLabel(), false),
                    str(row.handlerWithRole(), false)
            ));
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            writeEntry(zos, "[Content_Types].xml", contentTypesXml());
            writeEntry(zos, "_rels/.rels", rootRelsXml());
            writeEntry(zos, "xl/workbook.xml", workbookXml());
            writeEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml());
            writeEntry(zos, "xl/styles.xml", stylesXml());
            writeEntry(zos, "xl/worksheets/sheet1.xml", worksheetXml(sheetRows));
            zos.finish();
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Không thể tạo file sheet lưu trữ feedback (.xlsx)", ex);
        }
    }

    private record Cell(String value, boolean isHeader) {
    }

    private static Cell str(String value, boolean isHeader) {
        return new Cell(value == null ? "" : value, isHeader);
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
                    <sheet name="FeedbackArchive" sheetId="1" r:id="rId1"/>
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

    private static String worksheetXml(List<List<Cell>> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">\n");
        sb.append("  <cols>\n");
        sb.append("    <col min=\"1\" max=\"1\" width=\"38\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"2\" max=\"2\" width=\"28\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"3\" max=\"3\" width=\"38\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"4\" max=\"4\" width=\"26\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"5\" max=\"5\" width=\"54\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"6\" max=\"6\" width=\"16\" customWidth=\"1\"/>\n");
        sb.append("    <col min=\"7\" max=\"7\" width=\"30\" customWidth=\"1\"/>\n");
        sb.append("  </cols>\n");
        sb.append("  <sheetData>\n");
        for (int r = 0; r < rows.size(); r++) {
            int rowNum = r + 1;
            sb.append("    <row r=\"").append(rowNum).append("\">\n");
            List<Cell> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                String ref = colLetter(c) + rowNum;
                Cell cell = row.get(c);
                String styleAttr = cell.isHeader() ? " s=\"1\"" : "";
                sb.append("      <c r=\"").append(ref).append("\" t=\"inlineStr\"").append(styleAttr)
                        .append("><is><t>").append(escapeXml(cell.value())).append("</t></is></c>\n");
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
