package com.carenest.backend.dto.request;

import com.carenest.backend.enums.RecruitmentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

public record CaregiverReviewRequest(@NotNull RecruitmentStatus decision,
        @NotNull LocalDateTime submittedAt, @Size(max = 1000) String reason) {}
