-- MySQL local, schema V21+. Requires demo guardian 0900000030 with the UC30 elder and an active manager.
-- Caregiver demo: 0900000034 / 12345678. Sample coordinates are for testing.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
USE elder_care_db;

SET @local_now = UTC_TIMESTAMP() + INTERVAL 7 HOUR;
SET @draft_start = TIMESTAMP(DATE(@local_now + INTERVAL 1 DAY), '09:00:00');
SET @custom_address = '120 Nguyễn Thị Minh Khai, Phường Bàn Cờ, TP. Hồ Chí Minh';
SET @work_address = 'Hộ lý mẫu CareNest, Phường Bàn Cờ, TP. Hồ Chí Minh';
SET @elder_id = '30000000-0000-0000-0000-000000000002';
SET @caregiver_id = '34000000-0000-0000-0000-000000000001';
SET @draft_id = UUID();

START TRANSACTION;

SELECT g.id, e.home_address, m.id INTO @family_id, @home_address, @manager_id
FROM elders e
JOIN elder_guardians eg ON eg.elder_id = e.id
JOIN guardian g ON g.id = eg.family_member_id AND g.phone = '0900000030'
JOIN managers m ON m.id = e.managed_by_manager_id AND m.account_status = 'ACTIVE'
WHERE e.id = @elder_id;

INSERT INTO system_configs (config_group, config_key, payload_json)
SELECT 'MATCHING_LOCATION', location.address,
    JSON_OBJECT('latitude', location.lat, 'longitude', location.lon, 'approximate', TRUE)
FROM (
    SELECT @home_address AS address, 10.7761 AS lat, 106.6891 AS lon
    UNION ALL SELECT @custom_address, 10.7767, 106.6902
    UNION ALL SELECT @work_address, 10.7743, 106.6864
) location
WHERE @family_id IS NOT NULL AND CHAR_LENGTH(location.address) BETWEEN 1 AND 120
ON DUPLICATE KEY UPDATE id = system_configs.id;

INSERT INTO caregivers (id, phone, password_hash, full_name, approved_by_manager_id,
    recruitment_status, account_status, experience_years, desired_jobs, specialty_groups,
    registration_work_address, availability_json)
SELECT @caregiver_id, '0900000034', '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke',
    'Hộ lý mẫu Iteration 2', @manager_id, 'APPROVED', 'ACTIVE', 5,
    JSON_ARRAY('HOUSE_CLEANING'), JSON_ARRAY('DAILY_LIVING'), @work_address,
    JSON_ARRAY(JSON_OBJECT(
        'id', UUID(), 'caregiverId', @caregiver_id,
        'startsAt', DATE_FORMAT(@local_now, '%Y-%m-%dT%H:%i:%s'),
        'endsAt', DATE_FORMAT(@local_now + INTERVAL 7 DAY, '%Y-%m-%dT%H:%i:%s')))
WHERE @family_id IS NOT NULL
ON DUPLICATE KEY UPDATE id = caregivers.id;

INSERT INTO smartwatches (elder_id, serial_number)
SELECT @elder_id, 'WATCH-LOCAL-UC30' WHERE @family_id IS NOT NULL
ON DUPLICATE KEY UPDATE id = smartwatches.id;

INSERT INTO service_requests (id, elder_id, smartwatch_id, family_member_id,
    catalog_service_id, service_name, elder_voice_transcript, requested_time, service_address, status)
SELECT @draft_id, @elder_id, w.id, @family_id, c.id, c.name,
    'Đặt lịch dọn dẹp nhà lúc 9 giờ sáng mai.', @draft_start, @home_address, 'DRAFT_WAITING_FAMILY'
FROM service_catalog c
JOIN smartwatches w ON w.elder_id = @elder_id
WHERE @family_id IS NOT NULL AND c.code = 'HOUSE_CLEANING' AND c.active = TRUE;

COMMIT;

SELECT @home_address AS elder_home_address, @custom_address AS edited_address,
    @draft_start AS watch_draft_start, r.id AS watch_draft_id
FROM (SELECT 1) seed
LEFT JOIN service_requests r ON r.id = @draft_id;
