package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "ai_companion_sessions", indexes = {
        @Index(name = "idx_ai_sessions_elder_started", columnList = "elder_id, started_at DESC")
})
@Getter
@Setter
@DynamicInsert
public class AiCompanionSession {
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
    @Column(name = "smartwatch_id", length = 36, columnDefinition = "CHAR(36)")
    private String smartwatchId;

    @Column(name = "trigger_type", nullable = false, length = 30)
    private String triggerType = "MANUAL_PTT";

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "applied_template_id", length = 36, columnDefinition = "CHAR(36)")
    private String appliedTemplateId;

    @Column(name = "applied_config_version", nullable = false)
    private Integer appliedConfigVersion = 1;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "turn_count", nullable = false)
    private Integer turnCount = 0;

    @Column(name = "overall_sentiment", nullable = false, length = 20)
    private String overallSentiment = "UNKNOWN";

    @Column(name = "summary_text", columnDefinition = "TEXT")
    private String summaryText;

    @Column(name = "safety_escalated", nullable = false)
    private Boolean safetyEscalated = false;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "emergency_alert_id", length = 36, columnDefinition = "CHAR(36)")
    private String emergencyAlertId;

    @Column(name = "turns_json", columnDefinition = "JSON")
    private String turnsJson;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt = LocalDateTime.now();

    @Column(name = "ended_at")
    private LocalDateTime endedAt;
}
