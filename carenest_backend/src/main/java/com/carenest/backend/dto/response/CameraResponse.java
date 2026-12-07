package com.carenest.backend.dto.response;

import com.carenest.backend.enums.CameraStatus;
import java.time.LocalDateTime;

public record CameraResponse(
        String id,
        String elderId,
        String serialNumber,
        String roomName,
        Boolean sendToMobileEnabled,
        Boolean sendToWebEnabled,
        CameraStatus status,
        LocalDateTime installedAt) {}
