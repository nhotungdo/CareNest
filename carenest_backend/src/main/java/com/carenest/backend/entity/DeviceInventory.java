package com.carenest.backend.entity;

import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "device_inventory", uniqueConstraints = {
        @UniqueConstraint(name = "uk_device_inventory_serial", columnNames = {"serial_number"})
}, indexes = {
        @Index(name = "idx_device_inventory_type_status", columnList = "device_type, inventory_status")
})
@Getter
@Setter
public class DeviceInventory {
    @Id
    @GeneratedValue
    @UuidGenerator(algorithm = SequentialDeviceUuidGenerator.class)
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "device_type", nullable = false, length = 20)
    private DeviceInventoryType deviceType;

    @Column(name = "serial_number", nullable = false, length = 80)
    private String serialNumber;

    @Column(name = "model_name", nullable = false, length = 80)
    private String modelName = "CareNest Standard";

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "inventory_status", nullable = false, length = 20)
    private DeviceInventoryStatus inventoryStatus = DeviceInventoryStatus.IN_STOCK;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_elder_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_device_inventory_elder"))
    private Elder assignedElder;

    @Column(name = "assigned_at")
    private LocalDateTime assignedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void ensureCreatedAt() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
