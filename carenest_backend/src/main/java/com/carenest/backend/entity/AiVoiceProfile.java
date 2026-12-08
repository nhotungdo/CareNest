package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "ai_voice_profiles", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ai_voice_profiles_code", columnNames = {"code"})
})
@Getter
@Setter
@DynamicInsert
public class AiVoiceProfile {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "code", nullable = false, length = 64)
    private String code;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "language_code", nullable = false, length = 16)
    private String languageCode = "vi-VN";

    @Column(name = "region", nullable = false, length = 20)
    private String region = "NORTH";

    @Column(name = "gender", nullable = false, length = 10)
    private String gender = "FEMALE";

    @Column(name = "provider_voice_id", nullable = false, length = 120)
    private String providerVoiceId;

    @Column(name = "default_speech_rate", nullable = false, precision = 4, scale = 2)
    private BigDecimal defaultSpeechRate = new BigDecimal("0.90");

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
