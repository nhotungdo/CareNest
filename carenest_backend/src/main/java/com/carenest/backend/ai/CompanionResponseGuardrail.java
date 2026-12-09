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

        String cleaned = rawReply.replaceAll("\\s+", " ").trim();
        if (containsMedicalViolation(cleaned)) {
            return "Dạ, chuyện này " + honorific.toLowerCase(Locale.ROOT)
                    + " nên báo cho con cháu hoặc bác sĩ xem giúp nhé. "
                    + honorific + " có muốn " + pronoun.toLowerCase(Locale.ROOT) + " nhắn người thân không ạ?";
        }

        return limitToTwoSentences(cleaned);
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
