package com.carenest.backend.entity;

import com.carenest.backend.enums.ServiceRequestStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "service_requests", indexes = {
        @Index(name = "idx_service_requests_status", columnList = "status")
})
@Getter
@Setter
public class ServiceRequest {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_elder"))
    private Elder elder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "smartwatch_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_watch"))
    private Smartwatch smartwatch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_member_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_family"))
    private FamilyMember familyMember;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_manager"))
    private Manager manager;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caregiver_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_caregiver"))
    private Caregiver caregiver;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "elder_voice_transcript", columnDefinition = "TEXT")
    private String elderVoiceTranscript;

    @Column(name = "requested_time", nullable = false)
    private LocalDateTime requestedTime;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private ServiceRequestStatus status = ServiceRequestStatus.DRAFT_WAITING_FAMILY;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
