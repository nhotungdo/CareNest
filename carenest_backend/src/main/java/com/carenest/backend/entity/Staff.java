package com.carenest.backend.entity;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.WorkShift;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "staffs", uniqueConstraints = {
        @UniqueConstraint(name = "uk_staffs_phone", columnNames = {"phone"}),
        @UniqueConstraint(name = "uk_staffs_code", columnNames = {"staff_code"})
})
@Getter
@Setter
public class Staff {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "staff_code", length = 30)
    private String staffCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_admin_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_staffs_admin"))
    private Admin createdByAdmin;

    @Column(name = "password_hash", nullable = false, columnDefinition = "TEXT")
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "backup_phone", length = 20)
    private String backupPhone;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "work_shift", nullable = false, length = 20)
    private WorkShift workShift = WorkShift.MORNING;

    @Column(name = "monitoring_zone", length = 120)
    private String monitoringZone;

    @Column(name = "emergency_skills", length = 255)
    private String emergencySkills;

    @Column(name = "max_concurrent_elders", nullable = false)
    private Integer maxConcurrentElders = 10;

    @Column(name = "dispatch_notes", columnDefinition = "TEXT")
    private String dispatchNotes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "permissions")
    private JsonNode permissions;

    @Column(name = "is_online_on_duty", nullable = false)
    private Boolean isOnlineOnDuty = false;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
