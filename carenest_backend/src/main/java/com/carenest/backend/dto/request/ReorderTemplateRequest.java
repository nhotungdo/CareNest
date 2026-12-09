package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Min;

public record ReorderTemplateRequest(
        String direction,
        @Min(1) Integer sortOrder) {}
