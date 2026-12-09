package com.carenest.backend.dto.response;

import com.carenest.backend.enums.UserRole;
import java.time.LocalDateTime;

public record AccountSummaryResponse(
        String id,
        UserRole accountType,
        String identifier,
        String phone,
        String fullName,
        String status,
        LocalDateTime createdAt) {}
