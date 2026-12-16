package com.carenest.backend.service;

import com.carenest.backend.integration.ManagedApiKeyResolver;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Phân tích khung hình Camera bằng Gemini Vision API để phát hiện sớm té ngã, đột quỵ hoặc bất thường khẩn cấp.
 */
@Service
@RequiredArgsConstructor
public class CameraAiVisionService {
    private static final int MAX_FRAME_BYTES = 1_500_000;

    public record CameraAiAnalysisResult(
            boolean geminiEnabled,
            boolean emergency,
            int confidence,
            String reason,
            String engine) {}

    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private ManagedApiKeyResolver keyResolver;

    @Value("${carenest.ai.gemini.api-key:}")
    private String apiKey;

    @Value("${carenest.ai.gemini.model:gemini-2.5-flash}")
    private String model;

    @Value("${carenest.ai.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}")
    private String baseUrl;

    @Value("${carenest.ai.gemini.timeout-seconds:10}")
    private int timeoutSeconds;

    public CameraAiAnalysisResult analyzeFrame(String serialNumber, byte[] jpegBytes) {
        if (jpegBytes == null || jpegBytes.length == 0 || jpegBytes.length > MAX_FRAME_BYTES) {
            return new CameraAiAnalysisResult(false, false, 0, "Khung hình không hợp lệ", "SKIPPED");
        }
        String effectiveKey = keyResolver != null
                ? keyResolver.resolveActiveKey(ManagedApiKeyResolver.PROVIDER_GEMINI, apiKey)
                : (apiKey != null ? apiKey.trim() : "");
        if (effectiveKey == null || effectiveKey.isBlank()) {
            return new CameraAiAnalysisResult(
                    false,
                    false,
                    0,
                    "Chưa cấu hình GEMINI_API_KEY (đang dùng AI chuyển động cục bộ)",
                    "LOCAL_FALLBACK");
        }

        String normalizedModel = (model == null || model.isBlank() || model.contains("3.5"))
                ? "gemini-flash-latest"
                : model.trim();
        Set<String> candidateModels = new LinkedHashSet<>();
        candidateModels.add(normalizedModel);
        candidateModels.add("gemini-2.5-flash-lite");
        candidateModels.add("gemini-2.0-flash");

        String cleanBaseUrl = baseUrl.replaceAll("/+$", "");

        try {
            String base64Img = Base64.getEncoder().encodeToString(jpegBytes);
            String prompt = """
                    Bạn là AI giám sát an toàn người cao tuổi qua Camera (%s).
                    Hãy quan sát bức ảnh này và trả về DUY NHẤT 1 JSON hợp lệ theo mẫu:
                    {"emergency": boolean, "confidence": integer_0_to_100, "reason": "mô tả ngắn bằng tiếng Việt"}
                    Chỉ đặt "emergency": true khi thấy rõ người bị té ngã xuống sàn, nằm bất động bất thường, ôm ngực/đầu nghi đột quỵ hoặc có dấu hiệu nguy hiểm cần cấp cứu.
                    Nếu bình thường hoặc không rõ người gặp nạn, đặt "emergency": false.
                    """.formatted(serialNumber);

            Map<String, Object> payload = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(
                                    Map.of("text", prompt),
                                    Map.of("inline_data", Map.of(
                                            "mime_type", "image/jpeg",
                                            "data", base64Img))))),
                    "generationConfig", Map.of(
                            "temperature", 0.1,
                            "responseMimeType", "application/json"));

            String body = objectMapper.writeValueAsString(payload);
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(Math.max(3, timeoutSeconds)))
                    .build();

            int lastErrorStatus = 0;
            for (String candidateModel : candidateModels) {
                String endpoint = String.format("%s/models/%s:generateContent", cleanBaseUrl, candidateModel);
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(endpoint))
                        .timeout(Duration.ofSeconds(Math.max(5, timeoutSeconds)))
                        .header("Content-Type", "application/json")
                        .header("X-goog-api-key", effectiveKey)
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status >= 200 && status < 300) {
                    JsonNode root = objectMapper.readTree(response.body());
                    String rawText = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
                    String cleaned = rawText
                            .replaceAll("^```json\\s*", "")
                            .replaceAll("^```\\s*", "")
                            .replaceAll("```\\s*$", "")
                            .trim();
                    if (cleaned.isEmpty()) {
                        return new CameraAiAnalysisResult(true, false, 0, "Bình thường", "GEMINI");
                    }
                    JsonNode parsed = objectMapper.readTree(cleaned);
                    boolean emergency = parsed.path("emergency").asBoolean(false);
                    int confidence = Math.max(0, Math.min(100, parsed.path("confidence").asInt(0)));
                    String reason = parsed.path("reason").asText("Bình thường");
                    return new CameraAiAnalysisResult(true, emergency, confidence, reason, "GEMINI");
                }

                lastErrorStatus = status;
                // Thử model dự phòng khi gặp quá tải / giới hạn tần suất / model không khả dụng
                if (status != 503 && status != 429 && status != 404) {
                    break;
                }
            }

            return new CameraAiAnalysisResult(
                    true,
                    false,
                    0,
                    "Gemini API tạm bận (HTTP " + lastErrorStatus + ")",
                    "GEMINI");
        } catch (Exception ex) {
            return new CameraAiAnalysisResult(
                    true,
                    false,
                    0,
                    "Không phân tích được khung hình: " + ex.getMessage(),
                    "GEMINI");
        }
    }
}
