package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "ai_companion_settings", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ai_settings_elder", columnNames = {"elder_id"})
})
@Getter
@Setter
@DynamicInsert
public class AiCompanionSetting {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "elder_id", nullable = false, length = 36, columnDefinition = "CHAR(36)")
    private String elderId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "prompt_template_id", nullable = false, length = 36, columnDefinition = "CHAR(36)")
    private String promptTemplateId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "voice_profile_id", nullable = false, length = 36, columnDefinition = "CHAR(36)")
    private String voiceProfileId;

    @Column(name = "companion_name", nullable = false, length = 60)
    private String companionName = "An Nhiên";

    @Column(name = "elder_honorific", nullable = false, length = 40)
    private String elderHonorific = "Bố";

    @Column(name = "ai_self_pronoun", nullable = false, length = 40)
    private String aiSelfPronoun = "Con";

    @Column(name = "speech_rate", nullable = false, precision = 4, scale = 2)
    private BigDecimal speechRate = new BigDecimal("0.90");

    @Column(name = "volume_level", nullable = false)
    private Integer volumeLevel = 85;

    @Column(name = "mic_sensitivity", nullable = false, length = 16)
    private String micSensitivity = "HIGH";

    @Column(name = "wake_word_enabled", nullable = false)
    private Boolean wakeWordEnabled = true;

    @Column(name = "quiet_hours_start", nullable = false)
    private LocalTime quietHoursStart = LocalTime.of(22, 0);

    @Column(name = "quiet_hours_end", nullable = false)
    private LocalTime quietHoursEnd = LocalTime.of(6, 30);

    @Column(name = "custom_family_instructions", columnDefinition = "TEXT")
    private String customFamilyInstructions;

    @Column(name = "auto_escalate_distress", nullable = false)
    private Boolean autoEscalateDistress = true;

    @Column(name = "config_version", nullable = false)
    private Integer configVersion = 1;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "updated_by_family_id", length = 36, columnDefinition = "CHAR(36)")
    private String updatedByFamilyId;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
}
