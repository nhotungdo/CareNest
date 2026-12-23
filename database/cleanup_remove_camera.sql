-- =============================================================================
-- Dọn dẹp dữ liệu Camera AI khỏi database đang chạy (Scope: Smartwatch AI only)
-- Chạy an toàn trên elder_care_db (MySQL 8.0) mà không làm hỏng cảnh báo / giao dịch cũ
-- =============================================================================
USE elder_care_db;

SET SQL_SAFE_UPDATES = 0;

-- 1. Ngắt liên kết camera_id trên các cảnh báo cũ (nếu có) trước khi xóa bảng cameras
UPDATE emergency_alerts
SET camera_id = NULL
WHERE camera_id IS NOT NULL;

-- 2. Xóa toàn bộ bản ghi video camera và danh sách camera đang gắn cho người cao tuổi
DELETE FROM camera_recordings;
DELETE FROM cameras;

-- 3. Xóa toàn bộ Camera AI (CAM-AI-*) khỏi kho thiết bị device_inventory
DELETE FROM device_inventory
WHERE device_type = 'CAMERA';

-- 4. Dọn serial Camera cũ trong phiếu kiểm tra hoàn trả & yêu cầu hủy gói
DELETE FROM device_return_inspections
WHERE expected_watch_count = 0
  AND returned_serials LIKE '%CAM-%';

UPDATE device_return_inspections
SET expected_camera_count = 0,
    received_camera_count = 0,
    expected_total_devices = expected_watch_count,
    quantity_complete = (received_watch_count >= expected_watch_count),
    returned_serials = TRIM(BOTH ', ' FROM REGEXP_REPLACE(COALESCE(returned_serials, ''), '(,?\\s*CAM-[A-Z0-9-]+)', ''));

UPDATE admin_operations
SET payload_json = JSON_SET(
        payload_json,
        '$.deviceSerials',
        TRIM(BOTH ', ' FROM REGEXP_REPLACE(COALESCE(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.deviceSerials')), ''), '(,?\\s*CAM-[A-Z0-9-]+)', ''))
    )
WHERE record_type = 'PACKAGE_CANCEL_REQUEST'
  AND JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.deviceSerials')) LIKE '%CAM-%';

DELETE FROM admin_operations
WHERE record_type = 'AUDIT_LOG'
  AND status = '204'
  AND JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.action')) = 'CAMERA_STREAMS_POST';

-- 5. Cập nhật mô tả trạm trực Staff nếu còn chữ Camera
UPDATE staffs
SET monitoring_zone = 'Trung tâm Giám sát Smartwatch AI'
WHERE monitoring_zone LIKE '%Camera%';

UPDATE staffs
SET emergency_skills = REPLACE(emergency_skills, 'Giám sát Camera AI', 'Giám sát Smartwatch AI')
WHERE emergency_skills LIKE '%Camera%';

SET SQL_SAFE_UPDATES = 1;
