package com.carenest.backend.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PromptTemplateResponse(
        String id,
        String code,
        String name,
        String styleCategory,
        String systemPrompt,
        String safetyGuardrails,
        String sampleGreeting,
        String modelName,
        BigDecimal temperature,
        Integer currentVersion,
        String status,
        Boolean isDefault,
        LocalDateTime updatedAt) {}
