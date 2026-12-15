package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.MedicalRecordPreviewResponse;
import java.io.IOException;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

/**
 * Đọc và phân tách thông tin từ tệp hồ sơ bệnh án (PDF), tập trung trích xuất
 * 3 chỉ số chính (SpO2, Nhịp tim, Mạch) cùng thông tin hành chính / sinh hiệu liên quan.
 */
@Slf4j
@Service
public class MedicalRecordParserService {
    private static final Pattern SPO2_PATTERN = Pattern.compile(
            "(?iu)(?:sp\\s*[o0]\\s*2|spo2|độ\\s*bão\\s*hòa\\s*oxy|bão\\s*hòa\\s*oxy)\\s*[:=\\-]?\\s*(\\d{2,3}(?:[.,]\\d+)?)\\s*%?");

    private static final Pattern HEART_RATE_PATTERN = Pattern.compile(
            "(?iu)(?:nhịp\\s*tim|tần\\s*số\\s*tim|\\bhr\\b|heart\\s*rate|ecg[^\\r\\n]{0,80}?tần\\s*số)\\s*[:=\\-]?\\s*(\\d{2,3})(?:\\s*(?:lần/phút|l/p|bpm))?");

    private static final Pattern FALLBACK_FREQ_PATTERN = Pattern.compile(
            "(?iu)tần\\s*số\\s*[:=\\-]?\\s*(\\d{2,3})\\s*(?:lần/phút|l/p|bpm)");

    private static final Pattern PULSE_PATTERN = Pattern.compile(
            "(?iu)(?:\\bmạch\\b|\\bpulse\\b)\\s*[:=\\-]?\\s*(\\d{2,3})(?:\\s*(?:lần/phút|l/p|bpm))?");

    private static final Pattern PATIENT_NAME_PATTERN = Pattern.compile(
            "(?ium)họ\\s*(?:và\\s*)?tên\\s*bệnh\\s*nhân\\s*[:\\-]\\s*([^\\r\\n]+)");

    private static final Pattern GENDER_PATTERN = Pattern.compile(
            "(?ium)giới\\s*tính\\s*[:\\-]\\s*(Nam|Nữ|Khác)");

    private static final Pattern AGE_PATTERN = Pattern.compile(
            "(?ium)(?:(?:năm|ngày)\\s*sinh\\s*[:\\-]\\s*([^\\r\\n]+)|(\\d{2,3}\\s*tuổi))");

    private static final Pattern BIRTH_YEAR_PATTERN = Pattern.compile(
            "(?ium)(?:năm|ngày)\\s*sinh\\s*[:\\-]\\s*(?:\\d{1,2}[/-]\\d{1,2}[/-])?(19\\d{2}|20\\d{2})");

    private static final Pattern FULL_DOB_DMY_PATTERN = Pattern.compile(
            "(?iu)\\b(\\d{1,2})[/-](\\d{1,2})[/-](19\\d{2}|20\\d{2})\\b");

    private static final Pattern ADDRESS_PATTERN = Pattern.compile(
            "(?ium)(?:địa|ðịa)\\s*chỉ\\s*[:\\-]\\s*([^\\r\\n]+)");

    private static final Pattern BLOOD_PRESSURE_PATTERN = Pattern.compile(
            "(?ium)huyết\\s*áp\\s*[:\\-]\\s*(\\d{2,3}\\s*/\\s*\\d{2,3}(?:\\s*mmHg)?)");

    private static final Pattern RESP_RATE_PATTERN = Pattern.compile(
            "(?ium)nhịp\\s*thở\\s*[:\\-]\\s*(\\d{1,3}(?:\\s*lần/phút)?)");

    private static final Pattern TEMP_PATTERN = Pattern.compile(
            "(?ium)nhiệt\\s*độ\\s*[:\\-]\\s*(\\d{2}(?:[.,]\\d)?\\s*(?:°\\s*C|o\\s*C|C)?)");

    private static final Pattern DIAGNOSIS_PATTERN = Pattern.compile(
            "(?ium)(?:chẩn\\s*đoán\\s*xác\\s*định|chẩn\\s*đoán\\s*sơ\\s*bộ|chẩn\\s*đoám\\s*sơ\\s*bộ|chẩn\\s*đoán)\\s*[:\\-]\\s*([^\\r\\n]+)");

