-- MySQL local, schema đến V18 và có tài khoản Manager UC07.
-- Chạy seed_iter2_iter3_chung.sql từ thư mục gốc repo để nạp cả hai iteration.
-- Mỗi lượt chạy tạo một bộ yêu cầu mới. Tài khoản mẫu dùng mật khẩu 12345678.
-- Để chỉ tạo ca UC34 cho Hộ lý đã duyệt, đặt @iter2_existing_caregiver_phone trước khi chạy.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;

SET @iter2_now = UTC_TIMESTAMP() + INTERVAL 7 HOUR;
SET @iter2_offer_expires = @iter2_now + INTERVAL 1 DAY;
SET @iter2_batch = DATE_FORMAT(@iter2_now, '%d/%m %H:%i:%s');
SET @iter2_family = '30000000-0000-0000-0000-000000000001';
SET @iter2_elder = '30000000-0000-0000-0000-000000000002';
SET @iter2_watch = '30000000-0000-0000-0000-000000000003';
SET @iter2_address = '120 Nguyễn Thị Minh Khai, Phường Bàn Cờ, TP. Hồ Chí Minh';
SET @iter2_password = '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke';
SET @iter2_caregiver = '34000000-0000-0000-0000-000000000001';
SET @iter2_caregiver_phone = CONVERT(COALESCE(@iter2_existing_caregiver_phone, '0900000034')
    USING utf8mb4) COLLATE utf8mb4_unicode_ci;
SET @iter2_approve = UUID(), @iter2_reject = UUID(), @iter2_pay = UUID(),
    @iter2_accept = UUID(), @iter2_decline = UUID(), @iter2_manual = UUID();

START TRANSACTION;

INSERT INTO family_members (id, phone, password_hash, full_name)
VALUES (@iter2_family, '0900000030', @iter2_password, 'Gia đình mẫu Iteration 2')
ON DUPLICATE KEY UPDATE id = family_members.id;

INSERT INTO elders (id, full_name, date_of_birth, gender, relationship_with_family, home_address)
SELECT @iter2_elder, 'Ông Nguyễn Văn Bình (UC30)', '1950-01-01', 'MALE', 'Bố ruột', @iter2_address
FROM family_members f
WHERE f.id = @iter2_family AND f.phone = '0900000030'
ON DUPLICATE KEY UPDATE id = elders.id;

INSERT INTO elder_guardians (elder_id, family_member_id, relationship_with_elder, is_primary)
SELECT e.id, f.id, 'Con', TRUE
FROM elders e
JOIN family_members f ON f.id = @iter2_family AND f.phone = '0900000030'
WHERE e.id = @iter2_elder
ON DUPLICATE KEY UPDATE elder_id = elder_guardians.elder_id;

INSERT INTO smartwatches (id, elder_id, serial_number)
SELECT @iter2_watch, g.elder_id, 'WATCH-LOCAL-UC30'
FROM elder_guardians g
WHERE g.elder_id = @iter2_elder AND g.family_member_id = @iter2_family
ON DUPLICATE KEY UPDATE id = smartwatches.id;

-- Mỗi lượt chạy dùng một ngày riêng để các ca đã nhận không chặn lượt mới.
SELECT TIMESTAMP(GREATEST(DATE(@iter2_now + INTERVAL 2 DAY),
    COALESCE(DATE(MAX(requested_time)) + INTERVAL 1 DAY, DATE(@iter2_now))), '08:00:00')
INTO @iter2_start
FROM service_requests
WHERE elder_id = @iter2_elder AND service_name LIKE 'UC34 - Ca dọn dẹp%';

UPDATE elders e
JOIN elder_guardians g ON g.elder_id = e.id AND g.family_member_id = @iter2_family
JOIN managers m ON m.phone = '0900000707' AND m.account_status = 'ACTIVE'
SET e.managed_by_manager_id = m.id
WHERE e.id = @iter2_elder
  AND e.managed_by_manager_id IS NULL
  AND @iter2_existing_caregiver_phone IS NULL;

