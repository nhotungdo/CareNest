package com.carenest.backend.dto.request;

import com.carenest.backend.enums.RecruitmentStatus;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotNull;

public record CaregiverApprovalRequest(
        @JsonAlias("status")
        @NotNull RecruitmentStatus recruitmentStatus) {}
