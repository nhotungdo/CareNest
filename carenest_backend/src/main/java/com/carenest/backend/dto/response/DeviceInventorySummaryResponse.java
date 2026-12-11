package com.carenest.backend.dto.response;

import java.util.List;

public record DeviceInventorySummaryResponse(
        long totalCameras,
        long inStockCameras,
        long assignedCameras,
        long totalSmartwatches,
        long inStockSmartwatches,
        long assignedSmartwatches,
        List<DeviceInventoryResponse> items) {}
