-- =============================================================================
-- Dọn dẹp dữ liệu Camera AI khỏi database đang chạy (Scope: Smartwatch AI only)
-- Chạy an toàn trên elder_care_db (MySQL 8.0) mà không làm hỏng cảnh báo / giao dịch cũ
-- =============================================================================
USE elder_care_db;

SET SQL_SAFE_UPDATES = 0;

-- 1. Gỡ khóa ngoại camera_id trên emergency_alerts (an toàn khi chạy lại nhiều lần) và xóa hẳn 2 bảng camera
SET @fk_name := (
    SELECT CONSTRAINT_NAME
    FROM information_schema.KEY_COLUMN_USAGE
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'emergency_alerts'
      AND COLUMN_NAME = 'camera_id'
      AND REFERENCED_TABLE_NAME = 'cameras'
    LIMIT 1
);
SET @sql_drop_fk := IF(@fk_name IS NOT NULL,
    CONCAT('ALTER TABLE emergency_alerts DROP FOREIGN KEY `', @fk_name, '`'),
    'SELECT 1');
PREPARE stmt_fk FROM @sql_drop_fk;
EXECUTE stmt_fk;
DEALLOCATE PREPARE stmt_fk;

SET @col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'emergency_alerts'
      AND COLUMN_NAME = 'camera_id'
);
SET @sql_drop_col := IF(@col_exists > 0,
    'ALTER TABLE emergency_alerts DROP COLUMN camera_id',
    'SELECT 1');
PREPARE stmt_col FROM @sql_drop_col;
EXECUTE stmt_col;
DEALLOCATE PREPARE stmt_col;

DROP TABLE IF EXISTS camera_recordings;
DROP TABLE IF EXISTS cameras;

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

-- 5. Cập nhật mô tả trạm trực & kỹ năng Staff (bỏ Giám sát Camera AI)
SET NAMES utf8mb4;

UPDATE staffs
SET monitoring_zone = 'Trung tâm Giám sát Smartwatch AI'
WHERE monitoring_zone LIKE '%Camera%' OR monitoring_zone LIKE '%Smartwatch%';

UPDATE staffs
SET emergency_skills = TRIM(BOTH ', ' FROM REPLACE(REPLACE(emergency_skills, 'Giám sát Camera AI, ', ''), 'Giám sát Camera AI', ''))
WHERE emergency_skills LIKE '%Camera%';

SET SQL_SAFE_UPDATES = 1;
