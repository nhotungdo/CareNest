package com.carenest.backend.dto.request;

import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DeviceInventoryUpsertRequest(
        @NotNull DeviceInventoryType deviceType,
        @NotBlank @Size(max = 80) String serialNumber,
        @NotBlank @Size(max = 80) String modelName,
        DeviceInventoryStatus inventoryStatus,
        String assignedElderId) {}
