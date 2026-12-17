-- MySQL demo với schema hiện tại. Chọn database demo trước khi chạy.
-- Gia đình: 0900000049. Hộ lý: 0900000149. Mật khẩu demo: 12345678.
-- Ca C bắt đầu sau 1 ngày để test check-in và check-out trước giờ bắt đầu.
-- Ca D đã check-out và có báo cáo, sẵn sàng để gia đình đánh giá ngay.
-- Chạy lại giữ nguyên tiến độ và đánh giá của các ca đã tạo.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
SET @visit_now = UTC_TIMESTAMP() + INTERVAL 7 HOUR;
SET @visit_family = '49000000-0000-0000-0001-000000000001';
SET @visit_elder = '49000000-0000-0000-0001-000000000002';
SET @visit_caregiver = '49000000-0000-0000-0001-000000000003';
SET @visit_a = '49000000-0000-0000-0002-000000000001';
SET @visit_b = '49000000-0000-0000-0002-000000000002';
SET @visit_password = '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke';

START TRANSACTION;

INSERT INTO guardian (id, phone, password_hash, full_name)
VALUES (@visit_family, '0900000049', @visit_password, 'Gia đình demo ca sáng')
ON DUPLICATE KEY UPDATE id = guardian.id;

INSERT INTO caregivers (id, phone, password_hash, full_name, recruitment_status, account_status)
VALUES (@visit_caregiver, '0900000149', @visit_password, 'Hộ lý demo ca sáng', 'APPROVED', 'ACTIVE')
ON DUPLICATE KEY UPDATE id = caregivers.id;

INSERT INTO elders (id, full_name, date_of_birth, gender, home_address)
SELECT @visit_elder, 'Người cao tuổi demo ca sáng', '1950-01-01', 'MALE',
    'Địa chỉ demo, TP. Hồ Chí Minh'
FROM guardian
WHERE id = @visit_family AND phone = '0900000049'
ON DUPLICATE KEY UPDATE id = elders.id;

INSERT INTO elder_guardians (elder_id, family_member_id, relationship_with_elder, is_primary)
SELECT elder.id, family.id, 'Con', TRUE
FROM elders elder
JOIN guardian family ON family.id = @visit_family AND family.phone = '0900000049'
WHERE elder.id = @visit_elder
ON DUPLICATE KEY UPDATE elder_id = elder_guardians.elder_id;

INSERT INTO service_requests (
    id, elder_id, family_member_id, caregiver_id, service_name, requested_time,
    scheduled_end, service_address, booked_price_vnd, paid_at, booking_confirmed_at,
    assigned_at, status, matching_state, checked_in_at, check_in_category,
    care_progress, checked_out_at, check_out_category, care_report
)
SELECT demo.id, elder.id, link.family_member_id, caregiver.id, demo.service_name,
    demo.starts_at, demo.starts_at + INTERVAL 60 MINUTE, elder.home_address,
    150000, LEAST(@visit_now, demo.starts_at - INTERVAL 2 HOUR),
    LEAST(@visit_now, demo.starts_at - INTERVAL 2 HOUR),
    LEAST(@visit_now, demo.starts_at - INTERVAL 1 HOUR),
    CASE WHEN demo.completed THEN 'COMPLETED' ELSE 'ASSIGNED' END, 'CONFIRMED',
    IF(demo.completed, demo.starts_at + INTERVAL 3 MINUTE, NULL),
    IF(demo.completed, 'ON_TIME', NULL),
    IF(demo.completed, 'Đã hỗ trợ sinh hoạt và nhắc uống nước.', NULL),
    IF(demo.completed, demo.starts_at + INTERVAL 65 MINUTE, NULL),
    IF(demo.completed, 'ON_TIME', NULL),
    IF(demo.completed, JSON_OBJECT(
        'physical', 'STABLE',
        'mental', 'NORMAL',
        'summary', 'Đã hỗ trợ sinh hoạt và nhắc uống nước.',
        'incident', CAST('false' AS JSON),
        'checkoutReason', 'Đã hoàn thành các hoạt động chăm sóc theo kế hoạch.'
    ), NULL)
FROM elders elder
JOIN elder_guardians link ON link.elder_id = elder.id AND link.family_member_id = @visit_family
JOIN caregivers caregiver ON caregiver.id = @visit_caregiver AND caregiver.phone = '0900000149'
    AND caregiver.account_status = 'ACTIVE' AND caregiver.recruitment_status = 'APPROVED'
CROSS JOIN (
    SELECT @visit_a AS id, 'Demo C - Check-in trước giờ bắt đầu' AS service_name,
        @visit_now + INTERVAL 1 DAY AS starts_at, FALSE AS completed
    UNION ALL
    SELECT @visit_b, 'Demo D - Gia đình gửi đánh giá',
        @visit_now - INTERVAL 1 DAY, TRUE
) demo
WHERE elder.id = @visit_elder
ON DUPLICATE KEY UPDATE id = service_requests.id;

COMMIT;

SELECT id AS booking_id, service_name, status, requested_time, scheduled_end,
    checked_in_at, checked_out_at, review_json IS NOT NULL AS has_feedback
FROM service_requests
WHERE id IN (@visit_a, @visit_b) AND family_member_id = @visit_family
ORDER BY id;
