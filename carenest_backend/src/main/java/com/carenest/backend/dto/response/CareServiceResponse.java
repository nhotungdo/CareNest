package com.carenest.backend.dto.response;

import java.math.BigDecimal;

public record CareServiceResponse(
        Long id,
        String name,
        String slug,
        String description,
        BigDecimal price,
        Integer durationMinutes,
        String iconName) {}
