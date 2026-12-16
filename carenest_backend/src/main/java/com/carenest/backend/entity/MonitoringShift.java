package com.carenest.backend.entity;

import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.WorkShift;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "monitoring_shifts", indexes = {
        @Index(name = "idx_monitoring_shifts_staff_date", columnList = "staff_id, shift_date"),
        @Index(name = "idx_monitoring_shifts_date_status", columnList = "shift_date, shift_status")
})
@Getter
@Setter
public class MonitoringShift {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_monitoring_shifts_staff"))
    private Staff staff;

    @Column(name = "shift_date", nullable = false)
    private LocalDate shiftDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "work_shift", nullable = false, length = 20)
    private WorkShift workShift = WorkShift.AFTERNOON;

    @Column(name = "shift_start", nullable = false)
    private LocalTime shiftStart;

    @Column(name = "shift_end", nullable = false)
    private LocalTime shiftEnd;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "shift_status", nullable = false, length = 20)
    private ShiftStatus shiftStatus = ShiftStatus.SCHEDULED;

    @Column(name = "note", length = 255)
    private String note;

    @Column(name = "check_in_at")
    private LocalDateTime checkInAt;

    @Column(name = "check_out_at")
    private LocalDateTime checkOutAt;

    @Column(name = "elder_ids_json", columnDefinition = "JSON")
    private String elderIdsJson;

    @Transient
    private List<MonitoringShiftElder> shiftElders = new ArrayList<>();

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
