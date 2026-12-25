package com.carenest.backend.integration.googlecloud;

import com.carenest.backend.integration.ManagedApiKeyResolver;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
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
            @Value("${carenest.ai.google-cloud.timeout-seconds:20}") int timeoutSeconds,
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
        Map<String, Object> config = Map.of(
                "encoding", "LINEAR16",
                "languageCode", languageCode != null ? languageCode : "vi-VN",
                "enableAutomaticPunctuation", true,
                "speechContexts", List.of(Map.of(
                        "phrases", List.of(
                                "đặt lịch", "thuê người", "trong vòng", "tiếng", "giờ sáng", "giờ chiều",
                                "giờ tối", "dọn dẹp", "phòng khách", "phòng vệ sinh", "phòng ngủ",
                                "nhà bếp", "tắm rửa", "nấu ăn", "đi khám", "xoa bóp", "ngày mai", "hôm nay"),
                        "boost", 12.0
                ))
        );
        Map<String, Object> body = Map.of(
                "config", config,
                "audio", Map.of("content", Base64.getEncoder().encodeToString(audioBytes))
        );
        try {
            Map<String, Object> res = restClient.post()
                    .uri(sttUrl + "?key=" + effectiveKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            return extractTranscript(res);
        } catch (Exception ex) {
            log.warn("Google STT request failed: {}", ex.getMessage());
            return "";
        }
    }

    public static String extractTranscript(Map<?, ?> res) {
        if (res == null || !(res.get("results") instanceof List<?> results) || results.isEmpty()) {
            return "";
        }
        StringBuilder transcript = new StringBuilder();
        for (Object item : results) {
            if (!(item instanceof Map<?, ?> segment)) {
                continue;
            }
            Object rawAlts = segment.get("alternatives");
            if (!(rawAlts instanceof List<?> alts) || alts.isEmpty()) {
                continue;
            }
            Object firstAlt = alts.getFirst();
            if (firstAlt instanceof Map<?, ?> altMap) {
                Object rawText = altMap.get("transcript");
                String part = rawText != null ? String.valueOf(rawText).trim() : "";
                if (!part.isEmpty()) {
                    if (!transcript.isEmpty()) {
                        transcript.append(' ');
                    }
                    transcript.append(part);
                }
            }
        }
        return transcript.toString();
    }

    @SuppressWarnings("unchecked")
    public String textToSpeechBase64(String text, String voiceName, double speakingRate) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String effectiveKey = resolveEffectiveApiKey();
        if (effectiveKey != null && !effectiveKey.isBlank()) {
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
                String audio = res != null ? String.valueOf(res.getOrDefault("audioContent", "")) : "";
                if (!audio.isBlank()) {
                    return audio;
                }
            } catch (Exception ex) {
                log.warn("Google Cloud TTS request failed, falling back to free Vietnamese TTS: {}", ex.getMessage());
            }
        }
        return synthesizeFallbackViTtsBase64(text);
    }

    // shortcut: fallback Google Translate TTS miễn phí khi chưa cấu hình GOOGLE_CLOUD_API_KEY; thay bằng key Google Cloud TTS trên production
    private String synthesizeFallbackViTtsBase64(String text) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (String chunk : splitTtsChunks(text.trim(), 180)) {
                String encoded = URLEncoder.encode(chunk, StandardCharsets.UTF_8);
                URI uri = URI.create(
                        "https://translate.googleapis.com/translate_tts?ie=UTF-8&client=tw-ob&tl=vi&q=" + encoded);
                byte[] mp3 = restClient.get()
                        .uri(uri)
                        .header("User-Agent", "Mozilla/5.0")
                        .retrieve()
                        .body(byte[].class);
                if (mp3 != null && mp3.length > 0) {
                    out.write(mp3);
                }
            }
            byte[] all = out.toByteArray();
            return all.length > 0 ? Base64.getEncoder().encodeToString(all) : "";
        } catch (Exception ex) {
            log.warn("Fallback Vietnamese TTS failed: {}", ex.getMessage());
            return "";
        }
    }

    private static List<String> splitTtsChunks(String text, int maxLen) {
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + maxLen);
            if (end < text.length()) {
                int space = text.lastIndexOf(' ', end);
                if (space > start + 20) {
                    end = space;
                }
            }
            String part = text.substring(start, end).trim();
            if (!part.isEmpty()) {
                chunks.add(part);
            }
            start = end;
            while (start < text.length() && text.charAt(start) == ' ') {
                start++;
            }
        }
        return chunks;
    }
}
