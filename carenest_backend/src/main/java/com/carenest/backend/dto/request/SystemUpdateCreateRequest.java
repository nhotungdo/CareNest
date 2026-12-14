package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SystemUpdateCreateRequest(
        @NotBlank @Size(max = 40) String versionTag,
        @NotBlank @Size(max = 160) String title,
        @Size(max = 30) String environment,
        @NotBlank @Size(max = 4000) String changelog) {
}
