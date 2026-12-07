package com.carenest.backend.module.companion.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "ai_voice_profiles")
public class AiVoiceProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "language_code", nullable = false, length = 16)
    private String languageCode = "vi-VN";

    @Column(nullable = false, length = 20)
    private String region = "NORTH";

    @Column(nullable = false, length = 10)
    private String gender = "FEMALE";

    @Column(name = "provider_voice_id", nullable = false, length = 120)
    private String providerVoiceId;

    @Column(name = "default_speech_rate", nullable = false, precision = 4, scale = 2)
    private BigDecimal defaultSpeechRate = new BigDecimal("0.90");

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public String getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getLanguageCode() { return languageCode; }
    public void setLanguageCode(String languageCode) { this.languageCode = languageCode; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getProviderVoiceId() { return providerVoiceId; }
    public void setProviderVoiceId(String providerVoiceId) { this.providerVoiceId = providerVoiceId; }
    public BigDecimal getDefaultSpeechRate() { return defaultSpeechRate; }
    public void setDefaultSpeechRate(BigDecimal defaultSpeechRate) { this.defaultSpeechRate = defaultSpeechRate; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
}
