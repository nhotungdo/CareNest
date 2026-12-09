package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AlertTriggerSource;
import java.time.LocalDateTime;
import java.util.List;

public record VerificationTemplateResponse(
        String id,
        AlertTriggerSource triggerSource,
        String title,
        List<String> questions,
        Integer sortOrder,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {}
