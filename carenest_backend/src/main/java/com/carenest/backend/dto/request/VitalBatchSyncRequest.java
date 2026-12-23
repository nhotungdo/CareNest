package com.carenest.backend.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public record VitalBatchSyncRequest(
        @NotBlank @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String smartwatchId,
        @Min(0) @Max(100) Integer batteryPercent,
        @NotEmpty @Size(max = 200) List<@Valid Sample> samples) {

    public record Sample(
            @Size(max = 64) String clientSampleId,
            @NotNull @Min(0) @Max(300) Integer heartRate,
            @NotNull @Min(0) @Max(100) Integer spo2,
            @Min(0) @Max(100) Integer batteryPercent,
            LocalDateTime measuredAt,
            Boolean isRecheck) {}
}
