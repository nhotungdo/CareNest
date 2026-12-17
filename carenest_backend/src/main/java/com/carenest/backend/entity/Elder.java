package com.carenest.backend.entity;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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

    @OneToMany(mappedBy = "elder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("isPrimary DESC, createdAt ASC")
    private List<ElderGuardian> guardians = new ArrayList<>();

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
    private String relationshipWithFamily = "Người giám hộ";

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

    public ElderGuardian linkGuardian(FamilyMember familyMember, String relationship, boolean primary) {
        if (guardians == null) {
            guardians = new ArrayList<>();
        }
        if (familyMember != null && familyMember.getId() != null) {
            String targetGuardianId = familyMember.getId();
            for (ElderGuardian existing : guardians) {
                if (existing.getFamilyMember() != null
                        && targetGuardianId.equals(existing.getFamilyMember().getId())) {
                    if (relationship != null && !relationship.isBlank()) {
                        existing.setRelationshipWithElder(relationship.trim());
                    }
                    if (primary && guardians.stream().noneMatch(g -> Boolean.TRUE.equals(g.getIsPrimary()))) {
                        existing.setIsPrimary(true);
                    }
                    return existing;
                }
            }
        }
        ElderGuardian link = new ElderGuardian();
        link.setElder(this);
        link.setFamilyMember(familyMember);
        link.setRelationshipWithElder(relationship != null && !relationship.isBlank()
                ? relationship.trim()
                : "Người giám hộ");
        link.setIsPrimary(primary);
        guardians.add(link);
        return link;
    }

    public FamilyMember primaryGuardian() {
        if (guardians == null || guardians.isEmpty()) {
            return null;
        }
        return guardians.stream()
                .filter(g -> Boolean.TRUE.equals(g.getIsPrimary()))
                .findFirst()
                .orElse(guardians.getFirst())
                .getFamilyMember();
    }

    public FamilyMember getFamilyMember() {
        return primaryGuardian();
    }

    @Column(name = "companion_settings_json", columnDefinition = "JSON")
    private String companionSettingsJson;

    @Column(name = "medical_attachments_json", columnDefinition = "JSON")
    private String medicalAttachmentsJson;

    public void setFamilyMember(FamilyMember familyMember) {
        if (guardians == null) {
            guardians = new ArrayList<>();
        }
        guardians.clear();
        if (familyMember != null) {
            linkGuardian(familyMember, relationshipWithFamily, true);
        }
    }
}
