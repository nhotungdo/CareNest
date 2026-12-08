-- V4: Bổ sung các trường thông tin nghiệp vụ giám sát & ứng biến xử lý tình huống cho bảng staffs
-- Lưu trực tiếp trên MySQL elder_care_db (không dùng localStorage)

USE elder_care_db;

ALTER TABLE staffs
    ADD COLUMN staff_code VARCHAR(30) NULL AFTER id,
    ADD COLUMN monitoring_zone VARCHAR(120) NULL AFTER work_shift,
    ADD COLUMN emergency_skills VARCHAR(255) NULL AFTER monitoring_zone,
    ADD COLUMN backup_phone VARCHAR(20) NULL AFTER phone,
    ADD COLUMN max_concurrent_elders INT NOT NULL DEFAULT 10 AFTER emergency_skills,
    ADD COLUMN dispatch_notes TEXT NULL AFTER max_concurrent_elders,
    ADD CONSTRAINT uk_staffs_code UNIQUE (staff_code);

-- Gán giá trị mặc định hợp lệ cho các nhân viên hiện có trong cơ sở dữ liệu
UPDATE staffs
SET staff_code = CONCAT('STF-', UPPER(LEFT(REPLACE(id, '-', ''), 4)))
WHERE staff_code IS NULL;

UPDATE staffs
SET monitoring_zone = 'Cụm Camera AI Trung tâm'
WHERE monitoring_zone IS NULL;

UPDATE staffs
SET emergency_skills = 'Giám sát Camera AI, Xử lý SOS, Điều phối 115'
WHERE emergency_skills IS NULL;
