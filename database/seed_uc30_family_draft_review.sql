-- Dữ liệu kiểm thử UC30 cho MySQL local. Chạy sau khi cập nhật schema đến V14.
-- Mobile: vai trò Người thân, SĐT 0900000030, mật khẩu 12345678.
-- Chạy lại sẽ giữ các quyết định đã lưu trên hai nháp mẫu.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
USE elder_care_db;

SET @uc30_family_id = '30000000-0000-0000-0000-000000000001';
SET @uc30_elder_id = '30000000-0000-0000-0000-000000000002';
SET @uc30_watch_id = '30000000-0000-0000-0000-000000000003';
SET @uc30_family_phone = '0900000030';
SET @uc30_requested_time = TIMESTAMP(DATE(UTC_TIMESTAMP() + INTERVAL 31 HOUR), '09:00:00');

START TRANSACTION;

INSERT INTO family_members (id, phone, password_hash, full_name)
VALUES (@uc30_family_id, @uc30_family_phone,
    '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke',
    'Nguyễn Minh An (UC30)')
ON DUPLICATE KEY UPDATE id = family_members.id;

INSERT INTO elders (id, family_member_id, full_name, date_of_birth, gender,
    relationship_with_family, home_address)
SELECT @uc30_elder_id, f.id, 'Ông Nguyễn Văn Bình (UC30)', '1950-01-01',
    'MALE', 'Bố ruột', 'Địa chỉ kiểm thử UC30'
FROM family_members f
WHERE f.id = @uc30_family_id AND f.phone = @uc30_family_phone
ON DUPLICATE KEY UPDATE id = elders.id;

INSERT INTO smartwatches (id, elder_id, serial_number)
SELECT @uc30_watch_id, e.id, 'WATCH-LOCAL-UC30'
FROM elders e
WHERE e.id = @uc30_elder_id AND e.family_member_id = @uc30_family_id
ON DUPLICATE KEY UPDATE id = smartwatches.id;

INSERT INTO service_requests
    (id, elder_id, smartwatch_id, family_member_id, service_name,
     elder_voice_transcript, requested_time, status, draft_version)
SELECT d.id, e.id, w.id, f.id, d.service_name, d.transcript,
    @uc30_requested_time + INTERVAL d.offset_hours HOUR, 'DRAFT_WAITING_FAMILY', 0
FROM elders e
JOIN family_members f ON f.id = e.family_member_id
LEFT JOIN smartwatches w ON w.elder_id = e.id
CROSS JOIN (
    SELECT '30000000-0000-0000-0000-000000000004' AS id,
        'UC30 - Dọn dẹp nhà cửa' AS service_name,
        'Đặt lịch dọn nhà lúc 9 giờ sáng ngày mai giúp tôi.' AS transcript,
        0 AS offset_hours
    UNION ALL
    SELECT '30000000-0000-0000-0000-000000000005',
        'UC30 - Hỗ trợ ăn uống',
        'Đặt lịch hỗ trợ ăn uống lúc 12 giờ trưa ngày mai giúp tôi.',
        3
) d
WHERE e.id = @uc30_elder_id AND f.id = @uc30_family_id AND f.phone = @uc30_family_phone
ON DUPLICATE KEY UPDATE service_requests.id = service_requests.id;

UPDATE service_requests s
JOIN service_catalog c ON c.active = TRUE AND c.code = CASE
    WHEN s.id = '30000000-0000-0000-0000-000000000004' THEN 'HOUSE_CLEANING'
    ELSE (
        SELECT meal.code FROM service_catalog meal
        WHERE meal.active = TRUE AND meal.code IN ('MEAL_ASSISTANCE', 'DEMO_MEAL')
        ORDER BY (meal.code = 'MEAL_ASSISTANCE') DESC
        LIMIT 1
    )
END
SET s.catalog_service_id = c.id, s.draft_version = s.draft_version + 1
WHERE s.id IN ('30000000-0000-0000-0000-000000000004',
               '30000000-0000-0000-0000-000000000005')
  AND s.family_member_id = @uc30_family_id
  AND s.elder_id = @uc30_elder_id
  AND s.catalog_service_id IS NULL;

COMMIT;

SELECT f.phone, e.full_name AS elder_name, s.id AS request_id,
    s.service_name, s.requested_time, s.status
FROM family_members f
JOIN elders e ON e.family_member_id = f.id
JOIN service_requests s ON s.elder_id = e.id AND s.family_member_id = f.id
WHERE f.id = @uc30_family_id AND f.phone = @uc30_family_phone
  AND s.id IN ('30000000-0000-0000-0000-000000000004',
               '30000000-0000-0000-0000-000000000005')
ORDER BY s.requested_time;
