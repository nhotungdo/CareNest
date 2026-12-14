-- Migration: Chuyển quan hệ giữa elders và family_members (Người giám hộ) thành Nhiều-Nhiều qua bảng elder_guardians
CREATE TABLE IF NOT EXISTS elder_guardians (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    family_member_id CHAR(36) NOT NULL,
    relationship_with_elder VARCHAR(50) NOT NULL DEFAULT 'Người giám hộ',
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_elder_guardians_pair (elder_id, family_member_id),
    KEY idx_elder_guardians_elder (elder_id),
    KEY idx_elder_guardians_family (family_member_id),
    CONSTRAINT fk_elder_guardians_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_elder_guardians_family
        FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO elder_guardians (id, elder_id, family_member_id, relationship_with_elder, is_primary)
SELECT UUID(), id, family_member_id, COALESCE(NULLIF(TRIM(relationship_with_family), ''), 'Người giám hộ'), TRUE
FROM elders
WHERE family_member_id IS NOT NULL;

ALTER TABLE elders
    DROP FOREIGN KEY fk_elders_family,
    DROP INDEX idx_elders_family,
    DROP COLUMN family_member_id;

UPDATE role_permissions
SET display_name = 'Family Member · Người giám hộ',
    summary = 'Tài khoản Người giám hộ sử dụng Mobile App để theo dõi sức khỏe, Camera AI, Đồng hồ AI và nộp hồ sơ bệnh án cho Người cao tuổi.'
WHERE role_code = 'FAMILY_MEMBER';
