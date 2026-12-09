-- =============================================================================
-- MIGRATION CHO DATABASE ĐANG CHẠY (elder_care_db)
-- Mục đích:
-- 1. Xóa trường email khỏi bảng family_members
-- 2. Thêm trường phone, password_hash, account_status vào bảng elders (hỗ trợ Người già cô đơn tự đăng ký)
-- 3. Cho phép family_member_id và relationship_with_family trong elders nhận NULL
-- 4. Cho phép family_member_id trong reminders & service_requests nhận NULL
-- =============================================================================
USE elder_care_db;

-- 1. Xóa email khỏi family_members
ALTER TABLE family_members DROP INDEX uk_family_members_email;
ALTER TABLE family_members DROP COLUMN email;

-- 2. Cập nhật bảng elders hỗ trợ tài khoản Người già cô đơn (không có family_member)
ALTER TABLE elders MODIFY COLUMN family_member_id CHAR(36) NULL;
ALTER TABLE elders MODIFY COLUMN relationship_with_family VARCHAR(50) NULL;
ALTER TABLE elders ADD COLUMN phone VARCHAR(10) NULL AFTER assigned_staff_id;
ALTER TABLE elders ADD COLUMN password_hash TEXT NULL AFTER phone;
ALTER TABLE elders ADD COLUMN account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' AFTER password_hash;
ALTER TABLE elders ADD UNIQUE KEY uk_elders_phone (phone);

-- 3. Cho phép reminders và service_requests hoạt động trực tiếp với Elder cô đơn
ALTER TABLE reminders DROP FOREIGN KEY fk_reminders_family;
ALTER TABLE reminders MODIFY COLUMN family_member_id CHAR(36) NULL;
ALTER TABLE reminders ADD CONSTRAINT fk_reminders_family
    FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE SET NULL;

ALTER TABLE service_requests DROP FOREIGN KEY fk_service_requests_family;
ALTER TABLE service_requests MODIFY COLUMN family_member_id CHAR(36) NULL;
ALTER TABLE service_requests ADD CONSTRAINT fk_service_requests_family
    FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE SET NULL;
