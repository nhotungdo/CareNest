package com.carenest.backend.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record HealthRecordResponse(
        Long id,
        Long userId,
        Long deviceId,
        Integer heartRate,
        Integer systolicBp,
        Integer diastolicBp,
        Short spo2,
        BigDecimal temperature,
        Long steps,
        LocalDateTime recordedAt) {}
