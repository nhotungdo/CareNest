package com.carenest.backend.dto.response;

public record DueReminderResponse(
        String id,
        String elderId,
        String reminderTitle,
        String voicePromptText,
        String remindTime,
        Boolean isDailyFixed,
        String audioBase64,
        boolean triggeredManually) {}
