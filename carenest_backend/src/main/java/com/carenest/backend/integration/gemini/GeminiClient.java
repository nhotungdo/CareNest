package com.carenest.backend.integration.gemini;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
public class GeminiClient {
    public static final String FALLBACK_MISSING_KEY =
            "Dạ con nghe rõ rồi ạ. Bác cứ yên tâm nghỉ ngơi, cần gì bác cứ gọi con nhé!";
    public static final String FALLBACK_UNAVAILABLE =
            "Dạ con đang lắng nghe bác đây ạ.";

    public static boolean isFallbackReply(String reply) {
        return FALLBACK_MISSING_KEY.equals(reply) || FALLBACK_UNAVAILABLE.equals(reply);
    }

    private final RestClient restClient;
    private final String apiKey;
    private final String defaultModel;

    public GeminiClient(
            RestClient.Builder restClientBuilder,
            @Value("${carenest.ai.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            @Value("${carenest.ai.gemini.api-key:}") String apiKey,
            @Value("${carenest.ai.gemini.model:gemini-3.5-flash-lite}") String defaultModel,
            @Value("${carenest.ai.gemini.timeout-seconds:10}") int timeoutSeconds) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(timeoutSeconds));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.restClient = restClientBuilder
                .requestFactory(factory)
                .baseUrl(baseUrl)
                .build();
        this.apiKey = apiKey;
        this.defaultModel = defaultModel;
    }

    @SuppressWarnings("unchecked")
    public String generateReply(String systemPrompt, String userMessage, String modelOverride) {
        if (apiKey == null || apiKey.isBlank()) {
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
                            .queryParam("key", apiKey)
                            .build(model))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (response == null) {
                return FALLBACK_UNAVAILABLE;
            }
            List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
            if (candidates == null || candidates.isEmpty()) {
                return FALLBACK_UNAVAILABLE;
            }
            Map<String, Object> content = (Map<String, Object>) candidates.getFirst().get("content");
            if (content == null) {
                return FALLBACK_UNAVAILABLE;
            }
            List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
            if (parts == null || parts.isEmpty()) {
                return FALLBACK_UNAVAILABLE;
            }
            return String.valueOf(parts.getFirst().get("text"));
        } catch (Exception ex) {
            log.warn("Gemini request failed, using fallback reply: {}", ex.getMessage());
            return FALLBACK_UNAVAILABLE;
        }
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
