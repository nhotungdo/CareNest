package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SmartwatchStatusUpdateRequest(
        @NotNull Boolean isConnected,
        @Min(0) @Max(100) Integer batteryPercent) {}
