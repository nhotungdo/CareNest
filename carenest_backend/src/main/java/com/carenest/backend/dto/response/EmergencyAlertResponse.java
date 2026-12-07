package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertType;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EmergencyAlertResponse(
        Long id,
        Long userId,
        Long triggeredByUserId,
        AlertType alertType,
        AlertSeverity severity,
        BigDecimal latitude,
        BigDecimal longitude,
        String locationAddress,
        AlertStatus status,
        Long resolvedByUserId,
        LocalDateTime resolvedAt,
        LocalDateTime createdAt) {}
