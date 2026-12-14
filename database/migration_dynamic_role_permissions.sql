-- =============================================================================
-- MIGRATION DYNAMIC ROLE PERMISSIONS (UC-43):
-- 1. Xóa cột permissions khỏi staffs & managers (quản lý quyền động theo vai trò)
-- 2. Tạo bảng permissions (danh mục quyền cố định gắn với từng trang của Staff & Manager)
-- 3. Cập nhật role_permissions.allowed_permissions cho MANAGER & STAFF về đầy đủ mã quyền gốc
-- =============================================================================
USE elder_care_db;

ALTER TABLE staffs DROP COLUMN IF EXISTS permissions;
ALTER TABLE managers DROP COLUMN IF EXISTS permissions;

CREATE TABLE IF NOT EXISTS permissions (
    code VARCHAR(60) NOT NULL,
    role_code VARCHAR(30) NOT NULL,
    page_path VARCHAR(120) NOT NULL,
    page_title VARCHAR(120) NOT NULL,
    description VARCHAR(255) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY (code),
    UNIQUE KEY uk_permissions_role_path (role_code, page_path),
    CONSTRAINT chk_permissions_role CHECK (role_code IN ('MANAGER', 'STAFF'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
