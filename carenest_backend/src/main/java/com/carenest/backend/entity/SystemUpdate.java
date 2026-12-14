package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "system_updates", indexes = {
        @Index(name = "idx_system_updates_created", columnList = "created_at DESC")
})
@Getter
@Setter
public class SystemUpdate {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "version_tag", nullable = false, length = 40)
    private String versionTag;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "environment", nullable = false, length = 30)
    private String environment = "PRODUCTION";

    @Column(name = "changelog", nullable = false, columnDefinition = "TEXT")
    private String changelog;

    @Column(name = "deployment_status", nullable = false, length = 20)
    private String deploymentStatus = "PENDING";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deployed_by_admin_id", columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_system_updates_admin"))
    private Admin deployedByAdmin;

    @Column(name = "deployed_at")
    private LocalDateTime deployedAt;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
