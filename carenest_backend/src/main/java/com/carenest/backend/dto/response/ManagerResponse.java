package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AccountStatus;
import java.time.LocalDateTime;

public record ManagerResponse(
        String id,
        String email,
        String fullName,
        String phone,
        AccountStatus accountStatus,
        LocalDateTime createdAt) {}
