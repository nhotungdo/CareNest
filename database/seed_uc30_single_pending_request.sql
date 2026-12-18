-- Mỗi lần chạy tạo một nháp để Người thân 0900000030 duyệt trong app.
-- Dùng tài khoản, hồ sơ người cao tuổi và danh mục dịch vụ đã có.
SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
SET @request_id = UUID();
SET @requested_time = TIMESTAMP(DATE(UTC_TIMESTAMP() + INTERVAL 7 HOUR) + INTERVAL 1 DAY, '09:00:00');

INSERT INTO service_requests
    (id, elder_id, family_member_id, manager_id, catalog_service_id,
     service_name, elder_voice_transcript, requested_time, service_address, status, draft_version)
SELECT @request_id, e.id, f.id, e.managed_by_manager_id, c.id,
    'UC30 - Dọn dẹp nhà cửa để duyệt',
    'Đặt lịch dọn nhà lúc 9 giờ sáng ngày mai giúp tôi.',
    @requested_time, e.home_address, 'DRAFT_WAITING_FAMILY', 1
FROM guardian f
JOIN elder_guardians g ON g.family_member_id = f.id
JOIN elders e ON e.id = g.elder_id
JOIN service_catalog c ON c.code = 'HOUSE_CLEANING' AND c.active = TRUE AND c.price_vnd > 0
WHERE f.phone = '0900000030'
ORDER BY g.is_primary DESC, e.id
LIMIT 1;

SELECT ROW_COUNT() AS inserted_requests;
SELECT id, service_name, status, requested_time
FROM service_requests
WHERE id = @request_id;
