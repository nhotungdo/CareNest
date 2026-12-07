package com.carenest.backend.entity;

import com.carenest.backend.enums.DeviceStatus;
import com.carenest.backend.enums.DeviceType;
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
@Table(name = "devices", uniqueConstraints = {
        @UniqueConstraint(name = "uq_devices_serial_number", columnNames = {"serial_number"})
}, indexes = {
        @Index(name = "idx_devices_user_type", columnList = "user_id, device_type")
})
public class Device {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, columnDefinition = "BIGINT UNSIGNED")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, foreignKey = @ForeignKey(name = "fk_devices_user"))
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "device_type", nullable = false, columnDefinition = "ENUM('smartwatch', 'camera')")
    private DeviceType deviceType;

    @Column(name = "device_name", nullable = false, length = 120)
    private String deviceName;

    @Column(name = "serial_number", nullable = false, length = 100)
    private String serialNumber;

    @Column(name = "stream_url", length = 255)
    private String streamUrl;

    @Column(name = "battery_level", columnDefinition = "TINYINT UNSIGNED")
    private Short batteryLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, columnDefinition = "ENUM('online', 'offline', 'maintenance')")
    private DeviceStatus status = DeviceStatus.online;

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
