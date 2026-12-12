package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WatchLoginRequest(
        @NotBlank @Size(max = 20) String phone
) {
}
