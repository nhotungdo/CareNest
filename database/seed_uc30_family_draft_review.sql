-- Dữ liệu kiểm thử UC30 cho MySQL local. Chạy sau khi cập nhật schema đến V16.
-- Mobile: vai trò Người thân, SĐT 0900000030, mật khẩu 12345678.
-- Mỗi lần chạy tạo hai nháp mới và giữ nguyên các quyết định đã lưu.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
USE elder_care_db;

SET @uc30_family_id = '30000000-0000-0000-0000-000000000001';
SET @uc30_elder_id = '30000000-0000-0000-0000-000000000002';
SET @uc30_watch_serial = 'WATCH-LOCAL-UC30';
SET @uc30_family_phone = '0900000030';
SET @uc30_approve_request_id = UUID();
SET @uc30_reject_request_id = UUID();
SET @uc30_requested_time = TIMESTAMP(DATE(UTC_TIMESTAMP() + INTERVAL 7 HOUR) + INTERVAL 1 DAY, '09:00:00');

START TRANSACTION;

INSERT INTO guardian (id, phone, password_hash, full_name)
VALUES (@uc30_family_id, @uc30_family_phone,
    '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke',
    'Nguyễn Minh An (UC30)')
ON DUPLICATE KEY UPDATE id = guardian.id;

INSERT INTO elders (id, full_name, date_of_birth, gender,
    relationship_with_family, home_address)
SELECT @uc30_elder_id, 'Ông Nguyễn Văn Bình (UC30)', '1950-01-01',
    'MALE', 'Bố ruột', 'Địa chỉ kiểm thử UC30'
FROM guardian f
WHERE f.id = @uc30_family_id AND f.phone = @uc30_family_phone
ON DUPLICATE KEY UPDATE id = elders.id;

INSERT INTO elder_guardians (elder_id, family_member_id, relationship_with_elder, is_primary)
SELECT e.id, f.id, 'Con', TRUE
FROM elders e
JOIN guardian f ON f.id = @uc30_family_id AND f.phone = @uc30_family_phone
WHERE e.id = @uc30_elder_id
ON DUPLICATE KEY UPDATE elder_id = elder_guardians.elder_id;

INSERT INTO smartwatches (elder_id, serial_number)
SELECT e.id, @uc30_watch_serial
FROM elders e
JOIN elder_guardians g ON g.elder_id = e.id AND g.family_member_id = @uc30_family_id
WHERE e.id = @uc30_elder_id
ON DUPLICATE KEY UPDATE id = smartwatches.id;

INSERT INTO service_requests
    (id, elder_id, smartwatch_id, family_member_id, service_name,
     elder_voice_transcript, requested_time, status, draft_version)
SELECT d.id, e.id, w.id, f.id, d.service_name, d.transcript,
    @uc30_requested_time + INTERVAL d.offset_hours HOUR, 'DRAFT_WAITING_FAMILY', 0
FROM elders e
JOIN elder_guardians g ON g.elder_id = e.id
JOIN guardian f ON f.id = g.family_member_id
JOIN smartwatches w ON w.serial_number = @uc30_watch_serial AND w.elder_id = e.id
CROSS JOIN (
    SELECT @uc30_approve_request_id AS id,
        'UC30 - Dọn dẹp nhà cửa' AS service_name,
        'Đặt lịch dọn nhà lúc 9 giờ sáng ngày mai giúp tôi.' AS transcript,
        0 AS offset_hours
    UNION ALL
    SELECT @uc30_reject_request_id,
        'UC30 - Hỗ trợ ăn uống',
        'Đặt lịch hỗ trợ ăn uống lúc 12 giờ trưa ngày mai giúp tôi.',
        3
) d
WHERE e.id = @uc30_elder_id AND f.id = @uc30_family_id AND f.phone = @uc30_family_phone;

UPDATE service_requests s
JOIN service_catalog c ON c.active = TRUE AND c.price_vnd > 0 AND c.code = CASE
    WHEN s.id = @uc30_approve_request_id THEN 'HOUSE_CLEANING'
    ELSE (
        SELECT meal.code FROM service_catalog meal
        WHERE meal.active = TRUE AND meal.price_vnd > 0 AND meal.code IN ('MEAL_ASSISTANCE', 'DEMO_MEAL')
        ORDER BY (meal.code = 'MEAL_ASSISTANCE') DESC
        LIMIT 1
    )
END
SET s.catalog_service_id = c.id, s.draft_version = s.draft_version + 1
WHERE s.id IN (@uc30_approve_request_id, @uc30_reject_request_id)
  AND s.family_member_id = @uc30_family_id
  AND s.elder_id = @uc30_elder_id
  AND s.catalog_service_id IS NULL;

COMMIT;

SELECT f.phone, e.full_name AS elder_name, s.id AS request_id,
    s.service_name, s.requested_time, s.status
FROM guardian f
JOIN elder_guardians g ON g.family_member_id = f.id
JOIN elders e ON e.id = g.elder_id
JOIN service_requests s ON s.elder_id = e.id AND s.family_member_id = f.id
WHERE f.id = @uc30_family_id AND f.phone = @uc30_family_phone
  AND s.id IN (@uc30_approve_request_id, @uc30_reject_request_id)
ORDER BY s.requested_time;
