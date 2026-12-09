-- Local UC06 test account (Phone-Only). Password: CareNestUC06@123
-- Run after initializing the local CareNest schema.
USE elder_care_db;

INSERT INTO caregivers (
    phone, password_hash, full_name, recruitment_status, account_status
)
VALUES (
    '0900000606',
    '$2a$10$IMrFqdvirZdqruSiPq7vZugd8wWA/Yf.EDXTUzNNBSjpJ5ZXj19PS',
    'Caregiver UC06',
    'PENDING',
    'ACTIVE'
)
ON DUPLICATE KEY UPDATE id = caregivers.id;

SELECT id, phone, recruitment_status, account_status, submitted_at
FROM caregivers
WHERE phone = '0900000606';