    public record ParsedMedicalData(
            String patientName,
            String gender,
            String ageInfo,
            Integer birthYear,
            String address,
            Double spo2,
            Integer heartRate,
            Integer pulse,
            String bloodPressure,
            String respiratoryRate,
            String temperature,
            String diagnosis,
            boolean cardiovascularHistory,
            String cardiovascularNote,
            String extractedSummary) {

        public Integer averageHeartRate() {
            return resolveAverageHeartRate(heartRate, pulse);
        }
    }

    public record CardiovascularAssessment(
            boolean hasHistory,
            String note) {
    }

    private record CardioKeyword(Pattern pattern, String label) {
    }

    private static final List<CardioKeyword> CARDIO_KEYWORDS = List.of(
            new CardioKeyword(Pattern.compile("(?:benh(?:\\s*ly)?|tien\\s*(?:su|can)|mac)\\s+tim\\s*mach"), "Bệnh lý tim mạch"),
            new CardioKeyword(Pattern.compile("\\btmct\\b"), "TMCT"),
            new CardioKeyword(Pattern.compile("\\bsuy\\s*tim\\b"), "Suy tim"),
            new CardioKeyword(Pattern.compile("(?:hoi\\s*chung\\s*)?mach\\s*vanh|\\bvanh\\s*cap\\b"), "Bệnh mạch vành"),
            new CardioKeyword(Pattern.compile("(?:thieu\\s*mau|nhoi\\s*mau)\\s*co\\s*tim|con\\s*dau\\s*that\\s*nguc"), "Thiếu máu / nhồi máu cơ tim"),
            new CardioKeyword(Pattern.compile("roi\\s*loan\\s*nhip|\\brung\\s*nhi\\b|ngoai\\s*tam\\s*thu|block\\s*nhi\\s*that"), "Rối loạn nhịp tim"),
            new CardioKeyword(Pattern.compile("tang\\s*huyet\\s*ap|huyet\\s*ap\\s*cao"), "Tăng huyết áp"),
            new CardioKeyword(Pattern.compile("\\bdot\\s*quy\\b|\\btai\\s*bien\\b"), "Đột quỵ / tai biến"),
            new CardioKeyword(Pattern.compile("van\\s*tim|dat\\s*stent|xo\\s*vua\\s*dong\\s*mach"), "Bệnh van tim / can thiệp mạch"));

    private static final Pattern NEGATED_CARDIO_CLAUSE = Pattern.compile(
            "(?:khong|chua)\\s+(?:co|mac|bi|ghi\\s*nhan|phat\\s*hien)(?:\\s+tien\\s*(?:su|can))?[^,.;\\n]{0,40}");

    public MedicalRecordPreviewResponse parsePreview(byte[] bytes, String contentType) {
        ParsedMedicalData parsed = parse(bytes, contentType);
        String cleanName = sanitizeNameForRegistration(parsed.patientName());
        String normalizedGender = normalizeGenderCode(parsed.gender());
        LocalDate dob = resolveDateOfBirth(parsed.ageInfo(), parsed.birthYear());
        return new MedicalRecordPreviewResponse(
                parsed.patientName(),
                cleanName,
                normalizedGender,
                dob,
                parsed.birthYear(),
                parsed.address(),
                parsed.spo2(),
                parsed.averageHeartRate(),
                parsed.cardiovascularHistory(),
                parsed.cardiovascularNote(),
                parsed.diagnosis(),
                parsed.extractedSummary());
    }

    public static String normalizeGenderCode(String rawGender) {
        if (rawGender == null || rawGender.isBlank()) {
            return null;
        }
        String norm = Normalizer.normalize(rawGender, Normalizer.Form.NFC)
                .trim()
                .toLowerCase(Locale.ROOT);
        if (norm.equals("nam") || norm.equals("male")) {
            return "MALE";
        }
        if (norm.equals("nữ") || norm.equals("nu") || norm.equals("female")) {
            return "FEMALE";
        }
        if (norm.equals("khác") || norm.equals("other")) {
            return "OTHER";
        }
        return null;
    }

    public static String sanitizeNameForRegistration(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            return null;
        }
        String clean = Normalizer.normalize(rawName, Normalizer.Form.NFC)
                .replaceAll("[.]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return clean.length() >= 2 ? clean : null;
    }

    public static LocalDate resolveDateOfBirth(String ageInfo, Integer birthYear) {
        if (ageInfo != null && !ageInfo.isBlank()) {
            Matcher m = FULL_DOB_DMY_PATTERN.matcher(ageInfo);
            if (m.find()) {
                try {
                    int day = Integer.parseInt(m.group(1));
                    int month = Integer.parseInt(m.group(2));
                    int year = Integer.parseInt(m.group(3));
                    return LocalDate.of(year, month, day);
                } catch (DateTimeException | NumberFormatException ignored) {
                    // fallback to birthYear
                }
            }
        }
        if (birthYear != null) {
            return LocalDate.of(birthYear, 1, 1);
        }
        return null;
    }

