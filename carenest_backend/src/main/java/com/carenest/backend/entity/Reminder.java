package com.carenest.backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "reminders", indexes = {
        @Index(name = "idx_reminders_elder_time", columnList = "elder_id, remind_time")
})
@Getter
@Setter
public class Reminder {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_reminders_elder"))
    private Elder elder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "smartwatch_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_reminders_watch"))
    private Smartwatch smartwatch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_member_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_reminders_family"))
    private FamilyMember familyMember;

    @Column(name = "reminder_title", nullable = false, length = 150)
    private String reminderTitle;

    @Column(name = "voice_prompt_text", nullable = false, columnDefinition = "TEXT")
    private String voicePromptText;

    @Pattern(regexp = "(?:[01][0-9]|2[0-3]):[0-5][0-9]")
    @Column(name = "remind_time", nullable = false, length = 5)
    private String remindTime;

    @Column(name = "is_daily_fixed", nullable = false)
    private Boolean isDailyFixed = true;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Column(name = "last_reminded_at")
    private LocalDateTime lastRemindedAt;
}
