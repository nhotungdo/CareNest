package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "elder_guardians", uniqueConstraints = {
        @UniqueConstraint(name = "uk_elder_guardians_pair", columnNames = {"elder_id", "family_member_id"})
}, indexes = {
        @Index(name = "idx_elder_guardians_elder", columnList = "elder_id"),
        @Index(name = "idx_elder_guardians_family", columnList = "family_member_id")
})
@Getter
@Setter
public class ElderGuardian {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_elder_guardians_elder"))
    private Elder elder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_member_id", nullable = false, columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_elder_guardians_family"))
    private FamilyMember familyMember;

    @Column(name = "relationship_with_elder", nullable = false, length = 50)
    private String relationshipWithElder = "Người giám hộ";

    @Column(name = "is_primary", nullable = false)
    private Boolean isPrimary = false;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public boolean isPrimary() {
        return Boolean.TRUE.equals(isPrimary);
    }
}
