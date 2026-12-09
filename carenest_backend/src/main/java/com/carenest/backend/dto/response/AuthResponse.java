package com.carenest.backend.dto.response;

import com.carenest.backend.enums.UserRole;

public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresInMs,
        String accountId,
        UserRole role,
        String fullName,
        String identifier) {

    public AuthResponse(String accessToken, String tokenType, long expiresInMs) {
        this(accessToken, tokenType, expiresInMs, null, null, null, null);
    }
}
