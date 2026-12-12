package com.carenest.backend.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public record VerificationTemplateResponse(
        String id,
        String triggerSource,
        String title,
        List<String> questions,
        Integer sortOrder,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