    public ParsedMedicalData parse(byte[] bytes, String contentType) {
        return parse(bytes, contentType, null);
    }

    public ParsedMedicalData parse(byte[] bytes, String contentType, String extraMedicalNotes) {
        if (bytes == null || bytes.length == 0) {
            return empty("Không có dữ liệu tệp để phân tách", extraMedicalNotes);
        }
        String text = extractText(bytes, contentType);
        if (text.isBlank()) {
            return empty("Tệp hình ảnh hoặc PDF dạng ảnh quét chưa có lớp văn bản trích xuất được", extraMedicalNotes);
        }
        return parseFromText(text, extraMedicalNotes);
    }

    public ParsedMedicalData parseFromText(String rawText) {
        return parseFromText(rawText, null);
    }

    public ParsedMedicalData parseFromText(String rawText, String extraMedicalNotes) {
        String normalized = normalizeText(rawText);

        Double spo2 = parseDoubleInRange(SPO2_PATTERN, normalized, 50.0, 100.0);
        Integer heartRate = parseIntInRange(HEART_RATE_PATTERN, normalized, 25, 250);
        if (heartRate == null) {
            heartRate = parseIntInRange(FALLBACK_FREQ_PATTERN, normalized, 25, 250);
        }
        Integer pulse = parseIntInRange(PULSE_PATTERN, normalized, 25, 250);
        Integer avgHeartRate = resolveAverageHeartRate(heartRate, pulse);

        String patientName = cleanExtractedField(firstGroup(PATIENT_NAME_PATTERN, normalized),
                "\\s+Giới\\s*tính.*|\\s+Năm\\s*sinh.*");
        String gender = firstGroup(GENDER_PATTERN, normalized);
        String ageInfo = firstNonNullGroup(AGE_PATTERN, normalized);
        Integer birthYear = parseIntInRange(BIRTH_YEAR_PATTERN, normalized, 1900, 2030);
        String address = firstGroup(ADDRESS_PATTERN, normalized);
        String bloodPressure = firstGroup(BLOOD_PRESSURE_PATTERN, normalized);
        String respiratoryRate = firstGroup(RESP_RATE_PATTERN, normalized);
        String temperature = firstGroup(TEMP_PATTERN, normalized);
        if (temperature != null) {
            temperature = temperature.replaceAll("(?i)\\s*o\\s*C$", "°C");
        }
        String diagnosis = firstGroup(DIAGNOSIS_PATTERN, normalized);
        if (diagnosis == null) {
            diagnosis = extractSectionLineAfterHeading(normalized, "CHẨN ĐOÁN XÁC ĐỊNH");
        }

        CardiovascularAssessment cardio = detectCardiovascularHistory(normalized, diagnosis, extraMedicalNotes);

        List<String> parts = new ArrayList<>();
        if (patientName != null) {
            parts.add("Bệnh nhân: " + patientName);
        }
        parts.add("SpO2: " + (spo2 != null ? formatDouble(spo2) + "%" : "Chưa ghi nhận"));
        parts.add("Nhịp tim: " + (avgHeartRate != null ? avgHeartRate + " bpm" : "Chưa ghi nhận"));
        if (bloodPressure != null) {
            parts.add("Huyết áp: " + bloodPressure);
        }
        if (respiratoryRate != null) {
            parts.add("Nhịp thở: " + respiratoryRate);
        }
        if (temperature != null) {
            parts.add("Nhiệt độ: " + temperature);
        }
        if (diagnosis != null) {
            parts.add("Chẩn đoán: " + diagnosis);
        }
        if (cardio.hasHistory()) {
            parts.add("Tim mạch: " + cardio.note());
        }

        return new ParsedMedicalData(
                patientName,
                gender,
                ageInfo,
                birthYear,
                address,
                spo2,
                heartRate,
                pulse,
                bloodPressure,
                respiratoryRate,
                temperature,
                diagnosis,
                cardio.hasHistory(),
                cardio.note(),
                String.join(" | ", parts));
    }

    public static Integer resolveAverageHeartRate(Integer heartRate, Integer pulse) {
        if (heartRate != null && pulse != null) {
            return (int) Math.round((heartRate + pulse) / 2.0);
        }
        return heartRate != null ? heartRate : pulse;
    }

