package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CameraLinkRequest(
        @NotBlank @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String elderId,
        @NotBlank @Size(max = 80) String serialNumber,
        @NotBlank @Size(max = 80) String roomName,
        @NotBlank String streamRtspOrWebrtcUrl,
        Boolean sendToMobileEnabled,
        Boolean sendToWebEnabled) {}
