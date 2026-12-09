package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import java.time.LocalDateTime;

public record CaregiverResponse(
        String id,
        String phone,
        String fullName,
        RecruitmentStatus recruitmentStatus,
        AccountStatus accountStatus,
        LocalDateTime createdAt) {}
