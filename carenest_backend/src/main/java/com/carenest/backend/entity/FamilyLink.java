package com.carenest.backend.entity;

import com.carenest.backend.enums.FamilyLinkStatus;
import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "family_links", uniqueConstraints = {
        @UniqueConstraint(name = "uq_family_links_pair", columnNames = {"elderly_user_id", "relative_user_id"})
})
public class FamilyLink {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, columnDefinition = "BIGINT UNSIGNED")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elderly_user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_family_links_elderly"))
    private User elderlyUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "relative_user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_family_links_relative"))
    private User relativeUser;

    @Column(name = "relationship", nullable = false, length = 60)
    private String relationship;

    @Column(name = "is_primary_contact", nullable = false, columnDefinition = "TINYINT(1)")
    private Boolean isPrimaryContact = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, columnDefinition = "ENUM('pending', 'active', 'revoked')")
    private FamilyLinkStatus status = FamilyLinkStatus.active;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
