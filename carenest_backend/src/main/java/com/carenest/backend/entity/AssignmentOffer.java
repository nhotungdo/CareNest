package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "assignment_offers")
@Getter
@Setter
public class AssignmentOffer {
    public enum State { PENDING, ACCEPTED, REJECTED, EXPIRED, UNAVAILABLE }

    @Id @GeneratedValue @UuidGenerator @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", columnDefinition = "CHAR(36)")
    private ServiceRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "caregiver_id", columnDefinition = "CHAR(36)")
    private Caregiver caregiver;

    @Column(nullable = false)
    private int round;

    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private State state;

    private LocalDateTime offeredAt;
    private LocalDateTime expiresAt;
    private LocalDateTime respondedAt;
    private int preferencePoints;
    private int specialtyPoints;
    private int experiencePoints;
    private double distancePoints;
    private Double distanceKm;
    private boolean estimatedDistance;
}
