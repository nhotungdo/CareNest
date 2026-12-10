package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ReminderRequest(
        @NotBlank @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String elderId,
        @Pattern(regexp = "^$|^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$") String smartwatchId,
        @NotBlank @Size(max = 150) String reminderTitle,
        @NotBlank @Size(max = 500) String voicePromptText,
        @NotBlank @Pattern(regexp = "(?:[01][0-9]|2[0-3]):[0-5][0-9]") String remindTime,
        Boolean isDailyFixed,
        Boolean isActive) {
    public ReminderRequest(
            String elderId,
            String smartwatchId,
            String reminderTitle,
            String voicePromptText,
            String remindTime) {
        this(elderId, smartwatchId, reminderTitle, voicePromptText, remindTime, true, true);
    }
}
