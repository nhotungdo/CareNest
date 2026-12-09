package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SmartwatchLinkRequest(
        @NotBlank @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String elderId,
        @NotBlank @Size(max = 80) String serialNumber,
        @Min(0) @Max(100) Integer batteryPercent,
        Boolean isConnected,
        @Min(30) @Max(200) Integer minHeartRateSetup,
        @Min(40) @Max(250) Integer maxHeartRateSetup,
        @Min(70) @Max(100) Integer minSpo2Setup) {}
