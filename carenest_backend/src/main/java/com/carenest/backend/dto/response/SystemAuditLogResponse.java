package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record SystemAuditLogResponse(
        String id,
        String actorId,
        String actorRole,
        String actorName,
        String action,
        String httpMethod,
        String endpoint,
        String resourceType,
        String resourceId,
        String details,
        String ipAddress,
        int statusCode,
        LocalDateTime createdAt) {
}
