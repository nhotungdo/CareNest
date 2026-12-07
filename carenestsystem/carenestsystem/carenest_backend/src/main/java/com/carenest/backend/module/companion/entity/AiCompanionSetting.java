package com.carenest.backend.module.companion.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "ai_companion_settings")
public class AiCompanionSetting {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "elder_id", nullable = false, unique = true, length = 36)
    private String elderId;

    @Column(name = "prompt_template_id", nullable = false, length = 36)
    private String promptTemplateId;

    @Column(name = "voice_profile_id", nullable = false, length = 36)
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

    @Column(name = "updated_by_family_id", length = 36)
    private String updatedByFamilyId;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public String getId() { return id; }
    public String getElderId() { return elderId; }
    public void setElderId(String elderId) { this.elderId = elderId; }
    public String getPromptTemplateId() { return promptTemplateId; }
    public void setPromptTemplateId(String promptTemplateId) { this.promptTemplateId = promptTemplateId; }
    public String getVoiceProfileId() { return voiceProfileId; }
    public void setVoiceProfileId(String voiceProfileId) { this.voiceProfileId = voiceProfileId; }
    public String getCompanionName() { return companionName; }
    public void setCompanionName(String companionName) { this.companionName = companionName; }
    public String getElderHonorific() { return elderHonorific; }
    public void setElderHonorific(String elderHonorific) { this.elderHonorific = elderHonorific; }
    public String getAiSelfPronoun() { return aiSelfPronoun; }
    public void setAiSelfPronoun(String aiSelfPronoun) { this.aiSelfPronoun = aiSelfPronoun; }
    public BigDecimal getSpeechRate() { return speechRate; }
    public void setSpeechRate(BigDecimal speechRate) { this.speechRate = speechRate; }
    public Integer getVolumeLevel() { return volumeLevel; }
    public void setVolumeLevel(Integer volumeLevel) { this.volumeLevel = volumeLevel; }
    public String getMicSensitivity() { return micSensitivity; }
    public void setMicSensitivity(String micSensitivity) { this.micSensitivity = micSensitivity; }
    public Boolean getWakeWordEnabled() { return wakeWordEnabled; }
    public void setWakeWordEnabled(Boolean wakeWordEnabled) { this.wakeWordEnabled = wakeWordEnabled; }
    public LocalTime getQuietHoursStart() { return quietHoursStart; }
    public void setQuietHoursStart(LocalTime quietHoursStart) { this.quietHoursStart = quietHoursStart; }
    public LocalTime getQuietHoursEnd() { return quietHoursEnd; }
    public void setQuietHoursEnd(LocalTime quietHoursEnd) { this.quietHoursEnd = quietHoursEnd; }
    public String getCustomFamilyInstructions() { return customFamilyInstructions; }
    public void setCustomFamilyInstructions(String customFamilyInstructions) { this.customFamilyInstructions = customFamilyInstructions; }
    public Boolean getAutoEscalateDistress() { return autoEscalateDistress; }
    public void setAutoEscalateDistress(Boolean autoEscalateDistress) { this.autoEscalateDistress = autoEscalateDistress; }
    public Integer getConfigVersion() { return configVersion; }
    public void setConfigVersion(Integer configVersion) { this.configVersion = configVersion; }
    public String getUpdatedByFamilyId() { return updatedByFamilyId; }
    public void setUpdatedByFamilyId(String updatedByFamilyId) { this.updatedByFamilyId = updatedByFamilyId; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
