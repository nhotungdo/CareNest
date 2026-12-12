-- Local demo DB only. Requires V8/V9.
-- Optional: SET @uc32_manager_phone = '0900000707'; before running this file
-- to create a dedicated demo elder and requests for that existing Manager.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
SET @uc32_manager_phone = CONVERT(@uc32_manager_phone USING utf8mb4) COLLATE utf8mb4_unicode_ci;
START TRANSACTION;
SET @uc32_demo_elder = IF(@uc32_manager_phone IS NULL,
    'e0000000-0000-0000-0000-000000000001',
    CONCAT('32000000-0000-0000-0001-', @uc32_manager_phone, '01'));
SET @uc32_paid_job = IF(@uc32_manager_phone IS NULL,
    '32000000-0000-0000-0000-000000000005',
    CONCAT('32000000-0000-0000-0001-', @uc32_manager_phone, '02'));
SET @uc32_unpaid_job = IF(@uc32_manager_phone IS NULL,
    '32000000-0000-0000-0000-000000000006',
    CONCAT('32000000-0000-0000-0001-', @uc32_manager_phone, '03'));
SET @uc32_demo_family = CONCAT('32000000-0000-0000-0001-', @uc32_manager_phone, '04');
SET @demo_start = TIMESTAMP(DATE(DATE_ADD(UTC_TIMESTAMP(), INTERVAL 31 HOUR)), '09:00:00');
SET @demo_end = DATE_ADD(@demo_start, INTERVAL 2 HOUR);

INSERT INTO family_members (id, phone, password_hash, full_name)
SELECT @uc32_demo_family, CONCAT('08', RIGHT(m.phone, 8)), 'FIXTURE_NO_LOGIN', 'Gia đình mẫu UC-32'
FROM managers m WHERE m.phone = @uc32_manager_phone AND m.account_status = 'ACTIVE'
ON DUPLICATE KEY UPDATE family_members.id = family_members.id;

INSERT INTO elders (id, family_member_id, managed_by_manager_id, full_name,
    date_of_birth, gender, relationship_with_family, home_address)
SELECT @uc32_demo_elder, f.id, m.id, 'Người cao tuổi mẫu UC-32',
    '1950-01-01', 'OTHER', 'Người thân', 'Địa chỉ kiểm thử'
FROM managers m JOIN family_members f ON f.id = @uc32_demo_family
WHERE m.phone = @uc32_manager_phone AND m.account_status = 'ACTIVE'
ON DUPLICATE KEY UPDATE elders.id = elders.id;

SET @meal_catalog_id = (
    SELECT id FROM service_catalog
    WHERE code IN ('MEAL_ASSISTANCE', 'DEMO_MEAL') OR preferred_job = 'MEAL_ASSISTANCE'
    ORDER BY (code = 'MEAL_ASSISTANCE') DESC, (code = 'DEMO_MEAL') DESC, code
    LIMIT 1
);

INSERT INTO caregivers
    (id, phone, password_hash, full_name, skills, desired_jobs, recruitment_status, account_status)
VALUES
    ('32000000-0000-0000-0000-000000000002', '0900000032', 'FIXTURE_NO_LOGIN',
     'Caregiver mẫu UC-32', JSON_ARRAY('Hỗ trợ ăn uống'), JSON_ARRAY('MEAL_ASSISTANCE'), 'APPROVED', 'ACTIVE')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO caregiver_availability (id, caregiver_id, starts_at, ends_at)
VALUES
    ('32000000-0000-0000-0000-000000000003', '32000000-0000-0000-0000-000000000002',
     @demo_start, DATE_ADD(@demo_start, INTERVAL 1 HOUR)),
    ('32000000-0000-0000-0000-000000000004', '32000000-0000-0000-0000-000000000002',
     DATE_ADD(@demo_start, INTERVAL 1 HOUR), @demo_end)
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO service_requests
    (id, elder_id, family_member_id, manager_id, service_name, requested_time, catalog_service_id,
     scheduled_end, booked_price_vnd, paid_at, status)
SELECT demo.id, e.id, e.family_member_id, e.managed_by_manager_id, demo.service_name, @demo_start,
    @meal_catalog_id, @demo_end, 180000,
    IF(demo.paid, DATE_ADD(UTC_TIMESTAMP(), INTERVAL 7 HOUR), NULL), 'FAMILY_APPROVED'
FROM elders e
CROSS JOIN (
    SELECT @uc32_paid_job AS id, 'Demo UC-32 đã thanh toán' AS service_name, TRUE AS paid
    UNION ALL
    SELECT @uc32_unpaid_job, 'Demo UC-32 chờ thanh toán', FALSE
) demo
WHERE e.id = @uc32_demo_elder AND e.managed_by_manager_id IS NOT NULL
ON DUPLICATE KEY UPDATE service_requests.id = service_requests.id;

COMMIT;
