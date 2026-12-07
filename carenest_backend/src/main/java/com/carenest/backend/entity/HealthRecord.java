package com.carenest.backend.entity;

import java.math.BigDecimal;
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
@Table(name = "health_records", indexes = {
        @Index(name = "idx_health_records_user_recorded", columnList = "user_id, recorded_at")
})
public class HealthRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, columnDefinition = "BIGINT UNSIGNED")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_health_records_user"))
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", foreignKey = @ForeignKey(name = "fk_health_records_device"))
    private Device device;

    @Column(name = "heart_rate", columnDefinition = "SMALLINT UNSIGNED")
    private Integer heartRate;

    @Column(name = "systolic_bp", columnDefinition = "SMALLINT UNSIGNED")
    private Integer systolicBp;

    @Column(name = "diastolic_bp", columnDefinition = "SMALLINT UNSIGNED")
    private Integer diastolicBp;

    @Column(name = "spo2", columnDefinition = "TINYINT UNSIGNED")
    private Short spo2;

    @Column(name = "temperature", precision = 4, scale = 1)
    private BigDecimal temperature;

    @Column(name = "steps", nullable = false, columnDefinition = "INT UNSIGNED")
    private Long steps = 0L;

    @Generated(event = EventType.INSERT)
    @Column(name = "recorded_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime recordedAt;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
