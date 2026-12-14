package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record ApiKeyResponse(
        String id,
        String name,
        String keyPrefix,
        String keyMask,
        String plainKey,
        String scope,
        String status,
        String createdByAdminName,
        LocalDateTime lastUsedAt,
        LocalDateTime revokedAt,
        LocalDateTime createdAt) {
}
