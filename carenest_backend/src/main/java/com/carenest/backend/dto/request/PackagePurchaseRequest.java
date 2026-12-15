package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.List;

public record PackagePurchaseRequest(
        @NotBlank @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String elderId,
        String packageName,
        @Min(0) @Max(8) Integer cameraCount,
        Boolean includeSmartwatch,
        List<String> roomNames,
        String packageCode,
        Long amountPaidVnd) {
    public PackagePurchaseRequest(
            String elderId,
            String packageName,
            Integer cameraCount,
            Boolean includeSmartwatch,
            List<String> roomNames) {
        this(elderId, packageName, cameraCount, includeSmartwatch, roomNames, null, null);
    }
}
