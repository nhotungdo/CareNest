package com.carenest.backend.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public record ServerHealthResponse(
        String overallStatus,
        LocalDateTime checkedAt,
        long uptimeSeconds,
        int availableProcessors,
        double systemCpuLoadPercent,
        long heapUsedMb,
        long heapMaxMb,
        double heapUsagePercent,
        long diskFreeGb,
        long diskTotalGb,
        boolean databaseConnected,
        long databaseLatencyMs,
        int tableCount,
        long totalRows,
        List<ModuleHealthItem> modules) {

    public record ModuleHealthItem(
            String module,
            String name,
            String status,
            String detail) {
    }
}
