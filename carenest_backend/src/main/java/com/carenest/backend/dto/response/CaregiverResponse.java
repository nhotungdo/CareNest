package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;

public record CaregiverResponse(
        String id,
        String phone,
        String fullName,
        String personalBio,
        JsonNode skills,
        JsonNode desiredJobs,
        RecruitmentStatus recruitmentStatus,
        AccountStatus accountStatus,
        LocalDateTime createdAt,
        String preferredWorkArea) {

    public CaregiverResponse(String id, String phone, String fullName,
            RecruitmentStatus recruitmentStatus, AccountStatus accountStatus, LocalDateTime createdAt) {
        this(id, phone, fullName, null, null, null, recruitmentStatus, accountStatus, createdAt, null);
    }
}
