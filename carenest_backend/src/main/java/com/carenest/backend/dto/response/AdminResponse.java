package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AdminStatus;
import java.time.LocalDateTime;

public record AdminResponse(
        String id,
        String username,
        String email,
        String fullName,
        String phone,
        AdminStatus status,
        LocalDateTime createdAt) {}
