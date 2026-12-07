package com.carenest.backend.entity;

import com.carenest.backend.enums.MaintenanceStatus;
import com.carenest.backend.enums.ServerModule;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "server_maintenances")
@Getter
@Setter
public class ServerMaintenance {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "admin_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_maintenances_admin"))
    private Admin admin;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "server_module", nullable = false, length = 40)
    private ServerModule serverModule;

    @Column(name = "action_title", nullable = false, length = 200)
    private String actionTitle;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private MaintenanceStatus status = MaintenanceStatus.COMPLETED;

    @Column(name = "technical_log", columnDefinition = "TEXT")
    private String technicalLog;

    @Generated
    @Column(name = "performed_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime performedAt;
}
