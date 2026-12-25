SET NAMES utf8mb4;

SET @sql_sr_pm := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE service_requests ADD COLUMN payment_method VARCHAR(20) NOT NULL DEFAULT ''PAY_NOW'' AFTER paid_at',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service_requests' AND COLUMN_NAME = 'payment_method'
);
PREPARE stmt_pm FROM @sql_sr_pm; EXECUTE stmt_pm; DEALLOCATE PREPARE stmt_pm;
