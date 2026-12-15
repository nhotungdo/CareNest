package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApiKeyRotateRequest(
        @NotBlank(message = "Giá trị API Key mới không được để trống")
        @Size(max = 512)
        String newApiKeyValue,
        @Size(max = 120)
        String name,
        Boolean revokeOldKey) {
}
