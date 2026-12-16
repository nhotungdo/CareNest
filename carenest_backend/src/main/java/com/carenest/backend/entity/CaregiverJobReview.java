package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "caregiver_job_reviews")
@Getter
@Setter
public class CaregiverJobReview {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "booking_id", length = 36)
    private String bookingId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", insertable = false, updatable = false)
    private ServiceRequest booking;

    @Column(nullable = false)
    private byte stars;

    @Column(length = 500)
    private String comment;

    @Column(name = "reviewed_at", nullable = false)
    private LocalDateTime reviewedAt;
}
