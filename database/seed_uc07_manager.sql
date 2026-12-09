-- Local UC07 test account. Password: CareNestUC07@123
USE elder_care_db;

INSERT INTO managers (email, password_hash, full_name, phone, account_status)
VALUES (
    'manager.uc07@example.test',
    '$2a$10$RVPN568ji/0hRG2I/cFMOuvddwAq1PKmiHBJYImF6u9f0EEv4FO6W',
    'Manager UC07',
    '0900000707',
    'ACTIVE'
)
ON DUPLICATE KEY UPDATE id = managers.id;
