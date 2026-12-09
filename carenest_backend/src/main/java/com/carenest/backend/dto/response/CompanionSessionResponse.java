package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record CompanionSessionResponse(
        String id,
        String elderId,
        String smartwatchId,
        String triggerType,
        String appliedTemplateId,
        Integer appliedConfigVersion,
        String status,
        Integer turnCount,
        Boolean safetyEscalated,
        String emergencyAlertId,
        LocalDateTime startedAt,
        LocalDateTime endedAt) {}
