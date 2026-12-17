package com.carenest.backend.entity;

import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "emergency_alerts", indexes = {
        @Index(name = "idx_alerts_status_created", columnList = "alert_status, created_at DESC"),
        @Index(name = "idx_alerts_elder", columnList = "elder_id"),
        @Index(name = "idx_alerts_staff", columnList = "assigned_staff_id, alert_status"),
        @Index(name = "idx_alerts_dedup", columnList = "elder_id, trigger_source, alert_status, last_triggered_at")
})
@Getter
@Setter
public class EmergencyAlert {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_alerts_elder"))
    private Elder elder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "camera_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_alerts_camera"))
    private Camera camera;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "smartwatch_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_alerts_watch"))
    private Smartwatch smartwatch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_staff_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_alerts_staff"))
    private Staff assignedStaff;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "trigger_source", nullable = false, length = 30)
    private AlertTriggerSource triggerSource;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "severity", nullable = false, length = 20)
    private AlertSeverity severity = AlertSeverity.CRITICAL;

    @Column(name = "watch_voice_asked", nullable = false)
    private Boolean watchVoiceAsked = false;

    @Column(name = "elder_responded_on_watch", nullable = false)
    private Boolean elderRespondedOnWatch = false;

    @Column(name = "snapshot_clip_url", columnDefinition = "TEXT")
    private String snapshotClipUrl;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "alert_status", nullable = false, length = 20)
    private AlertStatus alertStatus = AlertStatus.NEW;

    @Column(name = "occurrence_count", nullable = false)
    private Integer occurrenceCount = 1;

    @Column(name = "last_triggered_at", nullable = false)
    private LocalDateTime lastTriggeredAt = LocalDateTime.now();

    @Column(name = "is_simulated", nullable = false)
    private Boolean isSimulated = false;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "dispatch_logs_json", columnDefinition = "JSON")
    private String dispatchLogsJson;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
