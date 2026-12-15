package com.carenest.backend.integration;

import com.carenest.backend.dto.response.ApiKeyRuntimeStatusResponse;
import com.carenest.backend.entity.ApiKey;
import com.carenest.backend.repository.ApiKeyRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Quan ly va cung cap API Key thuc te cho cac ket noi ra ngoai (GEMINI_API_KEY, GOOGLE_CLOUD_API_KEY)
 * voi do uu tien: Khoa ACTIVE moi nhat trong MySQL -> Bien moi truong .env (neu chua quan ly trong DB).
 */
@Slf4j
@Component
public class ManagedApiKeyResolver {
    public static final String PROVIDER_GEMINI = "GEMINI";
    public static final String PROVIDER_GOOGLE_CLOUD = "GOOGLE_CLOUD";
    public static final String PROVIDER_CUSTOM = "CUSTOM";

    private static final String ENC_PREFIX = "v1:";
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final ApiKeyRepository apiKeys;
    private final SecretKeySpec aesKey;
    private final String envGeminiKey;
    private final String envGoogleCloudKey;
    private final SecureRandom random = new SecureRandom();

    public ManagedApiKeyResolver(
            ApiKeyRepository apiKeys,
            @Value("${carenest.jwt.secret:carenest-local-default-secret-key}") String jwtSecret,
            @Value("${carenest.ai.gemini.api-key:}") String envGeminiKey,
            @Value("${carenest.ai.google-cloud.api-key:}") String envGoogleCloudKey) {
        this.apiKeys = apiKeys;
        this.envGeminiKey = envGeminiKey != null ? envGeminiKey.trim() : "";
        this.envGoogleCloudKey = envGoogleCloudKey != null ? envGoogleCloudKey.trim() : "";
        this.aesKey = deriveAesKey(jwtSecret);
    }

    public String normalizeProvider(String rawProvider, String rawScope) {
        String p = rawProvider != null ? rawProvider.trim().toUpperCase(Locale.ROOT) : "";
        if (PROVIDER_GEMINI.equals(p) || p.contains("GEMINI")) {
            return PROVIDER_GEMINI;
        }
        if (PROVIDER_GOOGLE_CLOUD.equals(p) || p.contains("GOOGLE_CLOUD") || p.contains("SPEECH")) {
            return PROVIDER_GOOGLE_CLOUD;
        }
        if (PROVIDER_CUSTOM.equals(p)) {
            return PROVIDER_CUSTOM;
        }
        String s = rawScope != null ? rawScope.trim().toUpperCase(Locale.ROOT) : "";
        if (s.contains("GEMINI")) {
            return PROVIDER_GEMINI;
        }
        if (s.contains("GOOGLE_CLOUD") || s.contains("SPEECH")) {
            return PROVIDER_GOOGLE_CLOUD;
        }
        return PROVIDER_CUSTOM;
    }

    public String defaultScopeForProvider(String provider, String requestedScope) {
        if (requestedScope != null && !requestedScope.isBlank()) {
            return requestedScope.trim().toUpperCase(Locale.ROOT);
        }
        return switch (provider) {
            case PROVIDER_GEMINI -> "GEMINI_API_KEY";
            case PROVIDER_GOOGLE_CLOUD -> "GOOGLE_CLOUD_API_KEY";
            default -> "ALL";
        };
    }

    public String envVarName(String provider) {
        return switch (provider) {
            case PROVIDER_GEMINI -> "GEMINI_API_KEY";
            case PROVIDER_GOOGLE_CLOUD -> "GOOGLE_CLOUD_API_KEY";
            default -> "CUSTOM_INTEGRATION_KEY";
        };
    }

    /**
     * Giai quyet khoa dang hoat dong cho provider.
     * - Neu DB co khoa ACTIVE (va giai ma duoc) -> dung khoa ACTIVE moi nhat trong DB.
     * - Neu DB da tung tao khoa cho provider nhung Admin thu hoi het (0 ACTIVE) -> tra ve rong de chan dung khoa cu.
     * - Neu DB chua co khoa nao cho provider -> dung fallback tu env (.env).
     */
    public String resolveActiveKey(String provider, String explicitFallback) {
        String norm = normalizeProvider(provider, null);
        if (apiKeys != null) {
            try {
                Optional<ApiKey> active = apiKeys.findFirstByProviderAndStatusOrderByCreatedAtDesc(norm, "ACTIVE");
                if (active != null && active.isPresent()) {
                    String decrypted = decrypt(active.get().getSecretCiphertext());
                    if (decrypted != null && !decrypted.isBlank()) {
                        return decrypted.trim();
                    }
                }
                if (apiKeys.existsByProvider(norm)) {
                    return "";
                }
            } catch (Exception ex) {
                log.debug("Khong doc duoc API key cho {}: {}", norm, ex.getMessage());
            }
        }
        if (explicitFallback != null && !explicitFallback.isBlank()) {
            return explicitFallback.trim();
        }
        return PROVIDER_GEMINI.equals(norm)
                ? envGeminiKey
                : (PROVIDER_GOOGLE_CLOUD.equals(norm) ? envGoogleCloudKey : "");
    }

