-- =============================================================================
-- MIGRATION CHO DATABASE ĐANG CHẠY (elder_care_db)
-- Mục đích:
-- 1. Loại bỏ hoàn toàn cột username khỏi bảng admins (chỉ dùng Gmail/Email hoặc SĐT)
-- 2. Chuẩn hóa cột phone (bắt đầu bằng số 0, tối đa 10 chữ số) và ràng buộc UNIQUE
-- =============================================================================
USE elder_care_db;

ALTER TABLE admins DROP INDEX uk_admins_username;
ALTER TABLE admins DROP COLUMN username;
ALTER TABLE admins MODIFY COLUMN phone VARCHAR(10) NULL;
ALTER TABLE admins ADD UNIQUE KEY uk_admins_phone (phone);

ALTER TABLE staffs MODIFY COLUMN phone VARCHAR(10) NOT NULL;
ALTER TABLE staffs ADD UNIQUE KEY uk_staffs_phone (phone);

ALTER TABLE managers MODIFY COLUMN phone VARCHAR(10) NOT NULL;
ALTER TABLE managers ADD UNIQUE KEY uk_managers_phone (phone);

ALTER TABLE family_members MODIFY COLUMN phone VARCHAR(10) NOT NULL;
ALTER TABLE caregivers MODIFY COLUMN phone VARCHAR(10) NOT NULL;
