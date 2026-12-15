package com.carenest.backend.dto.request;

import com.carenest.backend.enums.DeviceInventoryType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record DeviceInventoryImportRequest(
        @NotEmpty @Valid List<Item> items) {
    public record Item(
            DeviceInventoryType deviceType,
            @NotBlank @Size(max = 80) String serialNumber,
            @NotBlank @Size(max = 80) String modelName,
            String assignedElderId) {}
}
