package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApiKeyCreateRequest(
        @NotBlank(message = "Tên API Key không được để trống")
        @Size(max = 120)
        String name,
        @Size(max = 60)
        String scope) {
}
