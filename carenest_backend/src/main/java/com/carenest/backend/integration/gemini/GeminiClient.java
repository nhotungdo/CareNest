package com.carenest.backend.integration.gemini;

import com.carenest.backend.integration.ManagedApiKeyResolver;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

@Slf4j
@Component
public class GeminiClient {
    public static final String FALLBACK_MISSING_KEY =
            "Dạ con nghe rõ rồi ạ. Bác cứ yên tâm nghỉ ngơi, cần gì bác cứ gọi con nhé!";
    public static final String FALLBACK_UNAVAILABLE =
            "Dạ con đang lắng nghe bác đây ạ.";
    private static final Pattern TIMESTAMP_ONLY_PATTERN = Pattern.compile("^\\d{1,2}:\\d{2}$");

    public static boolean isFallbackReply(String reply) {
        return FALLBACK_MISSING_KEY.equals(reply) || FALLBACK_UNAVAILABLE.equals(reply);
    }

    public record ProbeResult(boolean success, int statusCode, long latencyMs, String message) {
    }

    private final RestClient restClient;
    private final String apiKey;
    private final String defaultModel;
    private final ManagedApiKeyResolver keyResolver;

    public GeminiClient(
            RestClient.Builder restClientBuilder,
            String baseUrl,
            String apiKey,
            String defaultModel,
            int timeoutSeconds) {
        this(restClientBuilder, baseUrl, apiKey, defaultModel, timeoutSeconds, null);
    }

