package com.carenest.backend.dto.request;

import com.carenest.backend.enums.DeviceRequestType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeviceRequestCreateRequest(
        String elderId,
        DeviceRequestType deviceType,
        @Size(max = 255) String issueSummary,
        @NotBlank @Size(max = 2000) String description,
        @Size(max = 20) String contactPhone) {}
