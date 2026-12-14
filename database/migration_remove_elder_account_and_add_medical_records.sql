-- =============================================================================
-- MIGRATION:
-- 1. Bỏ tài khoản đăng nhập của Người cao tuổi (Người cao tuổi chỉ dùng Smartwatch, quyền thuộc FAMILY_MEMBER)
-- 2. Thêm bảng elder_medical_records cho chức năng Nộp hồ sơ bệnh án trong mục Hồ sơ
-- =============================================================================
USE elder_care_db;

DELETE FROM elders WHERE id = 'e0000000-0000-0000-0000-000000000002' AND family_member_id IS NULL;

UPDATE elders
SET family_member_id = COALESCE(family_member_id, (SELECT id FROM family_members LIMIT 1)),
    relationship_with_family = COALESCE(NULLIF(TRIM(relationship_with_family), ''), 'Người thân')
WHERE family_member_id IS NULL OR relationship_with_family IS NULL OR TRIM(relationship_with_family) = '';

CREATE TABLE IF NOT EXISTS elder_medical_records (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    uploaded_by_family_id CHAR(36) NULL,
    title VARCHAR(160) NOT NULL,
    record_type VARCHAR(40) NOT NULL DEFAULT 'GENERAL',
    hospital_name VARCHAR(160) NULL,
    record_date DATE NULL,
    notes TEXT NULL,
    file_name VARCHAR(255) NULL,
    content_type VARCHAR(120) NULL,
    file_data LONGBLOB NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_medical_records_elder (elder_id, created_at DESC),
    CONSTRAINT fk_medical_records_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_medical_records_family
        FOREIGN KEY (uploaded_by_family_id) REFERENCES family_members(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
