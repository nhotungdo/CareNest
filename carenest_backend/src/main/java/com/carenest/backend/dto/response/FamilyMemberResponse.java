package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AccountStatus;
import java.time.LocalDateTime;

public record FamilyMemberResponse(
        String id,
        String phone,
        String email,
        String fullName,
        AccountStatus accountStatus,
        LocalDateTime createdAt) {}
