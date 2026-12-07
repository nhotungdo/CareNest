package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateFamilyLinkRequest(
        @NotNull @Positive Long elderlyUserId,
        @NotNull @Positive Long relativeUserId,
        @NotBlank @Size(max = 60) String relationship) {}
