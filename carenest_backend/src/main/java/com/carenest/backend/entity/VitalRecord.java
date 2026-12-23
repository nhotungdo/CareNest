package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "vital_records", indexes = {
        @Index(name = "idx_vital_records_elder_time", columnList = "elder_id, measured_at DESC")
})
@Getter
@Setter
public class VitalRecord {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "smartwatch_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_vital_records_watch"))
    private Smartwatch smartwatch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_vital_records_elder"))
    private Elder elder;

    @Column(name = "heart_rate", nullable = false)
    private Integer heartRate;

    @Column(name = "spo2", nullable = false)
    private Integer spo2;

    @Column(name = "is_violated", nullable = false)
    private Boolean isViolated = false;

    @Column(name = "measured_at", nullable = false)
    private LocalDateTime measuredAt;

    @PrePersist
    void ensureMeasuredAt() {
        if (measuredAt == null) {
            measuredAt = LocalDateTime.now();
        }
    }
}
