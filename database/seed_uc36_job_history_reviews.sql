-- MySQL local, sau V17. Chọn database demo trước khi chạy.
-- Family Member 0900000036, Caregiver 0900000336. Mật khẩu demo 12345678.
-- Hộ lý 0900000035 có ca UC35 bắt đầu 5 phút sau khi nạp, có thể check-in ngay.
-- Hộ lý 0900000135 có ca UC35 đã check-in và lưu tiến độ, sẵn sàng gửi báo cáo khi check-out.
-- Chạy lại giữ nguyên booking UC36 và chỉ tạo ca mới khi hộ lý UC35 không có ca đang mở.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
SET @uc36_now = UTC_TIMESTAMP() + INTERVAL 7 HOUR;
SET @uc36_family = '36000000-0000-0000-0001-000000000001';
SET @uc36_elder = '36000000-0000-0000-0001-000000000002';
SET @uc36_caregiver = '36000000-0000-0000-0001-000000000003';
SET @uc35_caregiver = '36000000-0000-0000-0001-000000000004';
SET @uc35_checkout_caregiver = '36000000-0000-0000-0001-000000000005';
SET @uc36_password = '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke';
SET @uc36_catalog = (SELECT id FROM service_catalog WHERE code = 'HOUSE_CLEANING' LIMIT 1);
SET @uc36_report = JSON_OBJECT(
    'physical', 'STABLE',
    'mental', 'NORMAL',
    'summary', 'Đã hỗ trợ sinh hoạt và dọn dẹp khu vực chăm sóc.',
    'incident', FALSE,
    'familyNotes', 'Gia đình theo dõi và nhắc uống nước.'
);

START TRANSACTION;

INSERT INTO family_members (id, phone, password_hash, full_name)
VALUES (@uc36_family, '0900000036', @uc36_password, 'Gia đình demo UC36')
ON DUPLICATE KEY UPDATE id = family_members.id;

INSERT INTO caregivers (id, phone, password_hash, full_name, recruitment_status,
    account_status, experience_years, skills, desired_jobs, specialty_groups)
VALUES (@uc36_caregiver, '0900000336', @uc36_password, 'Người chăm sóc demo UC36',
    'APPROVED', 'ACTIVE', 4, JSON_ARRAY('Hỗ trợ sinh hoạt'),
    JSON_ARRAY('HOUSE_CLEANING'), JSON_ARRAY('DAILY_LIVING')),
    (@uc35_caregiver, '0900000035', @uc36_password, 'Hộ lý demo UC35',
    'APPROVED', 'ACTIVE', 2, JSON_ARRAY('Hỗ trợ sinh hoạt'), JSON_ARRAY(), JSON_ARRAY()),
    (@uc35_checkout_caregiver, '0900000135', @uc36_password, 'Hộ lý mẫu check-out UC35',
    'APPROVED', 'ACTIVE', 2, JSON_ARRAY('Hỗ trợ sinh hoạt'), JSON_ARRAY(), JSON_ARRAY())
ON DUPLICATE KEY UPDATE id = caregivers.id;

INSERT INTO elders (id, full_name, date_of_birth, gender,
    relationship_with_family, home_address)
SELECT @uc36_elder, 'Người cao tuổi demo UC36', '1950-01-01', 'MALE',
    'Bố ruột', 'Địa chỉ demo UC36'
FROM family_members
WHERE id = @uc36_family AND phone = '0900000036'
ON DUPLICATE KEY UPDATE id = elders.id;

INSERT INTO elder_guardians (elder_id, family_member_id, relationship_with_elder, is_primary)
SELECT e.id, f.id, 'Con', TRUE
FROM elders e
JOIN family_members f ON f.id = @uc36_family AND f.phone = '0900000036'
WHERE e.id = @uc36_elder
ON DUPLICATE KEY UPDATE elder_id = elder_guardians.elder_id;

