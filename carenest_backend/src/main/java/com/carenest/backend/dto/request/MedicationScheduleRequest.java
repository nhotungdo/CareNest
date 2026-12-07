package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

public record MedicationScheduleRequest(
        @NotBlank @Size(max = 120) String medicationName,
        @NotBlank @Size(max = 80) String dosage,
        @NotNull LocalTime scheduleTime,
        @NotBlank @Size(max = 80) String frequency,
        @Size(max = 255) String instructions) {}
