package com.carenest.backend.dto.response;

import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackSenderType;
import com.carenest.backend.enums.FeedbackStatus;
import java.time.LocalDateTime;

public record FeedbackResponse(
        String id,
        FeedbackCategory category,
        FeedbackSenderType senderType,
        FeedbackStatus status,
        LocalDateTime createdAt,
        String content) {}
