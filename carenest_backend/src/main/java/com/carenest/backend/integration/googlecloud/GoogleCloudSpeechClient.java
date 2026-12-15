package com.carenest.backend.integration.googlecloud;

import com.carenest.backend.integration.ManagedApiKeyResolver;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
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
public class GoogleCloudSpeechClient {
    public record ProbeResult(boolean success, int statusCode, long latencyMs, String message) {
    }

    private final RestClient restClient;
    private final String apiKey;
    private final String sttUrl;
    private final String ttsUrl;
    private final ManagedApiKeyResolver keyResolver;

    public GoogleCloudSpeechClient(
            RestClient.Builder restClientBuilder,
            String apiKey,
            String sttUrl,
            String ttsUrl,
            int timeoutSeconds) {
        this(restClientBuilder, apiKey, sttUrl, ttsUrl, timeoutSeconds, null);
    }

    @Autowired
    public GoogleCloudSpeechClient(
            RestClient.Builder restClientBuilder,
            @Value("${carenest.ai.google-cloud.api-key:}") String apiKey,
            @Value("${carenest.ai.google-cloud.stt-url:https://speech.googleapis.com/v1/speech:recognize}") String sttUrl,
            @Value("${carenest.ai.google-cloud.tts-url:https://texttospeech.googleapis.com/v1/text:synthesize}") String ttsUrl,
            @Value("${carenest.ai.google-cloud.timeout-seconds:8}") int timeoutSeconds,
            @Nullable ManagedApiKeyResolver keyResolver) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(timeoutSeconds));
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        this.restClient = restClientBuilder
                .requestFactory(factory)
                .build();
        this.apiKey = apiKey;
        this.sttUrl = sttUrl;
        this.ttsUrl = ttsUrl;
        this.keyResolver = keyResolver;
    }

    public String resolveEffectiveApiKey() {
        return keyResolver != null
                ? keyResolver.resolveActiveKey(ManagedApiKeyResolver.PROVIDER_GOOGLE_CLOUD, apiKey)
                : (apiKey != null ? apiKey.trim() : "");
    }

    @SuppressWarnings("unchecked")
    public ProbeResult testConnection(String overrideApiKey) {
        String keyToUse = (overrideApiKey != null && !overrideApiKey.isBlank())
                ? overrideApiKey.trim()
                : resolveEffectiveApiKey();
        if (keyToUse.isBlank()) {
            return new ProbeResult(false, 0, 0, "Chưa cấu hình GOOGLE_CLOUD_API_KEY.");
        }
        String probeUrl = ttsUrl.replace("/text:synthesize", "/voices") + "?languageCode=vi-VN&key=" + keyToUse;
        long start = System.currentTimeMillis();
        try {
            Map<String, Object> res = restClient.get()
                    .uri(probeUrl)
                    .retrieve()
                    .body(Map.class);
            long elapsed = System.currentTimeMillis() - start;
            if (res != null && res.containsKey("voices")) {
                return new ProbeResult(
                        true,
                        200,
                        elapsed,
                        "Kết nối Google Cloud Speech/TTS thành công (HTTP 200 · " + elapsed + "ms)");
            }
            return new ProbeResult(true, 200, elapsed, "Google Cloud API phản hồi hợp lệ (HTTP 200 · " + elapsed + "ms)");
        } catch (RestClientResponseException ex) {
            long elapsed = System.currentTimeMillis() - start;
            int status = ex.getStatusCode().value();
            return new ProbeResult(
                    false,
                    status,
                    elapsed,
                    "Google Cloud từ chối khóa (HTTP " + status + ")");
        } catch (Exception ex) {
            long elapsed = System.currentTimeMillis() - start;
            return new ProbeResult(
                    false,
                    0,
                    elapsed,
                    "Lỗi kết nối tới Google Cloud API: " + ex.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    public String speechToText(byte[] audioBytes, String languageCode) {
        String effectiveKey = resolveEffectiveApiKey();
        if (effectiveKey == null || effectiveKey.isBlank() || audioBytes == null || audioBytes.length == 0) {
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
        try {
            Map<String, Object> res = restClient.post()
                    .uri(sttUrl + "?key=" + effectiveKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            if (res == null || !res.containsKey("results")) {
                return "";
            }
            List<Map<String, Object>> results = (List<Map<String, Object>>) res.get("results");
            if (results == null || results.isEmpty()) {
                return "";
            }
            List<Map<String, Object>> alternatives = (List<Map<String, Object>>) results.getFirst().get("alternatives");
            if (alternatives == null || alternatives.isEmpty()) {
                return "";
            }
            return String.valueOf(alternatives.getFirst().get("transcript"));
        } catch (Exception ex) {
            log.warn("Google STT request failed: {}", ex.getMessage());
            return "";
        }
    }

    @SuppressWarnings("unchecked")
    public String textToSpeechBase64(String text, String voiceName, double speakingRate) {
        String effectiveKey = resolveEffectiveApiKey();
        if (effectiveKey == null || effectiveKey.isBlank()) {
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
        try {
            Map<String, Object> res = restClient.post()
                    .uri(ttsUrl + "?key=" + effectiveKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            return res != null ? String.valueOf(res.getOrDefault("audioContent", "")) : "";
        } catch (Exception ex) {
            log.warn("Google TTS request failed: {}", ex.getMessage());
            return "";
        }
    }
}
