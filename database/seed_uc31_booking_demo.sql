-- MySQL local. Chạy sau V15 và seed_uc30_family_draft_review.sql.
-- Có nháp cho luồng đầy đủ và các booking mẫu để kiểm thử từng bước.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
USE elder_care_db;

SET @uc31_now = UTC_TIMESTAMP() + INTERVAL 7 HOUR;
SET @uc31_start = TIMESTAMP(DATE(@uc31_now + INTERVAL 1 DAY), '09:00:00');

START TRANSACTION;

UPDATE elders e
JOIN managers m ON m.id = 'c0000000-0000-0000-0000-000000000001'
SET e.managed_by_manager_id = m.id
WHERE e.id = '30000000-0000-0000-0000-000000000002'
  AND e.family_member_id = '30000000-0000-0000-0000-000000000001'
  AND e.managed_by_manager_id IS NULL;

INSERT INTO service_requests
    (id, elder_id, family_member_id, catalog_service_id, service_name,
     requested_time, service_address, status, draft_version, family_decided_at)
SELECT demo.id, e.id, f.id, c.id, demo.service_name,
    @uc31_start + INTERVAL demo.offset_hours HOUR, e.home_address,
    'FAMILY_APPROVED', 1, @uc31_now
FROM family_members f
JOIN elders e ON e.family_member_id = f.id
LEFT JOIN service_catalog c ON c.code = 'HOUSE_CLEANING' AND c.active = TRUE
CROSS JOIN (
    SELECT '31000000-0000-0000-0000-000000000001' AS id,
        'UC31 - Thất bại rồi thanh toán lại' AS service_name, 0 AS offset_hours
    UNION ALL
    SELECT '31000000-0000-0000-0000-000000000002',
        'UC31 - Kiểm tra hết hạn', 3
) demo
WHERE f.id = '30000000-0000-0000-0000-000000000001'
  AND f.phone = '0900000030'
  AND e.id = '30000000-0000-0000-0000-000000000002'
ON DUPLICATE KEY UPDATE service_requests.id = service_requests.id;

INSERT INTO service_requests
    (id, elder_id, family_member_id, catalog_service_id, service_name,
     requested_time, scheduled_end, service_address, booked_price_vnd,
     status, draft_version, family_decided_at)
SELECT '31000000-0000-0000-0000-000000000003', s.elder_id, s.family_member_id,
    c.id, 'UC31 - Thanh toán QR demo', @uc31_start + INTERVAL 5 HOUR,
    DATE_ADD(@uc31_start + INTERVAL 5 HOUR, INTERVAL c.duration_minutes MINUTE),
    s.service_address, c.price_vnd, 'FAMILY_APPROVED', 1, @uc31_now
FROM service_requests s
JOIN service_catalog c ON c.id = s.catalog_service_id
WHERE s.id = '31000000-0000-0000-0000-000000000001'
  AND c.active = TRUE AND c.price_vnd > 0
ON DUPLICATE KEY UPDATE service_requests.id = service_requests.id;

INSERT INTO booking_payment_attempts
    (id, request_id, amount_vnd, status, created_at, expires_at)
SELECT '31000000-0000-0000-0000-000000000004', s.id, s.booked_price_vnd,
    'PENDING', @uc31_now, @uc31_now + INTERVAL 15 MINUTE
FROM service_requests s
WHERE s.id = '31000000-0000-0000-0000-000000000003'
  AND s.paid_at IS NULL
ON DUPLICATE KEY UPDATE booking_payment_attempts.id = booking_payment_attempts.id;

INSERT INTO service_requests
    (id, elder_id, family_member_id, catalog_service_id, service_name,
     requested_time, service_address, status)
SELECT demo.id, s.elder_id, s.family_member_id, s.catalog_service_id, demo.service_name,
    @uc31_start + INTERVAL demo.offset_hours HOUR, s.service_address, 'DRAFT_WAITING_FAMILY'
FROM service_requests s
CROSS JOIN (
    SELECT '31000000-0000-0000-0000-000000000005' AS id,
        'UC31 - Duyệt nháp rồi thanh toán' AS service_name, 7 AS offset_hours
    UNION ALL
    SELECT '31000000-0000-0000-0000-000000000006',
        'UC31 - Dọn dẹp chờ gia đình xác nhận', 8
) demo
WHERE s.id = '31000000-0000-0000-0000-000000000001'
ON DUPLICATE KEY UPDATE service_requests.id = service_requests.id;

COMMIT;

SELECT s.id, s.service_name, s.status, s.requested_time,
    c.name AS catalog_service, c.price_vnd AS catalog_price_vnd, s.paid_at
FROM service_requests s
LEFT JOIN service_catalog c ON c.id = s.catalog_service_id
WHERE s.id IN ('31000000-0000-0000-0000-000000000001',
               '31000000-0000-0000-0000-000000000002',
               '31000000-0000-0000-0000-000000000003',
               '31000000-0000-0000-0000-000000000005',
               '31000000-0000-0000-0000-000000000006')
ORDER BY s.requested_time;
