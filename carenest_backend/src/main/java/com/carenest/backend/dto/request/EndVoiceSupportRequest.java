package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Size;

public record EndVoiceSupportRequest(
        @Size(max = 1000)
        String summaryNote,
        Boolean cancelled
) {}
