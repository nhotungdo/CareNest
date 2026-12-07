package com.carenest.backend.dto.response;

import com.carenest.backend.enums.DeviceStatus;
import com.carenest.backend.enums.DeviceType;
import java.time.LocalDateTime;

public record DeviceResponse(
        Long id,
        Long userId,
        DeviceType deviceType,
        String deviceName,
        Short batteryLevel,
        DeviceStatus status,
        LocalDateTime lastSeenAt,
        LocalDateTime createdAt) {}
