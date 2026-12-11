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
@Table(name = "ai_prompt_templates", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ai_prompt_templates_code", columnNames = {"code"})
})
@Getter
@Setter
@DynamicInsert
public class AiPromptTemplate {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "code", nullable = false, length = 64)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "style_category", nullable = false, length = 40)
    private String styleCategory = "FAMILY_WARM";

    @Column(name = "system_prompt", nullable = false, columnDefinition = "TEXT")
    private String systemPrompt;

    @Column(name = "safety_guardrails", nullable = false, columnDefinition = "TEXT")
    private String safetyGuardrails;

    @Column(name = "sample_greeting", nullable = false, length = 255)
    private String sampleGreeting;

    @Column(name = "model_name", nullable = false, length = 80)
    private String modelName = "gemini-3.5-flash-lite";

    @Column(name = "temperature", nullable = false, precision = 3, scale = 2)
    private BigDecimal temperature = new BigDecimal("0.60");

    @Column(name = "current_version", nullable = false)
    private Integer currentVersion = 1;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "PUBLISHED";

    @Column(name = "is_default", nullable = false)
    private Boolean isDefault = false;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "updated_by_admin_id", length = 36, columnDefinition = "CHAR(36)")
    private String updatedByAdminId;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
}
