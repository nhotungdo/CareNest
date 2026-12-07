package com.carenest.backend.dto.response;

import com.carenest.backend.enums.CameraStatus;
import java.time.LocalDateTime;

public record CameraResponse(
        String id,
        String elderId,
        String roomName,
        CameraStatus status,
        LocalDateTime installedAt) {}
