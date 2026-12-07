package com.carenest.backend.module.companion.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "ai_companion_sessions")
public class AiCompanionSession {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "elder_id", nullable = false, length = 36)
    private String elderId;

    @Column(name = "smartwatch_id", length = 36)
    private String smartwatchId;

    @Column(name = "trigger_type", nullable = false, length = 30)
    private String triggerType = "MANUAL_PTT";

    @Column(name = "applied_template_id", length = 36)
    private String appliedTemplateId;

    @Column(name = "applied_config_version", nullable = false)
    private Integer appliedConfigVersion = 1;

    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "turn_count", nullable = false)
    private Integer turnCount = 0;

    @Column(name = "safety_escalated", nullable = false)
    private Boolean safetyEscalated = false;

    @Column(name = "emergency_alert_id", length = 36)
    private String emergencyAlertId;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt = LocalDateTime.now();

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    public String getId() { return id; }
    public String getElderId() { return elderId; }
    public void setElderId(String elderId) { this.elderId = elderId; }
    public String getSmartwatchId() { return smartwatchId; }
    public void setSmartwatchId(String smartwatchId) { this.smartwatchId = smartwatchId; }
    public String getTriggerType() { return triggerType; }
    public void setTriggerType(String triggerType) { this.triggerType = triggerType; }
    public String getAppliedTemplateId() { return appliedTemplateId; }
    public void setAppliedTemplateId(String appliedTemplateId) { this.appliedTemplateId = appliedTemplateId; }
    public Integer getAppliedConfigVersion() { return appliedConfigVersion; }
    public void setAppliedConfigVersion(Integer appliedConfigVersion) { this.appliedConfigVersion = appliedConfigVersion; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getTurnCount() { return turnCount; }
    public void setTurnCount(Integer turnCount) { this.turnCount = turnCount; }
    public Boolean getSafetyEscalated() { return safetyEscalated; }
    public void setSafetyEscalated(Boolean safetyEscalated) { this.safetyEscalated = safetyEscalated; }
    public String getEmergencyAlertId() { return emergencyAlertId; }
    public void setEmergencyAlertId(String emergencyAlertId) { this.emergencyAlertId = emergencyAlertId; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
}
