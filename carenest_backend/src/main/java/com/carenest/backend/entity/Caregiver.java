package com.carenest.backend.entity;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.RecruitmentStatus;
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
@Table(name = "caregivers", uniqueConstraints = {
        @UniqueConstraint(name = "uk_caregivers_phone", columnNames = {"phone"})
})
@Getter
@Setter
public class Caregiver {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_manager_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_caregivers_manager"))
    private Manager approvedByManager;

    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "password_hash", nullable = false, columnDefinition = "TEXT")
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "personal_bio", columnDefinition = "TEXT")
    private String personalBio;

    @Column(name = "experience_years")
    private Integer experienceYears;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "skills")
    private JsonNode skills;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "desired_jobs")
    private JsonNode desiredJobs;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "specialty_groups")
    private JsonNode specialtyGroups;

    @Column(name = "preferred_work_area", length = 255)
    private String preferredWorkArea;

    @Column(name = "registration_work_address", length = 255)
    private String registrationWorkAddress;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "recruitment_status", nullable = false, length = 20)
    private RecruitmentStatus recruitmentStatus = RecruitmentStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Column(name = "availability_json", columnDefinition = "JSON")
    private String availabilityJson;

    @Column(name = "documents_json", columnDefinition = "JSON")
    private String documentsJson;

    @Column(name = "wallet_balance_vnd", nullable = false)
    private Long walletBalanceVnd = 0L;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
