package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record SmartwatchResponse(
        String id,
        String elderId,
        String serialNumber,
        Integer batteryPercent,
        Boolean isConnected,
        Integer minHeartRateSetup,
        Integer maxHeartRateSetup,
        Integer minSpo2Setup,
        LocalDateTime lastSyncAt) {}
