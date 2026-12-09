-- Local UC06 mobile test accounts. Password: Test1234
-- Run after initializing the CareNest schema and applying UC06/UC07 migrations.
USE elder_care_db;
SET NAMES utf8mb4;

-- A rejected profile opens in edit mode from the regular caregiver login.
INSERT INTO caregivers (
    phone, email, password_hash, full_name, experience_years, skills,
    desired_jobs, recruitment_status, account_status, submitted_at,
    reviewed_at, rejection_reason
)
VALUES (
    '0900000609',
    'caregiver.uc06.mobile@example.test',
    '$2a$10$J6NMY4otU8srQuP93Zr5A.mlSq7aGLQ.o8Igxf1VVLFxhmt.uMd9S',
    'Hộ lý kiểm thử UC06',
    5,
    JSON_ARRAY('Chăm sóc người cao tuổi', 'Hỗ trợ sinh hoạt'),
    JSON_ARRAY('BATHING', 'HOUSE_CLEANING'),
    'REJECTED',
    'ACTIVE',
    CURRENT_TIMESTAMP(6) - INTERVAL 1 DAY,
    CURRENT_TIMESTAMP(6),
    'Bổ sung giấy tờ xác minh để nộp lại hồ sơ.'
),
(
    '0900000610', 'caregiver.uc06.mobile.2@example.test',
    '$2a$10$J6NMY4otU8srQuP93Zr5A.mlSq7aGLQ.o8Igxf1VVLFxhmt.uMd9S',
    'Hộ lý kiểm thử UC06 02', 2, JSON_ARRAY('Hỗ trợ bữa ăn'),
    JSON_ARRAY('MEAL_ASSISTANCE'), 'REJECTED', 'ACTIVE',
    CURRENT_TIMESTAMP(6) - INTERVAL 1 DAY, CURRENT_TIMESTAMP(6),
    'Bổ sung giấy tờ xác minh để nộp lại hồ sơ.'
),
(
    '0900000611', 'caregiver.uc06.mobile.3@example.test',
    '$2a$10$J6NMY4otU8srQuP93Zr5A.mlSq7aGLQ.o8Igxf1VVLFxhmt.uMd9S',
    'Hộ lý kiểm thử UC06 03', 3, JSON_ARRAY('Hỗ trợ đi lại'),
    JSON_ARRAY('MEDICAL_ESCORT'), 'REJECTED', 'ACTIVE',
    CURRENT_TIMESTAMP(6) - INTERVAL 1 DAY, CURRENT_TIMESTAMP(6),
    'Bổ sung giấy tờ xác minh để nộp lại hồ sơ.'
),
(
    '0900000612', 'caregiver.uc06.mobile.4@example.test',
    '$2a$10$J6NMY4otU8srQuP93Zr5A.mlSq7aGLQ.o8Igxf1VVLFxhmt.uMd9S',
    'Hộ lý kiểm thử UC06 04', 1, JSON_ARRAY('Hỗ trợ sinh hoạt'),
    JSON_ARRAY(), 'REJECTED', 'ACTIVE',
    CURRENT_TIMESTAMP(6) - INTERVAL 1 DAY, CURRENT_TIMESTAMP(6),
    'Bổ sung giấy tờ xác minh để nộp lại hồ sơ.'
)
ON DUPLICATE KEY UPDATE id = caregivers.id;

SELECT id, phone, email, recruitment_status, account_status, desired_jobs
FROM caregivers
WHERE (phone, email) IN (
    ('0900000609', 'caregiver.uc06.mobile@example.test'),
    ('0900000610', 'caregiver.uc06.mobile.2@example.test'),
    ('0900000611', 'caregiver.uc06.mobile.3@example.test'),
    ('0900000612', 'caregiver.uc06.mobile.4@example.test')
)
ORDER BY phone;
