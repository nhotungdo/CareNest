package com.carenest.backend.dto.response;

import com.carenest.backend.enums.UserRole;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record UserResponse(
        Long id,
        String fullName,
        String phone,
        String email,
        UserRole role,
        String avatarUrl,
        LocalDate dateOfBirth,
        String address,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
