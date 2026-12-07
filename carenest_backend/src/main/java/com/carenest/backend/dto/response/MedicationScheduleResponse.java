package com.carenest.backend.dto.response;

import java.time.LocalTime;

public record MedicationScheduleResponse(
        Long id,
        Long userId,
        String medicationName,
        String dosage,
        LocalTime scheduleTime,
        String frequency,
        String instructions,
        Boolean isTakenToday,
        Boolean isActive) {}