INSERT INTO service_requests (
    id, elder_id, family_member_id, caregiver_id, catalog_service_id, service_name,
    requested_time, scheduled_end, service_address, booked_price_vnd, paid_at, assigned_at,
    status, matching_state, matching_reason, matching_failed_at, checked_in_at, check_in_category,
    care_progress, checked_out_at, check_out_category, care_report
)
SELECT
    CONCAT('36000000-0000-0000-0002-', LPAD(d.number, 12, '0')),
    e.id, g.family_member_id, IF(d.number = 7, NULL, c.id), @uc36_catalog, d.label,
    TIMESTAMPADD(MINUTE, d.start_offset, @uc36_now),
    TIMESTAMPADD(MINUTE, d.start_offset + 60, @uc36_now),
    e.home_address, 180000, TIMESTAMPADD(MINUTE, d.start_offset - 120, @uc36_now),
    IF(d.number = 7, NULL, TIMESTAMPADD(MINUTE, d.start_offset - 60, @uc36_now)),
    d.status, IF(d.number = 7, 'MATCHING_FAILED', 'CONFIRMED'),
    IF(d.number = 7, 'NO_ELIGIBLE_CAREGIVERS', NULL),
    IF(d.number = 7, TIMESTAMPADD(MINUTE, d.start_offset - 60, @uc36_now), NULL),
    IF(d.number <= 4, TIMESTAMPADD(MINUTE, d.start_offset, @uc36_now), NULL),
    IF(d.number <= 4, 'ON_TIME', NULL),
    IF(d.number <= 4, 'Đã hỗ trợ sinh hoạt và kiểm tra tình trạng người cao tuổi.', NULL),
    IF(d.status = 'COMPLETED', TIMESTAMPADD(MINUTE, d.start_offset + 60, @uc36_now), NULL),
    IF(d.status = 'COMPLETED', 'ON_TIME', NULL),
    IF(d.status = 'COMPLETED', @uc36_report, NULL)
FROM elders e
JOIN elder_guardians g ON g.elder_id = e.id AND g.family_member_id = @uc36_family
JOIN caregivers c ON c.id = @uc36_caregiver AND c.phone = '0900000336'
    AND c.account_status = 'ACTIVE' AND c.recruitment_status = 'APPROVED'
CROSS JOIN (
    SELECT 1 AS number, 'UC36 - Đang chăm sóc' AS label, -20 AS start_offset, 'IN_PROGRESS' AS status
    UNION ALL SELECT 2, 'UC36 - Hoàn thành, chưa đánh giá', -120, 'COMPLETED'
    UNION ALL SELECT 3, 'UC36 - Hoàn thành, đã đánh giá 5 sao', -1500, 'COMPLETED'
    UNION ALL SELECT 4, 'UC36 - Hoàn thành, đã đánh giá 4 sao', -2940, 'COMPLETED'
    UNION ALL SELECT 5, 'UC36 - Ca đã hủy', -4380, 'CANCELLED'
    UNION ALL SELECT 6, 'UC36 - Ca hết giờ chưa check-in', -5820, 'ASSIGNED'
    UNION ALL SELECT 7, 'UC36 - Điều phối thất bại', -7260, 'FAMILY_APPROVED'
) d
WHERE e.id = @uc36_elder
ON DUPLICATE KEY UPDATE id = service_requests.id;

INSERT INTO service_requests (
    id, elder_id, family_member_id, caregiver_id, catalog_service_id, service_name,
    requested_time, scheduled_end, service_address, booked_price_vnd, paid_at,
    assigned_at, status, matching_state
)
SELECT UUID(), e.id, g.family_member_id, c.id, s.id, 'UC35 - Ca có thể check-in ngay',
    @uc36_now + INTERVAL 5 MINUTE, @uc36_now + INTERVAL 65 MINUTE,
    e.home_address, s.price_vnd, @uc36_now, @uc36_now, 'ASSIGNED', 'CONFIRMED'
FROM elders e
JOIN elder_guardians g ON g.elder_id = e.id AND g.family_member_id = @uc36_family
JOIN caregivers c ON c.id = @uc35_caregiver AND c.phone = '0900000035'
    AND c.account_status = 'ACTIVE' AND c.recruitment_status = 'APPROVED'
