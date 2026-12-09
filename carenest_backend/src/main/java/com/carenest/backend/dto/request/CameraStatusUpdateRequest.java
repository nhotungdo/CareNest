package com.carenest.backend.dto.request;

import com.carenest.backend.enums.CameraStatus;
import jakarta.validation.constraints.NotNull;

public record CameraStatusUpdateRequest(
        @NotNull CameraStatus status,
        Boolean sendToMobileEnabled,
        Boolean sendToWebEnabled) {}
