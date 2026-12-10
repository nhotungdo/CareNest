package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record ReminderResponse(
        String id,
        String elderId,
        String smartwatchId,
        String reminderTitle,
        String voicePromptText,
        String remindTime,
        Boolean isDailyFixed,
        Boolean isActive,
        LocalDateTime lastRemindedAt) {}
