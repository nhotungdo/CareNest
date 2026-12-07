package com.carenest.backend.integration.gemini;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class GeminiClient {

    private final WebClient webClient;
    private final String apiKey;
    private final String defaultModel;
    private final int timeoutSeconds;

    public GeminiClient(
            WebClient.Builder webClientBuilder,
            @Value("${carenest.ai.gemini.base-url}") String baseUrl,
            @Value("${carenest.ai.gemini.api-key:}") String apiKey,
            @Value("${carenest.ai.gemini.model:gemini-2.5-flash}") String defaultModel,
            @Value("${carenest.ai.gemini.timeout-seconds:10}") int timeoutSeconds
    ) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
        this.defaultModel = defaultModel;
        this.timeoutSeconds = timeoutSeconds;
    }

    @SuppressWarnings("unchecked")
    public String generateReply(String systemPrompt, String userMessage, String modelOverride) {
        if (apiKey == null || apiKey.isBlank()) {
            return "Dạ con nghe rõ rồi ạ. Bác cứ yên tâm nghỉ ngơi, cần gì bác cứ gọi con nhé!";
        }
        String model = (modelOverride != null && !modelOverride.isBlank()) ? modelOverride : defaultModel;
        Map<String, Object> body = Map.of(
                "system_instruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userMessage)))),
                "generationConfig", Map.of("temperature", 0.6, "maxOutputTokens", 180)
        );

        Map<String, Object> response = webClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path("/models/{model}:generateContent")
                        .queryParam("key", apiKey)
                        .build(model))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .block();

        if (response == null) {
            return "Dạ con đang lắng nghe bác đây ạ.";
        }
        List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
        if (candidates == null || candidates.isEmpty()) {
            return "Dạ con đang lắng nghe bác đây ạ.";
        }
        Map<String, Object> content = (Map<String, Object>) candidates.get(0).get("content");
        List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
        return String.valueOf(parts.get(0).get("text"));
    }
}
