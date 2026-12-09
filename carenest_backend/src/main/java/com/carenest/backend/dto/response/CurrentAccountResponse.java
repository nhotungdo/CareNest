package com.carenest.backend.dto.response;

import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;

public record CurrentAccountResponse(
        String id,
        UserRole role,
        String email,
        String phone,
        String fullName,
        String status,
        WorkShift workShift,
        RecruitmentStatus recruitmentStatus) {}
