package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "website_settings")
@Getter
@Setter
public class WebsiteSetting {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "site_name", nullable = false, length = 160)
    private String siteName = "CareNest — Cổng Quản trị & Trực Camera";

    @Column(name = "language_tz", nullable = false, length = 60)
    private String languageTz = "Tiếng Việt (UTC+07:00)";

    @Column(name = "maintenance_mode", nullable = false)
    private boolean maintenanceMode = false;

    @Column(name = "auto_refresh", nullable = false)
    private boolean autoRefresh = true;

    @Column(name = "fall_alert_push", nullable = false)
    private boolean fallAlertPush = true;

    @Column(name = "family_parallel_alert", nullable = false)
    private boolean familyParallelAlert = true;

    @Column(name = "auto_dispatch_caregiver", nullable = false)
    private boolean autoDispatchCaregiver = true;

    @Column(name = "ai_confidence_threshold", nullable = false, length = 40)
    private String aiConfidenceThreshold = "88% (Khuyên dùng)";

    @Column(name = "two_factor_required", nullable = false)
    private boolean twoFactorRequired = true;

    @Column(name = "camera_access_audit", nullable = false)
    private boolean cameraAccessAudit = true;

    @Column(name = "announcement_banner", columnDefinition = "TEXT")
    private String announcementBanner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_admin_id", columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_website_settings_admin"))
    private Admin updatedByAdmin;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
}