    @Autowired
    public GeminiClient(
            RestClient.Builder restClientBuilder,
            @Value("${carenest.ai.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            @Value("${carenest.ai.gemini.api-key:}") String apiKey,
            @Value("${carenest.ai.gemini.model:gemini-3.5-flash-lite}") String defaultModel,
            @Value("${carenest.ai.gemini.timeout-seconds:10}") int timeoutSeconds,
            @Nullable ManagedApiKeyResolver keyResolver) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(timeoutSeconds));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.restClient = restClientBuilder
                .requestFactory(factory)
                .baseUrl(baseUrl)
                .build();
        this.apiKey = apiKey;
        this.defaultModel = defaultModel;
        this.keyResolver = keyResolver;
    }

    public String resolveEffectiveApiKey() {
        return keyResolver != null
                ? keyResolver.resolveActiveKey(ManagedApiKeyResolver.PROVIDER_GEMINI, apiKey)
                : (apiKey != null ? apiKey.trim() : "");
    }

    @SuppressWarnings("unchecked")
    public ProbeResult testConnection(String overrideApiKey) {
        String keyToUse = (overrideApiKey != null && !overrideApiKey.isBlank())
                ? overrideApiKey.trim()
                : resolveEffectiveApiKey();
        if (keyToUse.isBlank()) {
            return new ProbeResult(false, 0, 0, "Chưa cấu hình GEMINI_API_KEY.");
        }
        long start = System.currentTimeMillis();
        try {
            Map<String, Object> response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/models")
                            .queryParam("pageSize", 5)
                            .queryParam("key", keyToUse)
                            .build())
                    .retrieve()
                    .body(Map.class);
            long elapsed = System.currentTimeMillis() - start;
            if (response != null && response.containsKey("models")) {
                return new ProbeResult(
                        true,
                        200,
                        elapsed,
                        "Kết nối Gemini API thành công (HTTP 200 · " + elapsed + "ms)");
            }
            return new ProbeResult(
                    true,
                    200,
                    elapsed,
                    "Gemini API phản hồi hợp lệ (HTTP 200 · " + elapsed + "ms)");
        } catch (RestClientResponseException ex) {
            long elapsed = System.currentTimeMillis() - start;
            int status = ex.getStatusCode().value();
            if (status == 429) {
                return new ProbeResult(
                        true,
                        status,
                        elapsed,
                        "Khóa Gemini hợp lệ nhưng tạm vượt hạn mức quota (HTTP 429 · " + elapsed + "ms)");
            }
            return new ProbeResult(
                    false,
                    status,
                    elapsed,
                    "Gemini từ chối khóa (HTTP " + status + "): " + summarizeErrorBody(ex.getResponseBodyAsString()));
        } catch (Exception ex) {
            long elapsed = System.currentTimeMillis() - start;
            return new ProbeResult(
                    false,
                    0,
                    elapsed,
                    "Lỗi kết nối tới Gemini API: " + ex.getMessage());
        }
    }

    private static String summarizeErrorBody(String body) {
        if (body == null || body.isBlank()) {
            return "Không có chi tiết lỗi";
        }
        String flat = body.replaceAll("\\s+", " ").trim();
        return flat.length() > 140 ? flat.substring(0, 140) + "..." : flat;
    }

    @SuppressWarnings("unchecked")
    public String generateReply(String systemPrompt, String userMessage, String modelOverride) {
        String effectiveKey = resolveEffectiveApiKey();
        if (effectiveKey == null || effectiveKey.isBlank()) {
            return FALLBACK_MISSING_KEY;
        }
        String model = resolveModel(modelOverride);
        Map<String, Object> body = Map.of(
                "system_instruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userMessage)))),
                "generationConfig", Map.of("temperature", 0.6, "maxOutputTokens", 180)
        );
        try {
            Map<String, Object> response = restClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/models/{model}:generateContent")
                            .queryParam("key", effectiveKey)
                            .build(model))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            String text = extractCandidateText(response);
            return text != null && !text.isBlank() ? text : FALLBACK_UNAVAILABLE;
        } catch (Exception ex) {
            log.warn("Gemini request failed, using fallback reply: {}", ex.getMessage());
            return FALLBACK_UNAVAILABLE;
        }
    }

    /** Chép lại lời nói tiếng Việt từ audio WAV/PCM bằng Gemini multimodal khi Google Cloud STT chưa cấu hình. */
    @SuppressWarnings("unchecked")
    public String transcribeAudio(byte[] audioBytes, String mimeType, String languageCode) {
        String effectiveKey = resolveEffectiveApiKey();
        if (effectiveKey == null || effectiveKey.isBlank() || audioBytes == null || audioBytes.length == 0) {
            return "";
        }
        String resolvedMime = (mimeType != null && !mimeType.isBlank()) ? mimeType : "audio/wav";
        String lang = (languageCode != null && !languageCode.isBlank()) ? languageCode : "vi-VN";
        String base64Audio = Base64.getEncoder().encodeToString(audioBytes);
        Map<String, Object> body = Map.of(
                "system_instruction", Map.of("parts", List.of(Map.of(
                        "text",
                        "Bạn là bộ nhận dạng giọng nói (" + lang + "). Chỉ trả về chính xác nội dung lời nói thành văn bản thuần có dấu đầy đủ, không thêm giải thích hay dấu thời gian. Nếu âm thanh im lặng hoặc không nghe rõ lời người nói, trả về đúng: [SILENT]"))),
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", List.of(
                                Map.of("inline_data", Map.of("mime_type", resolvedMime, "data", base64Audio)),
                                Map.of("text", "Hãy chép lại lời nói trong đoạn âm thanh này.")))),
                "generationConfig", Map.of("temperature", 0.0, "maxOutputTokens", 120)
        );
        try {
            Map<String, Object> response = restClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/models/{model}:generateContent")
                            .queryParam("key", effectiveKey)
                            .build(defaultModel))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            String raw = extractCandidateText(response);
            if (raw == null) {
                return "";
            }
            String cleaned = raw.trim();
            if (cleaned.isEmpty()
                    || cleaned.contains("[SILENT]")
                    || TIMESTAMP_ONLY_PATTERN.matcher(cleaned).matches()) {
                return "";
            }
            return cleaned;
        } catch (Exception ex) {
            log.warn("Gemini audio transcription failed: {}", ex.getMessage());
            return "";
        }
    }

    @SuppressWarnings("unchecked")
    private String extractCandidateText(Map<String, Object> response) {
        if (response == null) {
            return null;
        }
        List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        Map<String, Object> content = (Map<String, Object>) candidates.getFirst().get("content");
        if (content == null) {
            return null;
        }
        List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
        if (parts == null || parts.isEmpty()) {
            return null;
        }
        Object text = parts.getFirst().get("text");
        return text != null ? String.valueOf(text) : null;
    }

    private String resolveModel(String modelOverride) {
        if (modelOverride == null || modelOverride.isBlank()) {
            return defaultModel;
        }
        String normalized = modelOverride.trim();
        if ("gemini-2.5-flash".equalsIgnoreCase(normalized)
                || "gemini-2.0-flash".equalsIgnoreCase(normalized)
                || "gemini-1.5-flash".equalsIgnoreCase(normalized)) {
            return defaultModel;
        }
        return normalized;
    }
}
