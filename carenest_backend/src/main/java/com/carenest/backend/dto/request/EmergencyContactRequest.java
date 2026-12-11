package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmergencyContactRequest(
        @NotBlank @Size(max = 120) String name,
        @Size(max = 60) String relationship,
        @NotBlank @Size(max = 20) String phone,
        Boolean isPrimary,
        @Size(max = 255) String note) {}
