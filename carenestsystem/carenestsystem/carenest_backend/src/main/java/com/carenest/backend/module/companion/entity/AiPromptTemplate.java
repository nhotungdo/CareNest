package com.carenest.backend.module.companion.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "ai_prompt_templates")
public class AiPromptTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(nullable = false, unique = true, length = 64)
    private String code;

    @Column(nullable = false, length = 120)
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
    private String modelName = "gemini-2.5-flash";

    @Column(nullable = false, precision = 3, scale = 2)
    private BigDecimal temperature = new BigDecimal("0.60");

    @Column(name = "current_version", nullable = false)
    private Integer currentVersion = 1;

    @Column(nullable = false, length = 20)
    private String status = "PUBLISHED";

    @Column(name = "is_default", nullable = false)
    private Boolean isDefault = false;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public String getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getStyleCategory() { return styleCategory; }
    public void setStyleCategory(String styleCategory) { this.styleCategory = styleCategory; }
    public String getSystemPrompt() { return systemPrompt; }
    public void setSystemPrompt(String systemPrompt) { this.systemPrompt = systemPrompt; }
    public String getSafetyGuardrails() { return safetyGuardrails; }
    public void setSafetyGuardrails(String safetyGuardrails) { this.safetyGuardrails = safetyGuardrails; }
    public String getSampleGreeting() { return sampleGreeting; }
    public void setSampleGreeting(String sampleGreeting) { this.sampleGreeting = sampleGreeting; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public BigDecimal getTemperature() { return temperature; }
    public void setTemperature(BigDecimal temperature) { this.temperature = temperature; }
    public Integer getCurrentVersion() { return currentVersion; }
    public void setCurrentVersion(Integer currentVersion) { this.currentVersion = currentVersion; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Boolean getIsDefault() { return isDefault; }
    public void setIsDefault(Boolean isDefault) { this.isDefault = isDefault; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
