-- MySQL local, schema có elder_guardians và service_catalog.
-- Mobile Người thân: 0900000130 / 12345678.
-- Chạy lại giữ nguyên trạng thái và quyết định của nháp.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
USE elder_care_db;
SET @family = '30000000-0000-0000-0000-000000000101';
SET @elder = '30000000-0000-0000-0000-000000000102';
SET @watch = '30000000-0000-0000-0000-000000000103';
SET @draft = '30000000-0000-0000-0000-000000000104';
SET @phone = '0900000130';
SET @address = 'Phường Bồ Đề, Thành phố Hà Nội';

START TRANSACTION;

INSERT INTO family_members (id, phone, password_hash, full_name)
VALUES (@family, @phone, '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke',
        'Nguyễn Minh An (UC30 Ăn uống)')
ON DUPLICATE KEY UPDATE id = family_members.id;

SET @insert_elder = IF(EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'elders' AND column_name = 'family_member_id'),
    'INSERT INTO elders (id, family_member_id, full_name, date_of_birth, gender, relationship_with_family, home_address)
SELECT @elder, @family, ''Ông Nguyễn Văn Bình (UC30 Ăn uống)'', ''1950-01-01'', ''MALE'', ''Bố ruột'',
       @address
FROM family_members WHERE id = @family AND phone = @phone
ON DUPLICATE KEY UPDATE id = elders.id',
    'INSERT INTO elders (id, full_name, date_of_birth, gender, relationship_with_family, home_address)
SELECT @elder, ''Ông Nguyễn Văn Bình (UC30 Ăn uống)'', ''1950-01-01'', ''MALE'', ''Bố ruột'',
       @address
FROM family_members WHERE id = @family AND phone = @phone
ON DUPLICATE KEY UPDATE id = elders.id');
PREPARE insert_elder FROM @insert_elder;
EXECUTE insert_elder;
DEALLOCATE PREPARE insert_elder;

INSERT INTO elder_guardians (elder_id, family_member_id, relationship_with_elder, is_primary)
SELECT e.id, f.id, 'Con', TRUE
FROM elders e JOIN family_members f ON f.id = @family AND f.phone = @phone
WHERE e.id = @elder
ON DUPLICATE KEY UPDATE elder_id = elder_guardians.elder_id;

INSERT INTO smartwatches (id, elder_id, serial_number)
SELECT @watch, elder_id, 'WATCH-LOCAL-UC30-MEAL'
FROM elder_guardians WHERE elder_id = @elder AND family_member_id = @family
ON DUPLICATE KEY UPDATE id = smartwatches.id;

INSERT INTO service_requests
    (id, elder_id, smartwatch_id, family_member_id, catalog_service_id,
     service_name, elder_voice_transcript, requested_time, status, draft_version)
SELECT @draft, g.elder_id, w.id, g.family_member_id, c.id, c.name,
       'Ngày mai tôi cần người đến cho tôi ăn cơm lúc 12h trưa mai',
       TIMESTAMP(DATE(UTC_TIMESTAMP() + INTERVAL 31 HOUR), '12:00:00'),
       'DRAFT_WAITING_FAMILY', 0
FROM elder_guardians g
JOIN smartwatches w ON w.id = @watch AND w.elder_id = g.elder_id
JOIN service_catalog c ON c.id = (SELECT meal.id FROM service_catalog meal
    WHERE meal.active = TRUE AND meal.code IN ('MEAL_ASSISTANCE', 'DEMO_MEAL')
    ORDER BY (meal.code = 'MEAL_ASSISTANCE') DESC LIMIT 1)
WHERE g.elder_id = @elder AND g.family_member_id = @family
ON DUPLICATE KEY UPDATE id = service_requests.id;

UPDATE elders e JOIN elder_guardians g ON g.elder_id = e.id
SET e.home_address = @address
WHERE e.id = @elder AND g.family_member_id = @family
  AND e.home_address = 'Địa chỉ kiểm thử UC30';

-- Tọa độ xấp xỉ dùng để kiểm thử điểm khoảng cách theo phường.
INSERT INTO matching_locations (address_key, latitude, longitude, approximate)
VALUES (@address, 21.041, 105.889, TRUE)
ON DUPLICATE KEY UPDATE address_key = matching_locations.address_key;
UPDATE elders e
JOIN elder_guardians g ON g.elder_id = e.id AND g.family_member_id = @family
JOIN managers m ON m.id = 'c0000000-0000-0000-0000-000000000001'
SET e.managed_by_manager_id = m.id
WHERE e.id = @elder AND e.managed_by_manager_id IS NULL;
COMMIT;

SELECT f.phone, e.full_name AS elder_name, e.home_address, r.service_name, r.requested_time, r.status
FROM service_requests r
JOIN family_members f ON f.id = r.family_member_id
JOIN elders e ON e.id = r.elder_id
WHERE r.id = @draft AND f.id = @family AND f.phone = @phone;
