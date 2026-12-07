package com.carenest.backend.dto.response;

import java.math.BigDecimal;

public record CaregiverResponse(
        Long id,
        Long userId,
        String fullName,
        String avatarUrl,
        String bio,
        Short experienceYears,
        BigDecimal hourlyRate,
        String certifications,
        BigDecimal ratingAvg,
        Long totalReviews) {}
