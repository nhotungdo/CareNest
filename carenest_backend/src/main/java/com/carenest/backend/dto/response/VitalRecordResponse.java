package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record VitalRecordResponse(
        String id,
        String elderId,
        Integer heartRate,
        Integer spo2,
        Boolean isViolated,
        LocalDateTime measuredAt) {}
