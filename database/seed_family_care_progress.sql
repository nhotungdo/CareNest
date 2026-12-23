-- MySQL dev. Chạy trong database của backend với hai tài khoản mẫu hiện có.
-- Người nhà 0900000391 (Nguyễn Văn An), hộ lý 0900000034.
-- Không đổi mật khẩu, không ghi đè tiến độ. Kết thúc ca rồi chạy lại để tạo ca mới.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
START TRANSACTION;
SET @cp_now = UTC_TIMESTAMP() + INTERVAL 7 HOUR;
SET @cp_done = 'ce110000-0000-4000-8000-000000000391';
SET @cp_live = UUID();
SET @cp_cg = (SELECT id FROM caregivers WHERE phone = '0900000034'
    AND account_status = 'ACTIVE' AND recruitment_status = 'APPROVED' FOR UPDATE);
SET @cp_family = (SELECT id FROM guardian WHERE phone = '0900000391' AND account_status = 'ACTIVE');
SET @cp_elder = (SELECT e.id FROM elders e JOIN elder_guardians g ON g.elder_id = e.id
    WHERE g.family_member_id = @cp_family AND g.is_primary = TRUE
      AND e.full_name = 'Nguyễn Văn An' AND e.managed_by_manager_id IS NOT NULL);

INSERT INTO service_requests
    (id, elder_id, family_member_id, manager_id, caregiver_id, catalog_service_id,
     service_name, service_address, requested_time, scheduled_end, status, created_at,
     family_decided_at, draft_version, booking_confirmed_at, booked_price_vnd, paid_at,
     assigned_at, matching_state, matching_round, matching_stage, checked_in_at,
     check_in_category, care_progress, checked_out_at, check_out_category, care_report)
SELECT d.id, e.id, @cp_family, e.managed_by_manager_id, @cp_cg, s.id,
    s.name, e.home_address, d.start_at, d.start_at + INTERVAL s.duration_minutes MINUTE,
    d.state, d.start_at - INTERVAL 4 HOUR, d.start_at - INTERVAL 3 HOUR, 1,
    d.start_at - INTERVAL 170 MINUTE, s.price_vnd, d.start_at - INTERVAL 160 MINUTE,
    d.start_at - INTERVAL 150 MINUTE, 'CONFIRMED', 1, 1, d.start_at, 'ON_TIME',
    IF(d.state = 'IN_PROGRESS',
       CONCAT('Đã trò chuyện cùng ông An.', CHAR(10), 'Ông đang nghe nhạc.'),
       'Đã hỗ trợ ông An ăn sáng và uống nước.'),
    IF(d.state = 'COMPLETED', d.start_at + INTERVAL s.duration_minutes MINUTE, NULL),
    IF(d.state = 'COMPLETED', 'ON_TIME', NULL),
    IF(d.state = 'COMPLETED', JSON_OBJECT('physical', 'STABLE', 'mental', 'NORMAL',
       'summary', 'Ông ăn ngon miệng, tinh thần thoải mái.',
       'incident', CAST('false' AS JSON), 'familyNotes', 'Ông thích ăn cháo.'), NULL)
FROM (
    SELECT @cp_live AS id, 'COMPANIONSHIP' AS code, 'IN_PROGRESS' AS state,
           @cp_now - INTERVAL 5 MINUTE AS start_at
    UNION ALL
    SELECT @cp_done, 'MEAL_ASSISTANCE', 'COMPLETED',
           TIMESTAMP(DATE(@cp_now) - INTERVAL 1 DAY, '08:00:00')
) d
JOIN service_catalog s ON s.code = d.code AND s.active = TRUE
JOIN elders e ON e.id = @cp_elder
WHERE @cp_cg IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM service_requests r
    WHERE r.id = d.id OR (
      (r.caregiver_id = @cp_cg OR r.elder_id = e.id)
      AND ((d.state = 'IN_PROGRESS' AND r.status = 'IN_PROGRESS')
        OR (r.status IN ('ASSIGNED','IN_PROGRESS','COMPLETED')
          AND r.requested_time < d.start_at + INTERVAL s.duration_minutes MINUTE
          AND COALESCE(r.checked_out_at, r.scheduled_end) > d.start_at))
    )
  );
COMMIT;

SELECT r.id, r.service_name, r.status, r.requested_time, r.scheduled_end,
       r.care_progress, r.care_report IS NOT NULL AS has_report
FROM service_requests r
WHERE r.family_member_id = @cp_family AND r.caregiver_id = @cp_cg
  AND r.elder_id = @cp_elder AND (r.id = @cp_done OR r.status = 'IN_PROGRESS');
