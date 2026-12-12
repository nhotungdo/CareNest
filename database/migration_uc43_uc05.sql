-- =============================================================================
-- MIGRATION UC-43 & UC-05:
-- 1. UC-43: Thêm cột permissions (JSON) cho staffs & managers và bảng role_permissions
-- 2. UC-05: Thêm cột emergency_contacts (JSON) cho elders để lưu danh bạ liên hệ khẩn cấp
-- =============================================================================
USE elder_care_db;

ALTER TABLE staffs
    ADD COLUMN IF NOT EXISTS permissions JSON NULL AFTER dispatch_notes;

ALTER TABLE managers
    ADD COLUMN IF NOT EXISTS permissions JSON NULL AFTER phone;

ALTER TABLE elders
    ADD COLUMN IF NOT EXISTS emergency_contacts JSON NULL AFTER local_emergency_phone;

CREATE TABLE IF NOT EXISTS role_permissions (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    role_code VARCHAR(30) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    portal VARCHAR(40) NOT NULL,
    summary TEXT NOT NULL,
    allowed_permissions JSON NOT NULL,
    restricted_permissions JSON NOT NULL,
    updated_by_admin_id CHAR(36) NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permissions_code (role_code),
    CONSTRAINT fk_role_permissions_admin
        FOREIGN KEY (updated_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_role_permissions_code CHECK (role_code IN ('ADMIN', 'MANAGER', 'STAFF', 'FAMILY_MEMBER', 'ELDER', 'CAREGIVER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
