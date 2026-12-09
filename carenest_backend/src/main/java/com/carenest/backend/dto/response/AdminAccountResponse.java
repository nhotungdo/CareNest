package com.carenest.backend.dto.response;

import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDateTime;

public record AdminAccountResponse(
        String id,
        UserRole role,
        UserRole accountType,
        String identifier,
        String phone,
        String fullName,
        String status,
        boolean locked,
        WorkShift workShift,
        RecruitmentStatus recruitmentStatus,
        LocalDateTime createdAt) {}
