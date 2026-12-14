package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record SystemUpdateResponse(
        String id,
        String versionTag,
        String title,
        String environment,
        String changelog,
        String deploymentStatus,
        String deployedByAdminName,
        LocalDateTime deployedAt,
        LocalDateTime createdAt) {
}
