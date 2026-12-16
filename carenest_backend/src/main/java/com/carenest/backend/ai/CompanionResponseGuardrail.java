package com.carenest.backend.ai;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Post-generation guardrail enforcing NestCare AI Plan Section 2 & 9:
 * - Maximum 2 short sentences per turn (watch screen & speaker friendly).
 * - Zero medical diagnosis, drug names, or dosage recommendations.
 */
@Component
public class CompanionResponseGuardrail {
    private static final Pattern SENTENCE_SPLIT = Pattern.compile("[^.!?]+[.!?]?");
    private static final Pattern AM_OR_PM_RANGE = Pattern.compile(
            "(?i)\\b(\\d{1,2})(?::(\\d{2}))?\\s*(?:giờ\\s*)?(?:am\\s*(?:or|hoặc|hay|/)\\s*pm|pm\\s*(?:or|hoặc|hay|/)\\s*am)\\b");
    private static final Pattern SINGLE_AM_PM = Pattern.compile(
            "(?i)\\b(\\d{1,2})(?::(\\d{2}))?\\s*(?:giờ\\s*)?(am|pm)\\b");
    private static final Pattern BARE_AM_OR_PM = Pattern.compile(
            "(?i)\\b(?:am\\s*(?:or|hoặc|hay|/)\\s*pm|pm\\s*(?:or|hoặc|hay|/)\\s*am)\\b");
    private static final List<String> FORBIDDEN_MEDICAL_TERMS = List.of(
            "chẩn đoán", "kê đơn", "uống paracetamol", "paracetamol", "ibuprofen",
            "kháng sinh", "aspirin", "liều lượng", "uống 2 viên", "uống 1 viên",
            "bị bệnh tiểu đường", "bị cao huyết áp", "bị đột quỵ", "bị suy tim", "mg"
    );

    public String sanitize(String rawReply, String elderHonorific, String aiSelfPronoun) {
        String honorific = (elderHonorific == null || elderHonorific.isBlank()) ? "bác" : elderHonorific.trim();
        String pronoun = (aiSelfPronoun == null || aiSelfPronoun.isBlank()) ? "cháu" : aiSelfPronoun.trim();

        if (rawReply == null || rawReply.isBlank()) {
            return "Dạ, " + pronoun.toLowerCase(Locale.ROOT) + " đang nghe " + honorific.toLowerCase(Locale.ROOT)
                    + " đây ạ. " + honorific + " kể thêm đi ạ?";
        }

        String cleaned = normalizeVietnameseTime(rawReply.replaceAll("\\s+", " ").trim());
        if (containsMedicalViolation(cleaned)) {
            return "Dạ, chuyện này " + honorific.toLowerCase(Locale.ROOT)
                    + " nên báo cho con cháu hoặc bác sĩ xem giúp nhé. "
                    + honorific + " có muốn " + pronoun.toLowerCase(Locale.ROOT) + " nhắn người thân không ạ?";
        }

        return limitToTwoSentences(cleaned);
    }

    /** Chuyển mọi ký hiệu giờ AM/PM tiếng Anh sang thuần Việt (sáng/trưa/chiều/tối). */
    public String normalizeVietnameseTime(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String out = AM_OR_PM_RANGE.matcher(text).replaceAll(m -> {
            String hour = m.group(1);
            String min = m.group(2);
            String minPart = (min != null && !"00".equals(min)) ? (" " + Integer.parseInt(min) + " phút") : "";
            return hour + " giờ" + minPart + " sáng hoặc chiều";
        });
        out = SINGLE_AM_PM.matcher(out).replaceAll(m -> {
            int hour = Integer.parseInt(m.group(1));
            String min = m.group(2);
            String ampm = m.group(3).toLowerCase(Locale.ROOT);
            String period;
            if ("am".equals(ampm)) {
                period = (hour == 12) ? "đêm" : (hour == 11 ? "trưa" : "sáng");
            } else {
                period = (hour == 12) ? "trưa" : (hour >= 6 && hour <= 11 ? "tối" : "chiều");
            }
            String minPart = (min != null && !"00".equals(min)) ? (" " + Integer.parseInt(min) + " phút") : "";
            return hour + " giờ" + minPart + " " + period;
        });
        return BARE_AM_OR_PM.matcher(out).replaceAll("sáng hoặc chiều");
    }

    public boolean containsMedicalViolation(String text) {
        if (text == null) {
            return false;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String term : FORBIDDEN_MEDICAL_TERMS) {
            if (lower.contains(term)) {
                return true;
            }
        }
        return false;
    }

    public String limitToTwoSentences(String text) {
        Matcher matcher = SENTENCE_SPLIT.matcher(text);
        StringBuilder sb = new StringBuilder();
        int count = 0;
        while (matcher.find() && count < 2) {
            String part = matcher.group().trim();
            if (!part.isEmpty()) {
                if (!sb.isEmpty()) {
                    sb.append(' ');
                }
                sb.append(part);
                count++;
            }
        }
        return sb.isEmpty() ? text : sb.toString();
    }
}
