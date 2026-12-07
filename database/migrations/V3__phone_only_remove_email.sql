-- =============================================================================
-- Migration V3: Chuyển toàn bộ hệ thống sang chỉ dùng SĐT (bỏ cột email)
-- Target database: elder_care_db (MySQL 8.0+)
-- =============================================================================

USE elder_care_db;

-- Đảm bảo mọi admin hiện có đều có số điện thoại trước khi đặt NOT NULL + UNIQUE
UPDATE admins SET phone = '0901000111' WHERE phone IS NULL OR TRIM(phone) = '';

ALTER TABLE admins
    DROP INDEX uk_admins_email,
    DROP COLUMN email,
    MODIFY COLUMN phone VARCHAR(20) NOT NULL,
    ADD UNIQUE KEY uk_admins_phone (phone);

ALTER TABLE staffs
    DROP INDEX uk_staffs_email,
    DROP COLUMN email,
    ADD UNIQUE KEY uk_staffs_phone (phone);

ALTER TABLE managers
    DROP INDEX uk_managers_email,
    DROP COLUMN email,
    ADD UNIQUE KEY uk_managers_phone (phone);

ALTER TABLE family_members
    DROP INDEX uk_family_members_email,
    DROP COLUMN email;

ALTER TABLE caregivers
    DROP INDEX uk_caregivers_email,
    DROP COLUMN email;
