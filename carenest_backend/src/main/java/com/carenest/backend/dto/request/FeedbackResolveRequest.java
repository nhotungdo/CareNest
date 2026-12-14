package com.carenest.backend.dto.request;

import com.carenest.backend.enums.FeedbackStatus;
import jakarta.validation.constraints.Size;

public record FeedbackResolveRequest(
        FeedbackStatus status,
        @Size(max = 2000) String resolutionNote) {
}
