package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SmartwatchThresholdRequest(
        @NotNull @Min(30) @Max(200) Integer minHeartRateSetup,
        @NotNull @Min(40) @Max(250) Integer maxHeartRateSetup,
        @NotNull @Min(70) @Max(100) Integer minSpo2Setup) {}
