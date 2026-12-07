package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record CreateBookingRequest(
        @NotNull @Positive Long elderlyUserId,
        @NotNull @Positive Long serviceId,
        @Positive Long caregiverUserId,
        @NotNull @Future LocalDateTime scheduledAt,
        @NotBlank @Size(max = 255) String address,
        @Size(max = 2000) String notes) {}
