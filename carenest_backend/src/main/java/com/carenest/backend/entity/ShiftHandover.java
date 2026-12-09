package com.carenest.backend.entity;

import com.carenest.backend.enums.HandoverStatus;
import com.carenest.backend.enums.WorkShift;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "shift_handovers", indexes = {
        @Index(name = "idx_shift_handovers_date_shift", columnList = "shift_date, work_shift"),
        @Index(name = "idx_shift_handovers_from_staff", columnList = "handed_over_by_staff_id"),
        @Index(name = "idx_shift_handovers_status", columnList = "handover_status")
})
@Getter
@Setter
@DynamicInsert
public class ShiftHandover {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shift_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_shift_handovers_shift"))
    private MonitoringShift shift;

    @Column(name = "shift_date", nullable = false)
    private LocalDate shiftDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "work_shift", nullable = false, length = 20)
    private WorkShift workShift;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "handed_over_by_staff_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_shift_handovers_from_staff"))
    private Staff handedOverByStaff;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "received_by_staff_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_shift_handovers_to_staff"))
    private Staff receivedByStaff;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "handover_status", nullable = false, length = 20)
    private HandoverStatus handoverStatus = HandoverStatus.SUBMITTED;

    @Column(name = "open_alerts_snapshot", nullable = false)
    private Integer openAlertsSnapshot = 0;

    @Column(name = "dispatched_115_snapshot", nullable = false)
    private Integer dispatched115Snapshot = 0;

    @Column(name = "summary_note", nullable = false, columnDefinition = "TEXT")
    private String summaryNote;

    @Column(name = "urgent_cases_note", columnDefinition = "TEXT")
    private String urgentCasesNote;

    @Column(name = "device_issues_note", columnDefinition = "TEXT")
    private String deviceIssuesNote;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "checklist_json")
    private JsonNode checklistJson;

    @Column(name = "receiver_note", columnDefinition = "TEXT")
    private String receiverNote;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "acknowledged_at")
    private LocalDateTime acknowledgedAt;
}
