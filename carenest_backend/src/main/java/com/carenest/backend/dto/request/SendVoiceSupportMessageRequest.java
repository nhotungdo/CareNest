package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SendVoiceSupportMessageRequest(
        @NotBlank
        @Size(max = 2000)
        String messageText,
        @Min(0)
        @Max(600)
        Integer audioDurationSec
) {}
