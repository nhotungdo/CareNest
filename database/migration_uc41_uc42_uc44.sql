USE elder_care_db;

ALTER TABLE feedbacks
    ADD COLUMN IF NOT EXISTS resolution_note TEXT NULL AFTER status,
    ADD COLUMN IF NOT EXISTS resolved_at DATETIME NULL AFTER resolution_note;

CREATE TABLE IF NOT EXISTS website_settings (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    site_name VARCHAR(160) NOT NULL DEFAULT 'CareNest — Cổng Quản trị & Trực Camera',
    language_tz VARCHAR(60) NOT NULL DEFAULT 'Tiếng Việt (UTC+07:00)',
    maintenance_mode BOOLEAN NOT NULL DEFAULT FALSE,
    auto_refresh BOOLEAN NOT NULL DEFAULT TRUE,
    fall_alert_push BOOLEAN NOT NULL DEFAULT TRUE,
    family_parallel_alert BOOLEAN NOT NULL DEFAULT TRUE,
    auto_dispatch_caregiver BOOLEAN NOT NULL DEFAULT TRUE,
    ai_confidence_threshold VARCHAR(40) NOT NULL DEFAULT '88% (Khuyên dùng)',
    two_factor_required BOOLEAN NOT NULL DEFAULT TRUE,
    camera_access_audit BOOLEAN NOT NULL DEFAULT TRUE,
    announcement_banner TEXT NULL,
    updated_by_admin_id CHAR(36) NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_website_settings_admin
        FOREIGN KEY (updated_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS system_updates (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    version_tag VARCHAR(40) NOT NULL,
    title VARCHAR(160) NOT NULL,
    environment VARCHAR(30) NOT NULL DEFAULT 'PRODUCTION',
    changelog TEXT NOT NULL,
    deployment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    deployed_by_admin_id CHAR(36) NULL,
    deployed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_system_updates_created (created_at DESC),
    CONSTRAINT fk_system_updates_admin
        FOREIGN KEY (deployed_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_system_updates_env CHECK (environment IN ('PRODUCTION', 'STAGING', 'MOBILE', 'WATCH')),
    CONSTRAINT chk_system_updates_status CHECK (deployment_status IN ('PENDING', 'DEPLOYING', 'DEPLOYED', 'ROLLED_BACK'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS database_backups (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    backup_name VARCHAR(160) NOT NULL,
    backup_type VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    file_size_bytes BIGINT NOT NULL DEFAULT 0,
    table_count INT NOT NULL DEFAULT 0,
    total_rows BIGINT NOT NULL DEFAULT 0,
    checksum VARCHAR(64) NOT NULL,
    snapshot_json LONGTEXT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    created_by_admin_id CHAR(36) NULL,
    restored_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_database_backups_created (created_at DESC),
    CONSTRAINT fk_database_backups_admin
        FOREIGN KEY (created_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_database_backups_type CHECK (backup_type IN ('MANUAL', 'SCHEDULED', 'PRE_UPDATE')),
    CONSTRAINT chk_database_backups_status CHECK (status IN ('COMPLETED', 'RESTORED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO website_settings (id, site_name, updated_by_admin_id)
VALUES
    ('70000000-0000-0000-0000-000000000001', 'CareNest — Cổng Quản trị & Trực Camera', 'a0000000-0000-0000-0000-000000000001');

INSERT IGNORE INTO system_updates (id, version_tag, title, environment, changelog, deployment_status, deployed_by_admin_id, deployed_at)
VALUES
    ('80000000-0000-0000-0000-000000000001', 'v2.4.0', 'Bản phát hành ổn định CareNest Platform', 'PRODUCTION',
     'Đồng bộ giám sát Camera AI, Smartwatch SOS và quản lý hồ sơ bệnh án.', 'DEPLOYED',
     'a0000000-0000-0000-0000-000000000001', CURRENT_TIMESTAMP);
