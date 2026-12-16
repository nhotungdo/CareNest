package com.carenest.backend.entity;

import com.carenest.backend.enums.AttendanceStatus;
import com.carenest.backend.enums.WorkShift;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "staff_attendance_logs", indexes = {
        @Index(name = "idx_staff_attendance_staff_date", columnList = "staff_id, work_date"),
        @Index(name = "idx_staff_attendance_date_status", columnList = "work_date, attendance_status"),
        @Index(name = "idx_staff_attendance_shift", columnList = "shift_id")
})
@Getter
@Setter
public class StaffAttendanceLog {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_staff_attendance_staff"))
    private Staff staff;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shift_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_staff_attendance_shift"))
    private MonitoringShift shift;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "work_shift", length = 20)
    private WorkShift workShift;

    @Column(name = "check_in_at", nullable = false)
    private LocalDateTime checkInAt;

    @Column(name = "check_out_at")
    private LocalDateTime checkOutAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "attendance_status", nullable = false, length = 20)
    private AttendanceStatus attendanceStatus = AttendanceStatus.CHECKED_IN;

    @Column(name = "check_in_source", nullable = false, length = 20)
    private String checkInSource = "LOGIN";

    @Column(name = "check_out_source", length = 20)
    private String checkOutSource;

    @Column(name = "note", length = 255)
    private String note;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
