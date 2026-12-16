package com.carenest.backend.security;

import com.carenest.backend.enums.UserRole;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider {
    private static final String ISSUER = "carenest-backend";
    private static final String AUDIENCE = "carenest-api";

    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final long expirationMs;

    public JwtTokenProvider(@Value("${carenest.jwt.secret}") String secret,
                            @Value("${carenest.jwt.expiration-ms}") long expirationMs) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("JWT_SECRET must be Base64 encoded");
        }
        if (key.length < 32 || expirationMs < 0) {
            throw new IllegalArgumentException("JWT requires at least 32 key bytes and a non-negative expiration");
        }
        this.expirationMs = expirationMs;
        SecretKey secretKey = new SecretKeySpec(key, "HmacSHA256");
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
        decoder = NimbusJwtDecoder.withSecretKey(secretKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(Duration.ZERO), new JwtIssuerValidator(ISSUER),
                jwt -> jwt.getAudience() != null
                        && jwt.getAudience().contains(AUDIENCE)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
    }

    public String issue(CustomUserDetails account) {
        return issue(account, expirationMs);
    }

    public String issue(CustomUserDetails account, long customExpirationMs) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE))
                .subject(account.id())
                .claim("account_type", account.role().name())
                .claim("iat_ms", now.toEpochMilli())
                .issuedAt(now);
        if (customExpirationMs > 0) {
            builder.expiresAt(now.plusMillis(customExpirationMs));
        }
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), builder.build()))
                .getTokenValue();
    }

    public AccountIdentity identity(String token) {
        DecodedIdentity decoded = decodeIdentity(token);
        return new AccountIdentity(decoded.id(), decoded.role());
    }

    public DecodedIdentity decodeIdentity(String token) {
        Jwt jwt = decoder.decode(token);
        try {
            String id = jwt.getSubject();
            String role = jwt.getClaimAsString("account_type");
            if (id != null && role != null && UUID.fromString(id).toString().equals(id)) {
                Object rawIatMs = jwt.getClaim("iat_ms");
                Instant issuedAt = rawIatMs instanceof Number n
                        ? Instant.ofEpochMilli(n.longValue())
                        : jwt.getIssuedAt();
                return new DecodedIdentity(id, UserRole.valueOf(role), issuedAt);
            }
        } catch (IllegalArgumentException ex) {
            throw new JwtException("Invalid account identity", ex);
        }
        throw new JwtException("Invalid account identity");
    }

    public record AccountIdentity(String id, UserRole role) {}

    public record DecodedIdentity(String id, UserRole role, Instant issuedAt) {}

    public long expirationMs() {
        return expirationMs;
    }
}
