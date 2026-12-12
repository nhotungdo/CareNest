package com.carenest.backend.entity;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.fasterxml.jackson.databind.JsonNode;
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
@Table(name = "elders", uniqueConstraints = {
        @UniqueConstraint(name = "uk_elders_phone", columnNames = {"phone"})
}, indexes = {
        @Index(name = "idx_elders_family", columnList = "family_member_id"),
        @Index(name = "idx_elders_manager", columnList = "managed_by_manager_id"),
        @Index(name = "idx_elders_staff", columnList = "assigned_staff_id")
})
@Getter
@Setter
public class Elder {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "family_member_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_elders_family"))
    private FamilyMember familyMember;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "managed_by_manager_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_elders_manager"))
    private Manager managedByManager;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_staff_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_elders_staff"))
    private Staff assignedStaff;

    @Column(name = "phone", length = 20)
    private String phone;

    @Column(name = "password_hash", columnDefinition = "TEXT")
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "account_status", nullable = false, length = 20)
    private AccountStatus accountStatus = AccountStatus.ACTIVE;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "gender", nullable = false, length = 10)
    private Gender gender;

    @Column(name = "relationship_with_family", length = 50)
    private String relationshipWithFamily;

    @Column(name = "home_address", nullable = false, columnDefinition = "TEXT")
    private String homeAddress;

    @Column(name = "medical_history_notes", columnDefinition = "TEXT")
    private String medicalHistoryNotes;

    @Column(name = "local_emergency_phone", length = 20)
    private String localEmergencyPhone;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "emergency_contacts")
    private JsonNode emergencyContacts;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "profile_status", nullable = false, length = 20)
    private ElderProfileStatus profileStatus = ElderProfileStatus.ACTIVE;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
