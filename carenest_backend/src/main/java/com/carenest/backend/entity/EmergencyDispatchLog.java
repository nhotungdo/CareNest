package com.carenest.backend.entity;

import com.carenest.backend.enums.DispatchStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "emergency_dispatch_logs", indexes = {
        @Index(name = "idx_dispatch_alert_time", columnList = "alert_id, dispatched_at"),
        @Index(name = "idx_dispatch_staff", columnList = "staff_id")
})
@Getter
@Setter
@DynamicInsert
public class EmergencyDispatchLog {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alert_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_dispatch_alert"))
    private EmergencyAlert alert;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "problem_solving_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_dispatch_ps"))
    private ProblemSolving problemSolving;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_dispatch_staff"))
    private Staff staff;

    @Column(name = "dispatch_hotline", nullable = false, length = 30)
    private String dispatchHotline = "115";

    @Column(name = "dispatch_unit", length = 120)
    private String dispatchUnit;

    @Column(name = "elder_address_snapshot", columnDefinition = "TEXT")
    private String elderAddressSnapshot;

    @Column(name = "symptoms_note", columnDefinition = "TEXT")
    private String symptomsNote;

    @Column(name = "guardian_name", length = 120)
    private String guardianName;

    @Column(name = "guardian_phone", length = 20)
    private String guardianPhone;

    @Column(name = "guardian_notified", nullable = false)
    private Boolean guardianNotified = false;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "dispatch_status", nullable = false, length = 30)
    private DispatchStatus dispatchStatus = DispatchStatus.DISPATCHED;

    @Column(name = "dispatched_at", nullable = false)
    private LocalDateTime dispatchedAt = LocalDateTime.now();
}
