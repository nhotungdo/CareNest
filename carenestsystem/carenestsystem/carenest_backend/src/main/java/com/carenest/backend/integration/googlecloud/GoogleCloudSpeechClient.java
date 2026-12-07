package com.carenest.backend.integration.googlecloud;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Component
public class GoogleCloudSpeechClient {

    private final WebClient webClient;
    private final String apiKey;
    private final String sttUrl;
    private final String ttsUrl;
    private final int timeoutSeconds;

    public GoogleCloudSpeechClient(
            WebClient.Builder webClientBuilder,
            @Value("${carenest.ai.google-cloud.api-key:}") String apiKey,
            @Value("${carenest.ai.google-cloud.stt-url}") String sttUrl,
            @Value("${carenest.ai.google-cloud.tts-url}") String ttsUrl,
            @Value("${carenest.ai.google-cloud.timeout-seconds:8}") int timeoutSeconds
    ) {
        this.webClient = webClientBuilder.build();
        this.apiKey = apiKey;
        this.sttUrl = sttUrl;
        this.ttsUrl = ttsUrl;
        this.timeoutSeconds = timeoutSeconds;
    }

    @SuppressWarnings("unchecked")
    public String speechToText(byte[] audioBytes, String languageCode) {
        if (apiKey == null || apiKey.isBlank() || audioBytes == null || audioBytes.length == 0) {
            return "";
        }
        Map<String, Object> body = Map.of(
                "config", Map.of(
                        "encoding", "LINEAR16",
                        "languageCode", languageCode != null ? languageCode : "vi-VN",
                        "enableAutomaticPunctuation", true
                ),
                "audio", Map.of("content", Base64.getEncoder().encodeToString(audioBytes))
        );

        Map<String, Object> res = webClient.post()
                .uri(sttUrl + "?key=" + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .block();

        if (res == null || !res.containsKey("results")) {
            return "";
        }
        List<Map<String, Object>> results = (List<Map<String, Object>>) res.get("results");
        if (results.isEmpty()) {
            return "";
        }
        List<Map<String, Object>> alternatives = (List<Map<String, Object>>) results.get(0).get("alternatives");
        if (alternatives == null || alternatives.isEmpty()) {
            return "";
        }
        return String.valueOf(alternatives.get(0).get("transcript"));
    }

    @SuppressWarnings("unchecked")
    public String textToSpeechBase64(String text, String voiceName, double speakingRate) {
        if (apiKey == null || apiKey.isBlank()) {
            return "";
        }
        Map<String, Object> body = Map.of(
                "input", Map.of("text", text),
                "voice", Map.of(
                        "languageCode", "vi-VN",
                        "name", voiceName != null ? voiceName : "vi-VN-Neural2-A"
                ),
                "audioConfig", Map.of(
                        "audioEncoding", "MP3",
                        "speakingRate", speakingRate
                )
        );

        Map<String, Object> res = webClient.post()
                .uri(ttsUrl + "?key=" + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .block();

        return res != null ? String.valueOf(res.getOrDefault("audioContent", "")) : "";
    }
}
