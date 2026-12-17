-- MySQL CLI, chạy từ thư mục gốc repo và chọn database local trước khi nạp.
-- Yêu cầu schema đến V18. Script chỉ nạp dữ liệu mẫu.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;

-- Manager UC07: 0900000707 / CareNestUC07@123.
INSERT INTO managers (password_hash, full_name, phone, account_status)
SELECT '$2a$10$RVPN568ji/0hRG2I/cFMOuvddwAq1PKmiHBJYImF6u9f0EEv4FO6W',
    'Manager UC07', '0900000707', 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM managers WHERE phone = '0900000707')
ON DUPLICATE KEY UPDATE id = managers.id;

SOURCE database/seed_iter2_chung.sql
SOURCE database/seed_uc36_job_history_reviews.sql
