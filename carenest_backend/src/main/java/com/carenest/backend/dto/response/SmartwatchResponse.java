package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record SmartwatchResponse(
        String id,
        String elderId,
        Integer batteryPercent,
        Boolean isConnected,
        LocalDateTime lastSyncAt) {}