    public Optional<ApiKey> findEffectiveDbKey(String provider) {
        if (apiKeys == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(
                apiKeys.findFirstByProviderAndStatusOrderByCreatedAtDesc(provider, "ACTIVE"))
                .flatMap(opt -> opt);
    }

    public List<ApiKeyRuntimeStatusResponse> getRuntimeStatuses() {
        return List.of(
                buildRuntimeStatus(PROVIDER_GEMINI, envGeminiKey),
                buildRuntimeStatus(PROVIDER_GOOGLE_CLOUD, envGoogleCloudKey));
    }

    private ApiKeyRuntimeStatusResponse buildRuntimeStatus(String provider, String envValue) {
        Optional<ApiKey> activeOpt = findEffectiveDbKey(provider);
        if (activeOpt.isPresent()) {
            ApiKey k = activeOpt.get();
            return new ApiKeyRuntimeStatusResponse(
                    provider,
                    envVarName(provider),
                    "DB_ACTIVE",
                    k.getKeyMask(),
                    k.getId(),
                    k.getName(),
                    k.getLastTestStatus(),
                    k.getLastTestMessage(),
                    k.getLastTestedAt());
        }
        if (apiKeys != null && apiKeys.existsByProvider(provider)) {
            return new ApiKeyRuntimeStatusResponse(
                    provider,
                    envVarName(provider),
                    "REVOKED_ALL",
                    "Đã thu hồi toàn bộ",
                    null,
                    null,
                    "FAILED",
                    "Mọi khóa của " + envVarName(provider) + " đã bị thu hồi — hệ thống tạm ngừng gọi dịch vụ ngoài.",
                    null);
        }
        if (envValue != null && !envValue.isBlank()) {
            return new ApiKeyRuntimeStatusResponse(
                    provider,
                    envVarName(provider),
                    "ENV_FALLBACK",
                    maskSecret(envValue),
                    null,
                    "Biến môi trường (.env)",
                    null,
                    "Đang dùng khóa mặc định từ biến môi trường " + envVarName(provider),
                    null);
        }
        return new ApiKeyRuntimeStatusResponse(
                provider,
                envVarName(provider),
                "UNCONFIGURED",
                "Chưa cấu hình",
                null,
                null,
                null,
                "Chưa có " + envVarName(provider) + " trong DB hay biến môi trường.",
                null);
    }

    public String encrypt(String rawSecret) {
        if (rawSecret == null || rawSecret.isBlank()) {
            return null;
        }
        try {
            byte[] iv = new byte[GCM_IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(rawSecret.trim().getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return ENC_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể mã hóa API key", ex);
        }
    }

    public String decrypt(String ciphertext) {
        if (ciphertext == null || ciphertext.isBlank()) {
            return null;
        }
        try {
            if (!ciphertext.startsWith(ENC_PREFIX)) {
                return ciphertext;
            }
            byte[] combined = Base64.getDecoder().decode(ciphertext.substring(ENC_PREFIX.length()));
            if (combined.length <= GCM_IV_BYTES) {
                return null;
            }
            byte[] iv = new byte[GCM_IV_BYTES];
            byte[] encrypted = new byte[combined.length - GCM_IV_BYTES];
            System.arraycopy(combined, 0, iv, 0, GCM_IV_BYTES);
            System.arraycopy(combined, GCM_IV_BYTES, encrypted, 0, encrypted.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            log.warn("Không thể giải mã API key đã lưu: {}", ex.getMessage());
            return null;
        }
    }

    public String prefixOf(String rawSecret) {
        String s = rawSecret != null ? rawSecret.trim() : "";
        if (s.length() <= 12) {
            return s;
        }
        return s.substring(0, Math.min(12, s.length()));
    }

    public String maskSecret(String rawSecret) {
        String s = rawSecret != null ? rawSecret.trim() : "";
        if (s.isEmpty()) {
            return "Chưa có giá trị";
        }
        if (s.length() <= 8) {
            return s.substring(0, Math.min(2, s.length())) + "••••••";
        }
        String prefix = s.substring(0, Math.min(10, s.length() - 4));
        String suffix = s.substring(s.length() - 4);
        String masked = prefix + "••••••••" + suffix;
        return masked.length() <= 40 ? masked : masked.substring(0, 40);
    }

    public String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((input != null ? input : "").getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static SecretKeySpec deriveAesKey(String seed) {
        try {
            String effectiveSeed = (seed != null && !seed.isBlank())
                    ? seed
                    : "carenest-local-default-secret-key";
            byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                    .digest(effectiveSeed.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(keyBytes, "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot derive AES key", ex);
        }
    }
}
