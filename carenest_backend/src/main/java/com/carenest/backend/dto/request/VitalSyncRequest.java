package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record VitalSyncRequest(
        @NotBlank @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String smartwatchId,
        @NotNull @Min(0) @Max(300) Integer heartRate,
        @NotNull @Min(0) @Max(100) Integer spo2,
        @Min(0) @Max(100) Integer batteryPercent) {}
