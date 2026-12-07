package com.carenest.backend.entity;

import java.time.LocalDateTime;
import java.time.LocalTime;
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
@Table(name = "medication_schedules", indexes = {
        @Index(name = "idx_medication_schedules_user_time", columnList = "user_id, schedule_time")
})
public class MedicationSchedule {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, columnDefinition = "BIGINT UNSIGNED")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_medication_schedules_user"))
    private User user;

    @Column(name = "medication_name", nullable = false, length = 120)
    private String medicationName;

    @Column(name = "dosage", nullable = false, length = 80)
    private String dosage;

    @Column(name = "schedule_time", nullable = false)
    private LocalTime scheduleTime;

    @Column(name = "frequency", nullable = false, length = 80)
    private String frequency = "Hàng ngày";

    @Column(name = "instructions", length = 255)
    private String instructions;

    @Column(name = "is_taken_today", nullable = false, columnDefinition = "TINYINT(1)")
    private Boolean isTakenToday = false;

    @Column(name = "is_active", nullable = false, columnDefinition = "TINYINT(1)")
    private Boolean isActive = true;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Generated(event = {EventType.INSERT, EventType.UPDATE})
    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime updatedAt;
}