INSERT INTO caregivers (id, phone, password_hash, full_name, recruitment_status,
    account_status, experience_years, desired_jobs, specialty_groups)
SELECT @iter2_caregiver, @iter2_caregiver_phone,
    @iter2_password,
    'Hộ lý mẫu Iteration 2', 'APPROVED', 'ACTIVE', 5,
    JSON_ARRAY('HOUSE_CLEANING'), JSON_ARRAY('DAILY_LIVING')
WHERE @iter2_existing_caregiver_phone IS NULL
ON DUPLICATE KEY UPDATE id = caregivers.id;

-- Tài khoản thứ hai có thể nhận lời mời tiếp theo khi Hộ lý chính từ chối.
INSERT INTO caregivers (id, phone, password_hash, full_name, recruitment_status,
    account_status, experience_years, desired_jobs, specialty_groups)
SELECT '34000000-0000-0000-0000-000000000002', '0900000334', @iter2_password,
    'Hộ lý dự phòng UC34', 'APPROVED', 'ACTIVE', 1, JSON_ARRAY(), JSON_ARRAY()
WHERE @iter2_existing_caregiver_phone IS NULL
ON DUPLICATE KEY UPDATE id = caregivers.id;

INSERT INTO caregivers (id, phone, password_hash, full_name, recruitment_status,
    account_status, experience_years, skills, specialty_groups, submitted_at)
SELECT '34000000-0000-0000-0000-000000000003', '0900000734', @iter2_password,
    'Hồ sơ chờ duyệt UC07', 'PENDING', 'ACTIVE', 2,
    JSON_ARRAY('Hỗ trợ sinh hoạt'), JSON_ARRAY('DAILY_LIVING'), @iter2_now
WHERE @iter2_existing_caregiver_phone IS NULL
ON DUPLICATE KEY UPDATE id = caregivers.id;

SET @iter2_caregiver = (
    SELECT id FROM caregivers WHERE phone = @iter2_caregiver_phone
      AND recruitment_status = 'APPROVED' AND account_status = 'ACTIVE'
);

INSERT INTO service_requests
    (id, elder_id, family_member_id, smartwatch_id, manager_id, catalog_service_id,
     service_name, elder_voice_transcript, requested_time, scheduled_end, service_address, booked_price_vnd,
    paid_at, status, draft_version, family_decided_at, matching_state, matching_round,
    booking_confirmed_at, matching_stage, matching_next_at, matching_reason)
SELECT d.id, e.id, g.family_member_id, w.id, e.managed_by_manager_id, c.id,
    CONCAT(d.label, ' · ', @iter2_batch),
    IF(d.approved, NULL, 'Tôi cần đặt lịch dọn dẹp không gian sinh hoạt.'),
    DATE_ADD(@iter2_start, INTERVAL d.hour_offset HOUR),
    IF(d.paid, DATE_ADD(DATE_ADD(@iter2_start, INTERVAL d.hour_offset HOUR),
        INTERVAL c.duration_minutes MINUTE), NULL),
    @iter2_address, IF(d.paid, c.price_vnd, NULL), IF(d.paid, @iter2_now, NULL),
    IF(d.approved, 'FAMILY_APPROVED', 'DRAFT_WAITING_FAMILY'),
    d.approved, IF(d.approved, @iter2_now, NULL),
    d.matching_state, IF(d.matching_state = 'INVITING', 1, 0),
    IF(d.paid, @iter2_now, NULL), IF(d.matching_state = 'INVITING', 1, 0),
    CASE d.matching_state
        WHEN 'INVITING' THEN @iter2_offer_expires
        WHEN 'NEEDS_MANAGER' THEN DATE_ADD(@iter2_start, INTERVAL 8 HOUR)
    END,
    IF(d.matching_state = 'NEEDS_MANAGER', 'NO_ELIGIBLE_CAREGIVERS', NULL)
