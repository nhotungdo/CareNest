package com.carenest.backend.entity;

import com.carenest.backend.enums.DeviceRequestStatus;
import com.carenest.backend.enums.DeviceRequestType;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "device_requests", indexes = {
        @Index(name = "idx_device_requests_status_created", columnList = "status, created_at"),
        @Index(name = "idx_device_requests_elder", columnList = "elder_id"),
        @Index(name = "idx_device_requests_family", columnList = "family_member_id")
})
@Getter
@Setter
public class DeviceRequest {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_device_requests_elder"))
    private Elder elder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_member_id", nullable = false, columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_device_requests_family"))
    private FamilyMember familyMember;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "device_type", nullable = false, length = 30)
    private DeviceRequestType deviceType = DeviceRequestType.CAMERA;

    @Column(name = "issue_summary", length = 255)
    private String issueSummary;

    @Column(name = "description", nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "contact_phone", length = 20)
    private String contactPhone;

    @Column(name = "elder_address", nullable = false, columnDefinition = "TEXT")
    private String elderAddress;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private DeviceRequestStatus status = DeviceRequestStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handled_by_admin_id", columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_device_requests_admin"))
    private Admin handledByAdmin;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;
}
