package com.carenest.backend.dto.response;

import com.carenest.backend.enums.BookingStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BookingResponse(
        Long id,
        Long elderlyUserId,
        Long bookedByUserId,
        Long caregiverUserId,
        Long serviceId,
        LocalDateTime scheduledAt,
        Integer durationMinutes,
        BigDecimal totalPrice,
        BookingStatus status,
        String notes,
        String address,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
