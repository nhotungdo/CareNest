package com.carenest.backend.entity;

import com.carenest.backend.enums.CameraStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "cameras", uniqueConstraints = {
        @UniqueConstraint(name = "uk_cameras_serial", columnNames = {"serial_number"})
}, indexes = {
        @Index(name = "idx_cameras_elder", columnList = "elder_id")
})
@Getter
@Setter
public class Camera {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_cameras_elder"))
    private Elder elder;

    @Column(name = "serial_number", nullable = false, length = 80)
    private String serialNumber;

    @Column(name = "room_name", nullable = false, length = 80)
    private String roomName;

    @Column(name = "stream_rtsp_or_webrtc_url", nullable = false, columnDefinition = "TEXT")
    private String streamRtspOrWebrtcUrl;

    @Column(name = "send_to_mobile_enabled", nullable = false)
    private Boolean sendToMobileEnabled = true;

    @Column(name = "send_to_web_enabled", nullable = false)
    private Boolean sendToWebEnabled = true;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private CameraStatus status = CameraStatus.ONLINE;

    @Generated
    @Column(name = "installed_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime installedAt;
}
