-- MySQL V21+. Chạy trên database demo mà backend đang dùng.
-- Mặc định dùng Manager 0900000707. Sửa số điện thoại bên dưới nếu dùng tài khoản khác.
-- Tạo 5 ca đã hoàn thành, trong đó có 2 đánh giá cần xem xét.
-- Chạy lại giữ nguyên các bản ghi đã tạo.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
SET @review_manager_phone = '0900000707';
SET @review_manager = (
    SELECT id FROM managers WHERE phone = @review_manager_phone AND account_status = 'ACTIVE'
);
SET @review_now = UTC_TIMESTAMP() + INTERVAL 7 HOUR;
SET @review_family = '50000000-0000-0000-0001-000000000001';
SET @review_elder = '50000000-0000-0000-0001-000000000002';
SET @review_caregiver = '50000000-0000-0000-0001-000000000003';
SET @review_password = '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke';

START TRANSACTION;

INSERT INTO guardian (id, phone, password_hash, full_name)
SELECT @review_family, '0900000050', @review_password, 'Gia đình demo đánh giá'
WHERE @review_manager IS NOT NULL
ON DUPLICATE KEY UPDATE id = guardian.id;

INSERT INTO caregivers (id, phone, password_hash, full_name, recruitment_status, account_status)
SELECT @review_caregiver, '0900000150', @review_password, 'Hộ lý demo đánh giá', 'APPROVED', 'ACTIVE'
WHERE @review_manager IS NOT NULL
ON DUPLICATE KEY UPDATE id = caregivers.id;

INSERT INTO elders (id, managed_by_manager_id, full_name, date_of_birth, gender, home_address)
SELECT @review_elder, @review_manager, 'Người cao tuổi demo đánh giá',
    '1950-01-01', 'MALE', 'Địa chỉ demo, TP. Hồ Chí Minh'
FROM guardian
WHERE id = @review_family AND phone = '0900000050' AND @review_manager IS NOT NULL
ON DUPLICATE KEY UPDATE id = elders.id;

INSERT INTO elder_guardians (elder_id, family_member_id, relationship_with_elder, is_primary)
SELECT elder.id, family.id, 'Con', TRUE
FROM elders elder
JOIN guardian family ON family.id = @review_family AND family.phone = '0900000050'
WHERE elder.id = @review_elder AND elder.managed_by_manager_id = @review_manager
ON DUPLICATE KEY UPDATE elder_id = elder_guardians.elder_id;

INSERT INTO service_requests (
    id, elder_id, family_member_id, manager_id, caregiver_id, service_name, requested_time,
    scheduled_end, service_address, booked_price_vnd, paid_at, booking_confirmed_at,
    assigned_at, status, matching_state, checked_in_at, check_in_category, late_check_in_reason, checked_out_at,
    check_out_category, care_progress, care_report, review_json
)
SELECT demo.id, elder.id, link.family_member_id, elder.managed_by_manager_id, caregiver.id,
    demo.service_name, demo.starts_at, demo.starts_at + INTERVAL 1 HOUR, elder.home_address,
    150000, demo.starts_at - INTERVAL 2 HOUR, demo.starts_at - INTERVAL 2 HOUR,
    demo.starts_at - INTERVAL 1 HOUR, 'COMPLETED', 'CONFIRMED',
    TIMESTAMPADD(MINUTE, IF(demo.late_reason IS NULL, 0, 25), demo.starts_at),
    IF(demo.late_reason IS NULL, 'ON_TIME', 'LATE'),
    demo.late_reason, demo.starts_at + INTERVAL 1 HOUR, 'ON_TIME',
    'Đã hoàn thành các hoạt động chăm sóc theo kế hoạch.',
    JSON_OBJECT(
        'physical', 'STABLE',
        'mental', 'NORMAL',
        'summary', 'Đã hoàn thành các hoạt động chăm sóc theo kế hoạch.',
        'incident', CAST('false' AS JSON)
    ),
    JSON_OBJECT(
        'stars', demo.stars,
        'comment', demo.comment_text,
        'reviewedAt', DATE_FORMAT(demo.starts_at + INTERVAL 90 MINUTE, '%Y-%m-%dT%H:%i:%s')
    )
FROM elders elder
JOIN elder_guardians link ON link.elder_id = elder.id AND link.family_member_id = @review_family
JOIN caregivers caregiver ON caregiver.id = @review_caregiver AND caregiver.phone = '0900000150'
CROSS JOIN (
    SELECT '50000000-0000-0000-0002-000000000001' AS id,
        'Hỗ trợ sinh hoạt (demo)' AS service_name, @review_now - INTERVAL 1 DAY AS starts_at,
        5 AS stars, 'Hộ lý đến đúng giờ, chăm sóc chu đáo và cập nhật tình hình đầy đủ.' AS comment_text,
        NULL AS late_reason
    UNION ALL
    SELECT '50000000-0000-0000-0002-000000000002',
        'Hỗ trợ bữa ăn (demo)', @review_now - INTERVAL 2 DAY,
        4, 'Hỗ trợ bữa ăn tốt. Gia đình mong được báo sớm hơn khi thay đổi lịch.', NULL
    UNION ALL
    SELECT '50000000-0000-0000-0002-000000000003',
        'Trò chuyện cùng người cao tuổi (demo)', @review_now - INTERVAL 3 DAY,
        5, NULL, NULL
    UNION ALL
    SELECT '50000000-0000-0000-0002-000000000004',
        'Hỗ trợ đi lại (demo)', @review_now - INTERVAL 3 HOUR,
        1, 'Hộ lý đến muộn 25 phút và gia đình không nhận được thông báo.',
        'Kẹt xe trên đường đến địa chỉ chăm sóc.'
    UNION ALL
    SELECT '50000000-0000-0000-0002-000000000005',
        'Hỗ trợ dùng bữa tối (demo)', @review_now - INTERVAL 4 HOUR,
        2, 'Gia đình chưa nhận được cập nhật về lượng thức ăn người cao tuổi đã dùng.', NULL
) demo
WHERE elder.id = @review_elder AND elder.managed_by_manager_id = @review_manager
ON DUPLICATE KEY UPDATE id = service_requests.id;

COMMIT;

SELECT @review_manager_phone AS manager_phone,
    CASE WHEN @review_manager IS NULL THEN 'Không tìm thấy Manager đang hoạt động'
         ELSE 'Đã tìm thấy Manager đang hoạt động' END AS manager_status,
    COUNT(*) AS visible_demo_reviews,
    COUNT(CASE WHEN CAST(JSON_EXTRACT(booking.review_json, '$.stars') AS DOUBLE) IN (1, 2) THEN 1 END)
        AS needs_review_count
FROM service_requests booking
JOIN elders elder ON elder.id = booking.elder_id AND elder.managed_by_manager_id = @review_manager
WHERE booking.manager_id = @review_manager AND booking.elder_id = @review_elder
  AND booking.caregiver_id = @review_caregiver AND booking.review_json IS NOT NULL
  AND booking.id IN (
      '50000000-0000-0000-0002-000000000001',
      '50000000-0000-0000-0002-000000000002',
      '50000000-0000-0000-0002-000000000003',
      '50000000-0000-0000-0002-000000000004',
      '50000000-0000-0000-0002-000000000005'
  );
