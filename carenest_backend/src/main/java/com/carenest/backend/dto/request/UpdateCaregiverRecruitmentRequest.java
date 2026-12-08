package com.carenest.backend.dto.request;

import com.carenest.backend.enums.RecruitmentStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateCaregiverRecruitmentRequest(@NotNull RecruitmentStatus status) {}
