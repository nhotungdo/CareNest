package com.carenest.backend.dto.request;

import com.carenest.backend.enums.DeviceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DeviceRequest(
        @NotNull DeviceType deviceType,
        @NotBlank @Size(max = 120) String deviceName,
        @NotBlank @Size(max = 100) String serialNumber) {}
