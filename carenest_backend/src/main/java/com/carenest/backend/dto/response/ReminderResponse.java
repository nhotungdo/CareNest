package com.carenest.backend.dto.response;



public record ReminderResponse(
        String id,
        String elderId,
        String reminderTitle,
        String remindTime,
        Boolean isDailyFixed,
        Boolean isActive) {}