JOIN service_catalog s ON s.id = @uc36_catalog
WHERE e.id = @uc36_elder
  AND NOT EXISTS (
    SELECT 1 FROM service_requests r
    WHERE r.caregiver_id = c.id
      AND (r.status = 'IN_PROGRESS'
        OR (r.status = 'ASSIGNED' AND r.scheduled_end > @uc36_now))
  );

INSERT INTO service_requests (
    id, elder_id, family_member_id, caregiver_id, catalog_service_id, service_name,
    requested_time, scheduled_end, service_address, booked_price_vnd, paid_at,
    assigned_at, status, matching_state, checked_in_at, check_in_category, care_progress
)
SELECT UUID(), e.id, g.family_member_id, c.id, s.id, 'UC35 - Check-out và gửi báo cáo',
    @uc36_now - INTERVAL 60 MINUTE, @uc36_now, e.home_address, s.price_vnd,
    @uc36_now - INTERVAL 120 MINUTE, @uc36_now - INTERVAL 90 MINUTE,
    'IN_PROGRESS', 'CONFIRMED', @uc36_now - INTERVAL 60 MINUTE, 'ON_TIME',
    'Đã hỗ trợ sinh hoạt và dọn dẹp khu vực chăm sóc.'
FROM elders e
JOIN elder_guardians g ON g.elder_id = e.id AND g.family_member_id = @uc36_family
JOIN caregivers c ON c.id = @uc35_checkout_caregiver AND c.phone = '0900000135'
    AND c.account_status = 'ACTIVE' AND c.recruitment_status = 'APPROVED'
JOIN service_catalog s ON s.id = @uc36_catalog
WHERE e.id = @uc36_elder
  AND NOT EXISTS (
    SELECT 1 FROM service_requests r
    WHERE r.caregiver_id = c.id AND r.status = 'IN_PROGRESS'
  );

INSERT INTO booking_payment_attempts (
    id, request_id, amount_vnd, status, created_at, expires_at, resolved_at
)
SELECT s.id, s.id, s.booked_price_vnd, 'SUCCEEDED', s.paid_at,
    s.paid_at + INTERVAL 15 MINUTE, s.paid_at
FROM service_requests s
WHERE s.elder_id = @uc36_elder AND s.family_member_id = @uc36_family
  AND s.id LIKE '36000000-0000-0000-0002-%'
ON DUPLICATE KEY UPDATE id = booking_payment_attempts.id;

INSERT INTO caregiver_job_reviews (booking_id, stars, comment, reviewed_at)
SELECT s.id, d.stars, d.comment, s.checked_out_at + INTERVAL 10 MINUTE
FROM service_requests s
JOIN (
    SELECT '36000000-0000-0000-0002-000000000003' AS id,
        5 AS stars, 'Chăm sóc chu đáo, báo cáo rõ ràng.' AS comment
    UNION ALL SELECT '36000000-0000-0000-0002-000000000004',
        4, 'Đúng giờ và hỗ trợ nhiệt tình.'
) d ON d.id = s.id
WHERE s.family_member_id = @uc36_family AND s.caregiver_id = @uc36_caregiver
  AND s.status = 'COMPLETED' AND s.checked_out_at IS NOT NULL AND s.care_report IS NOT NULL
ON DUPLICATE KEY UPDATE booking_id = caregiver_job_reviews.booking_id;

COMMIT;

SELECT s.id AS booking_id, s.service_name, s.requested_time, s.scheduled_end,
    s.status, r.stars
FROM service_requests s
LEFT JOIN caregiver_job_reviews r ON r.booking_id = s.id
WHERE s.elder_id = @uc36_elder AND s.family_member_id = @uc36_family
  AND s.id LIKE '36000000-0000-0000-0002-%'
ORDER BY s.requested_time DESC;

SELECT s.id, s.service_name, s.status, s.requested_time, s.scheduled_end
FROM service_requests s
WHERE (s.caregiver_id = @uc35_caregiver AND s.status = 'ASSIGNED' AND s.scheduled_end > @uc36_now)
   OR (s.caregiver_id IN (@uc35_caregiver, @uc35_checkout_caregiver) AND s.status = 'IN_PROGRESS')
ORDER BY s.requested_time;
