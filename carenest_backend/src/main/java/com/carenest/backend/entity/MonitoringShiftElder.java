package com.carenest.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "monitoring_shift_elders", uniqueConstraints = {
        @UniqueConstraint(name = "uk_shift_elder", columnNames = {"shift_id", "elder_id"})
}, indexes = {
        @Index(name = "idx_shift_elders_elder", columnList = "elder_id")
})
@Getter
@Setter
public class MonitoringShiftElder {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shift_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_shift_elders_shift"))
    private MonitoringShift shift;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_shift_elders_elder"))
    private Elder elder;
}
