package com.carenest.backend.module.reminder.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "reminders")
public class Reminder {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "elder_id", nullable = false, length = 36)
    private String elderId;

    @Column(name = "smartwatch_id", nullable = false, length = 36)
    private String smartwatchId;

    @Column(name = "family_member_id", nullable = false, length = 36)
    private String familyMemberId;

    @Column(name = "reminder_title", nullable = false, length = 150)
    private String reminderTitle;

    @Column(name = "voice_prompt_text", nullable = false, columnDefinition = "TEXT")
    private String voicePromptText;

    @Column(name = "remind_time", nullable = false, length = 5)
    private String remindTime;

    @Column(name = "is_daily_fixed", nullable = false)
    private Boolean isDailyFixed = true;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "last_reminded_at")
    private LocalDateTime lastRemindedAt;

    public String getId() { return id; }
    public String getElderId() { return elderId; }
    public void setElderId(String elderId) { this.elderId = elderId; }
    public String getSmartwatchId() { return smartwatchId; }
    public void setSmartwatchId(String smartwatchId) { this.smartwatchId = smartwatchId; }
    public String getFamilyMemberId() { return familyMemberId; }
    public void setFamilyMemberId(String familyMemberId) { this.familyMemberId = familyMemberId; }
    public String getReminderTitle() { return reminderTitle; }
    public void setReminderTitle(String reminderTitle) { this.reminderTitle = reminderTitle; }
    public String getVoicePromptText() { return voicePromptText; }
    public void setVoicePromptText(String voicePromptText) { this.voicePromptText = voicePromptText; }
    public String getRemindTime() { return remindTime; }
    public void setRemindTime(String remindTime) { this.remindTime = remindTime; }
    public Boolean getIsDailyFixed() { return isDailyFixed; }
    public void setIsDailyFixed(Boolean isDailyFixed) { this.isDailyFixed = isDailyFixed; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
    public LocalDateTime getLastRemindedAt() { return lastRemindedAt; }
    public void setLastRemindedAt(LocalDateTime lastRemindedAt) { this.lastRemindedAt = lastRemindedAt; }
}
