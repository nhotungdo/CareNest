package com.carenest.backend;

import com.carenest.backend.service.impl.MedicalRecordParserService;
import com.carenest.backend.service.impl.MedicalSheetExportService;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MedicalRecordParserServiceTest {

    private final MedicalRecordParserService parser = new MedicalRecordParserService();
    private final MedicalSheetExportService exporter = new MedicalSheetExportService();

    @Test
    void parsesSamplePdfAndExportsValidXlsxSheet() throws Exception {
        Path samplePdf = Path.of("..", "BỆNH ÁN LÃO KHOA - TMCT PDF.pdf");
        if (Files.exists(samplePdf)) {
            byte[] pdfBytes = Files.readAllBytes(samplePdf);
            var parsed = parser.parse(pdfBytes, "application/pdf");
            assertThat(parsed.patientName()).contains("BÙI VĂN H.");
            assertThat(parsed.gender()).isEqualTo("Nam");
            assertThat(parsed.birthYear()).isEqualTo(1952);
            assertThat(parsed.address()).contains("Long Thành");
            assertThat(parsed.pulse()).isEqualTo(70);
            assertThat(parsed.heartRate()).isEqualTo(66);
            assertThat(parsed.averageHeartRate()).isEqualTo(68);
            assertThat(parsed.cardiovascularHistory()).isTrue();
            assertThat(parsed.bloodPressure()).contains("90/60");
        }

        var fullVitals = parser.parseFromText("""
                Họ tên bệnh nhân: BÙI VĂN H.   Giới tính: Nam   Năm sinh: 1952 (66 tuổi)
                Sinh hiệu: Mạch: 74 lần/phút   Nhịp tim: 78 lần/phút   SpO2: 98%   Huyết áp: 110/70 mmHg
                Chẩn đoán: Theo dõi hội chứng vành cấp
                """);
        assertThat(fullVitals.spo2()).isEqualTo(98.0);
        assertThat(fullVitals.heartRate()).isEqualTo(78);
        assertThat(fullVitals.pulse()).isEqualTo(74);
        assertThat(fullVitals.averageHeartRate()).isEqualTo(76);
        assertThat(fullVitals.cardiovascularHistory()).isTrue();
        assertThat(fullVitals.cardiovascularNote()).contains("Có tiền sử bệnh tim mạch");

        byte[] xlsx = exporter.buildMedicalSheetXlsx(
                "rec-1", "elder-1", "benh-an.pdf", LocalDateTime.of(2026, 12, 14, 1, 50), fullVitals);
        Map<String, String> entries = readZipEntries(xlsx);
        assertThat(entries).containsKeys("[Content_Types].xml", "xl/workbook.xml",
                "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml");
        assertThat(entries.get("xl/worksheets/sheet1.xml"))
                .contains("SpO2 (%)")
                .contains("Nhịp tim trung bình (bpm)")
                .contains("Nhịp tim thấp (bpm)")
                .contains("Nhịp tim cao (bpm)")
                .contains("Tiền sử tim mạch")
                .doesNotContain("Mạch (lần/phút)")
                .contains("98")
                .contains("76")
                .contains("65")
                .contains("91")
                .contains("BÙI VĂN H.");
        assertThat(entries.get("xl/worksheets/sheet2.xml"))
                .contains("SpO2")
                .contains("Nhịp tim trung bình (Mạch)")
                .contains("Nhịp tim thấp (Ngưỡng cảnh báo)")
                .contains("Nhịp tim cao (Ngưỡng cảnh báo)");

        var roundTripCardio = exporter.readMetricsFromXlsx(xlsx);
        assertThat(roundTripCardio.averageHeartRate()).isEqualTo(76);
        assertThat(roundTripCardio.minHeartRate()).isEqualTo(65);
        assertThat(roundTripCardio.maxHeartRate()).isEqualTo(91);
        assertThat(roundTripCardio.minSpo2()).isEqualTo(94);
        assertThat(roundTripCardio.cardiovascularHistory()).isTrue();

        var nonCardio = parser.parseFromText("""
                KHOA TIM MẠCH - LÃO KHOA
                Họ tên bệnh nhân: NGUYỄN VĂN A
                Nhịp tim: 75 bpm   SpO2: 98%
                IV. TIỀN CĂN: Chưa ghi nhận tiền sử bệnh tim mạch, không mắc tăng huyết áp
                V. SƠ LƯỢC CÁC CƠ QUAN:
                - Tim mạch: không đau ngực, không hồi hộp
                Chẩn đoán: Viêm họng cấp
                """);
        assertThat(nonCardio.cardiovascularHistory()).isFalse();
        byte[] normalXlsx = exporter.buildMedicalSheetXlsx(
                "rec-2", "elder-2", "normal.pdf", LocalDateTime.of(2026, 12, 14, 2, 0), nonCardio);
        var roundTripNormal = exporter.readMetricsFromXlsx(normalXlsx);
        assertThat(roundTripNormal.averageHeartRate()).isEqualTo(75);
        assertThat(roundTripNormal.minHeartRate()).isEqualTo(60);
        assertThat(roundTripNormal.maxHeartRate()).isEqualTo(98);
        assertThat(roundTripNormal.minSpo2()).isEqualTo(94);
        assertThat(roundTripNormal.cardiovascularHistory()).isFalse();

        var defaults = exporter.computeSuggestedThresholds(null, null, false);
        assertThat(defaults.minHeartRateSetup()).isEqualTo(50);
        assertThat(defaults.maxHeartRateSetup()).isEqualTo(100);
        assertThat(defaults.minSpo2Setup()).isEqualTo(94);
    }

    private static Map<String, String> readZipEntries(byte[] zipBytes) throws Exception {
        Map<String, String> map = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                map.put(entry.getName(), new String(zis.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return map;
    }
}