    public static CardiovascularAssessment detectCardiovascularHistory(String... sources) {
        Set<String> matchedLabels = new LinkedHashSet<>();
        if (sources != null) {
            for (String src : sources) {
                if (src == null || src.isBlank()) {
                    continue;
                }
                String ascii = stripAccentsLower(src);
                String[] clauses = ascii.split("[,.;\\n]+");
                for (String clause : clauses) {
                    String trimmed = clause.trim();
                    if (trimmed.isEmpty()) {
                        continue;
                    }
                    boolean hasNegation = NEGATED_CARDIO_CLAUSE.matcher(trimmed).find()
                            || Pattern.compile("^(?:khong|chua)\\s+").matcher(trimmed).find();
                    if (hasNegation) {
                        continue;
                    }
                    for (CardioKeyword kw : CARDIO_KEYWORDS) {
                        if (kw.pattern().matcher(trimmed).find()) {
                            matchedLabels.add(kw.label());
                        }
                    }
                }
            }
        }
        if (matchedLabels.isEmpty()) {
            return new CardiovascularAssessment(false, "Không ghi nhận tiền sử bệnh tim mạch");
        }
        return new CardiovascularAssessment(
                true,
                "Có tiền sử bệnh tim mạch (" + String.join(", ", matchedLabels) + ")");
    }

    private static String stripAccentsLower(String input) {
        String nfd = Normalizer.normalize(input, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
        return nfd.toLowerCase(Locale.ROOT)
                .replaceAll("[ \\t\\x0B\\f\\r]+", " ");
    }

    private String extractText(byte[] bytes, String contentType) {
        boolean isPdf = (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("pdf"))
                || (bytes.length >= 4 && bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46);
        if (!isPdf) {
            return "";
        }
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        } catch (IOException ex) {
            log.warn("Không thể đọc nội dung PDF bằng PDFBox: {}", ex.getMessage());
            return "";
        }
    }

    private String normalizeText(String raw) {
        String nfc = Normalizer.normalize(raw, Normalizer.Form.NFC);
        return nfc.replace('\u00A0', ' ')
                .replaceAll("[ \\t\\x0B\\f]+", " ")
                .replaceAll("\\r\\n?", "\n")
                .trim();
    }

    private Double parseDoubleInRange(Pattern pattern, String text, double min, double max) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            String rawNum = matcher.group(1);
            if (rawNum == null) {
                continue;
            }
            try {
                double val = Double.parseDouble(rawNum.replace(',', '.'));
                if (val >= min && val <= max) {
                    return val;
                }
            } catch (NumberFormatException ignored) {
                // ignore and continue searching
            }
        }
        return null;
    }

    private Integer parseIntInRange(Pattern pattern, String text, int min, int max) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            String rawNum = matcher.group(1);
            if (rawNum == null) {
                continue;
            }
            try {
                int val = Integer.parseInt(rawNum.trim());
                if (val >= min && val <= max) {
                    return val;
                }
            } catch (NumberFormatException ignored) {
                // ignore and continue searching
            }
        }
        return null;
    }

    private String firstGroup(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (m.find() && m.group(1) != null) {
            String v = m.group(1).trim();
            return v.isEmpty() ? null : v;
        }
        return null;
    }

    private String firstNonNullGroup(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (m.find()) {
            for (int i = 1; i <= m.groupCount(); i++) {
                if (m.group(i) != null && !m.group(i).isBlank()) {
                    return m.group(i).trim();
                }
            }
        }
        return null;
    }

    private String cleanExtractedField(String value, String stripSuffixRegex) {
        if (value == null) {
            return null;
        }
        String cleaned = value.replaceAll("(?i)" + stripSuffixRegex, "").trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    private String extractSectionLineAfterHeading(String text, String heading) {
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length - 1; i++) {
            if (lines[i].toUpperCase(Locale.ROOT).contains(heading)) {
                String next = lines[i + 1].trim();
                if (!next.isBlank()) {
                    return next;
                }
            }
        }
        return null;
    }

    private static String formatDouble(double val) {
        if (val == Math.floor(val)) {
            return String.valueOf((long) val);
        }
        return String.valueOf(val);
    }

    private ParsedMedicalData empty(String summary, String extraMedicalNotes) {
        CardiovascularAssessment cardio = detectCardiovascularHistory(extraMedicalNotes);
        return new ParsedMedicalData(
                null, null, null, null, null, null, null, null, null, null, null, null,
                cardio.hasHistory(),
                cardio.note(),
                summary);
    }
}
