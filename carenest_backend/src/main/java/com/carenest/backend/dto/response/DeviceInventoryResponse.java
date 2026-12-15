package com.carenest.backend.dto.response;

import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import java.time.LocalDateTime;

public record DeviceInventoryResponse(
        String id,
        DeviceInventoryType deviceType,
        String serialNumber,
        String modelName,
        DeviceInventoryStatus inventoryStatus,
        String assignedElderId,
        String assignedElderName,
        LocalDateTime assignedAt,
        LocalDateTime createdAt) {}
