package com.carenest.backend.entity;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.WorkShift;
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
        @UniqueConstraint(name = "uk_staffs_email", columnNames = {"email"}),
        @UniqueConstraint(name = "uk_staffs_phone", columnNames = {"phone"})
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_admin_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_staffs_admin"))
    private Admin createdByAdmin;

    @Column(name = "email", nullable = false, length = 120)
    private String email;

    @Column(name = "password_hash", nullable = false, columnDefinition = "TEXT")
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "phone", nullable = false, length = 10)
    private String phone;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "work_shift", nullable = false, length = 20)
    private WorkShift workShift = WorkShift.MORNING;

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
