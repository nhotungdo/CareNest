package com.carenest.backend.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public record VitalBatchSyncResponse(
        int receivedCount,
        int savedCount,
        int deduplicatedCount,
        int redAlertCount,
        int yellowAlertCount,
        List<String> processedClientSampleIds,
        List<String> triggeredAlertIds,
        Integer batteryPercent,
        LocalDateTime syncedAt) {}
