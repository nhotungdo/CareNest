package com.carenest.backend.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record AdminPromptTemplateRequest(
        @Size(max = 64) String code,
        @NotBlank @Size(max = 120) String name,
        @Size(max = 40) String styleCategory,
        @NotBlank String systemPrompt,
        @NotBlank String safetyGuardrails,
        @NotBlank @Size(max = 255) String sampleGreeting,
        @Size(max = 80) String modelName,
        @DecimalMin("0.00") @DecimalMax("2.00") BigDecimal temperature) {}
