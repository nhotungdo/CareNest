package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CaregiverWorkAreaRequest(@NotBlank @Size(max = 255) String preferredWorkArea) {}
