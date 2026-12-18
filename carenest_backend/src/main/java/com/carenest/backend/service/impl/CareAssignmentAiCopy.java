package com.carenest.backend.service.impl;

import com.carenest.backend.entity.AiCompanionSetting;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.integration.gemini.GeminiClient;
import java.time.format.DateTimeFormatter;

final class CareAssignmentAiCopy {
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM");

    private CareAssignmentAiCopy() {}

    static String buildWatchVoicePrompt(
            GeminiClient geminiClient,
            AiCompanionSetting setting,
            Elder elder,
            ServiceRequest request,
            String honorific,
            String pronoun,
            String caregiverName,
            String serviceName,
            String timeText) {
        String fallback = "Dạ " + honorific + " ơi, nhân viên chăm sóc " + caregiverName
                + " đã nhận lịch " + serviceName + " lúc " + timeText + " cho " + honorific + " rồi ạ.";
        if (geminiClient == null) {
            return fallback;
        }
        String companionName = textOrDefault(setting != null ? setting.getCompanionName() : null, "CareNest AI");
        String elderName = textOrDefault(elder != null ? elder.getFullName() : null, honorific);
        String systemPrompt = String.format(
                "Bạn là %s, trợ lý giọng nói trên đồng hồ thông minh cho người cao tuổi %s. "
                        + "Hãy xưng '%s' và gọi người cao tuổi là '%s'. "
                        + "Viết ĐÚNG 1 thông báo nói tiếng Việt ấm áp, lễ phép, rõ ràng (1 đến 2 câu, dưới 45 từ) "
                        + "báo cho %s yên tâm rằng nhân viên chăm sóc đã xác nhận nhận lịch. "
                        + "Không dùng markdown, không dùng ký tự đặc biệt, không emoji.",
                companionName, elderName, pronoun, honorific, honorific);
        String userMessage = String.format(
                "Người cao tuổi: %s (%s). Nhân viên chăm sóc đã nhận lịch: %s. Dịch vụ: %s. Thời gian: %s.%s",
                elderName,
                honorific,
                caregiverName,
                serviceName,
                timeText,
                locationSuffix(request));
        return generateWithFallback(geminiClient, systemPrompt, userMessage, fallback, 260);
    }

    static String buildFamilyNotificationTitle(Caregiver caregiver) {
        String caregiverName = textOrDefault(caregiver != null ? caregiver.getFullName() : null, "Nhân viên chăm sóc");
        return truncate("AI xác nhận: " + caregiverName + " đã nhận lịch", 200);
    }

    static String buildFamilyNotificationBody(
            GeminiClient geminiClient,
            ServiceRequest request,
            Caregiver caregiver) {
        Elder elder = request != null ? request.getElder() : null;
        String elderName = textOrDefault(elder != null ? elder.getFullName() : null, "người thân");
        String caregiverName = textOrDefault(caregiver != null ? caregiver.getFullName() : null, "nhân viên chăm sóc");
        String serviceName = textOrDefault(request != null ? request.getServiceName() : null, "chăm sóc");
        String timeText = (request != null && request.getRequestedTime() != null)
                ? request.getRequestedTime().format(DATE_TIME_FMT)
                : "sắp tới";
        String fallback = "Trợ lý AI CareNest thông báo: Nhân viên " + caregiverName
                + " đã xác nhận nhận lịch " + serviceName + " cho " + elderName
                + " vào lúc " + timeText + ". Đồng hồ của " + elderName + " cũng đã được gửi lời nhắc.";
        if (geminiClient == null) {
            return truncate(fallback, 580);
        }
        String systemPrompt = "Bạn là Trợ lý AI CareNest gửi thông báo ngắn gọn, tin cậy cho người thân gia đình "
                + "sau khi nhân viên chăm sóc bấm xác nhận nhận lịch. "
                + "Viết 1 đến 2 câu tiếng Việt tự nhiên, rõ tên nhân viên, dịch vụ, thời gian và tên người cao tuổi, "
                + "nhắc nhẹ rằng hệ thống đã đồng bộ nhắc đồng hồ. Không dùng markdown, không emoji.";
        String userMessage = String.format(
                "Người cao tuổi: %s. Nhân viên chăm sóc: %s. Dịch vụ: %s. Thời gian: %s.%s",
                elderName,
                caregiverName,
                serviceName,
                timeText,
                locationSuffix(request));
        return generateWithFallback(geminiClient, systemPrompt, userMessage, fallback, 580);
    }

    private static String textOrDefault(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }

    private static String locationSuffix(ServiceRequest request) {
        if (request == null || request.getServiceAddress() == null || request.getServiceAddress().isBlank()) {
            return "";
        }
        return " Địa điểm: " + request.getServiceAddress().trim() + ".";
    }

    private static String generateWithFallback(
            GeminiClient geminiClient,
            String systemPrompt,
            String userMessage,
            String fallback,
            int maxChars) {
        try {
            String reply = geminiClient.generateReply(systemPrompt, userMessage, null);
            if (reply == null || reply.isBlank() || GeminiClient.isFallbackReply(reply)) {
                return truncate(fallback, maxChars);
            }
            String cleaned = reply
                    .replaceAll("[*_`#]+", "")
                    .replaceAll("\\s+", " ")
                    .trim();
            if ((cleaned.startsWith("\"") && cleaned.endsWith("\""))
                    || (cleaned.startsWith("'") && cleaned.endsWith("'"))) {
                cleaned = cleaned.substring(1, cleaned.length() - 1).trim();
            }
            return cleaned.isBlank() ? truncate(fallback, maxChars) : truncate(cleaned, maxChars);
        } catch (RuntimeException ex) {
            return truncate(fallback, maxChars);
        }
    }

    private static String truncate(String value, int maxChars) {
        if (value == null || value.length() <= maxChars) {
            return value;
        }
        return value.substring(0, Math.max(0, maxChars - 3)).trim() + "...";
    }
}