FROM elders e
JOIN elder_guardians g ON g.elder_id = e.id AND g.family_member_id = @iter2_family
LEFT JOIN smartwatches w ON w.id = @iter2_watch AND w.elder_id = e.id
JOIN service_catalog c ON c.code = 'HOUSE_CLEANING' AND c.active = TRUE AND c.price_vnd > 0
CROSS JOIN (
    SELECT @iter2_approve AS id, 'UC30 - Dọn dẹp để duyệt' AS label,
        0 AS hour_offset, 0 AS approved, 0 AS paid, 'NOT_STARTED' AS matching_state
    UNION ALL SELECT @iter2_reject, 'UC30 - Dọn dẹp để từ chối', 2, 0, 0, 'NOT_STARTED'
    UNION ALL SELECT @iter2_pay, 'UC31 - Dọn dẹp để thanh toán', 4, 1, 0, 'NOT_STARTED'
    UNION ALL SELECT @iter2_accept, 'UC34 - Ca dọn dẹp để nhận', 6, 1, 1, 'INVITING'
    UNION ALL SELECT @iter2_manual, 'UC32 - Ca đã trả tiền để phân công thủ công', 9, 1, 1, 'NEEDS_MANAGER'
    UNION ALL SELECT @iter2_decline, 'UC34 - Ca dọn dẹp để từ chối', 12, 1, 1, 'INVITING'
) d
WHERE e.id = @iter2_elder
  AND e.managed_by_manager_id IS NOT NULL
  AND @iter2_caregiver IS NOT NULL
  AND (@iter2_existing_caregiver_phone IS NULL OR d.matching_state = 'INVITING');

INSERT INTO booking_payment_attempts
    (id, request_id, amount_vnd, status, created_at, expires_at, resolved_at)
SELECT UUID(), s.id, s.booked_price_vnd, 'SUCCEEDED', @iter2_now,
    @iter2_now + INTERVAL 15 MINUTE, @iter2_now
FROM service_requests s WHERE s.id IN (@iter2_accept, @iter2_decline, @iter2_manual);

INSERT INTO caregiver_availability (id, caregiver_id, starts_at, ends_at)
SELECT UUID(), cg.id, s.requested_time,
    COALESCE(s.scheduled_end, DATE_ADD(s.requested_time, INTERVAL c.duration_minutes MINUTE))
FROM service_requests s
JOIN service_catalog c ON c.id = s.catalog_service_id
JOIN caregivers cg ON cg.id = @iter2_caregiver
  OR (s.id = @iter2_decline AND @iter2_existing_caregiver_phone IS NULL
      AND cg.id = '34000000-0000-0000-0000-000000000002' AND cg.phone = '0900000334')
WHERE s.id IN (@iter2_accept, @iter2_decline, @iter2_pay, @iter2_manual, @iter2_approve)
  AND NOT EXISTS (
    SELECT 1 FROM caregiver_availability a WHERE a.caregiver_id = cg.id
      AND a.starts_at = s.requested_time
      AND a.ends_at = COALESCE(s.scheduled_end,
          DATE_ADD(s.requested_time, INTERVAL c.duration_minutes MINUTE))
  );

INSERT INTO assignment_offers
    (id, request_id, caregiver_id, round, state, offered_at, expires_at,
     preference_points, specialty_points, experience_points, distance_points, estimated_distance)
SELECT UUID(), s.id, cg.id, 1, 'PENDING', @iter2_now, @iter2_offer_expires,
    40, 25, 10, 0, FALSE
FROM service_requests s
JOIN caregivers cg ON cg.id = @iter2_caregiver
WHERE s.id IN (@iter2_accept, @iter2_decline);

COMMIT;

SELECT s.id, s.service_name, s.status, s.requested_time, c.price_vnd, c.duration_minutes,
    s.matching_state, m.phone AS manager_phone, o.id AS offer_id, o.state AS offer_state
FROM service_requests s
JOIN service_catalog c ON c.id = s.catalog_service_id
LEFT JOIN managers m ON m.id = s.manager_id
LEFT JOIN assignment_offers o ON o.request_id = s.id
WHERE s.id IN (@iter2_approve, @iter2_reject, @iter2_pay, @iter2_accept, @iter2_decline, @iter2_manual)
ORDER BY s.requested_time;
