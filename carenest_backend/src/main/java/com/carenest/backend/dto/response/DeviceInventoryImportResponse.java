package com.carenest.backend.dto.response;

public record DeviceInventoryImportResponse(
        int createdCount,
        int updatedCount,
        DeviceInventorySummaryResponse summary) {}
