package com.carenest.backend.dto.request;

import com.carenest.backend.enums.AlertTriggerSource;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record VerificationTemplateRequest(
        @NotNull AlertTriggerSource triggerSource,
        @NotBlank @Size(max = 150) String title,
        @NotEmpty @Size(max = 10) List<@NotBlank @Size(max = 300) String> questions,
        @Min(1) Integer sortOrder,
        Boolean isActive) {}
