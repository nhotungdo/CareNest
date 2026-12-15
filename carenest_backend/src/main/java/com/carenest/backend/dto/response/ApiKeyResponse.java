package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record ApiKeyResponse(
        String id,
        String name,
        String provider,
        String keyPrefix,
        String keyMask,
        String plainKey,
        String scope,
        String status,
        boolean inUse,
        String lastTestStatus,
        String lastTestMessage,
        LocalDateTime lastTestedAt,
        String createdByAdminName,
        LocalDateTime lastUsedAt,
        LocalDateTime revokedAt,
        LocalDateTime createdAt) {
}
