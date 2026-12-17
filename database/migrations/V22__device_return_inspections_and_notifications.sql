-- ============================================================================
-- CareNest MySQL Migration V22
-- Add device_return_inspections & user_notifications (from Hiep branch)
-- while keeping total schema strictly <= 30 tables (28 + 2 = 30 tables).
-- package_cancel_requests is stored inside admin_operations
-- (record_type = 'PACKAGE_CANCEL_REQUEST') so no 31st table is created.
-- ============================================================================

CREATE TABLE IF NOT EXISTS device_return_inspections (
    id CHAR(36) NOT NULL PRIMARY KEY,
    request_code VARCHAR(40) NOT NULL UNIQUE,
    elder_id CHAR(36) NOT NULL,
    elder_name VARCHAR(120) NULL,
    family_member_id CHAR(36) NULL,
    package_code VARCHAR(40) NOT NULL DEFAULT 'TRIAL_3M',
    package_name VARCHAR(200) NULL,
    device_price_vnd BIGINT NOT NULL DEFAULT 6000000,
    expected_camera_count INT NOT NULL DEFAULT 0,
    expected_watch_count INT NOT NULL DEFAULT 0,
    expected_total_devices INT NOT NULL DEFAULT 0,
    received_camera_count INT NOT NULL DEFAULT 0,
    received_watch_count INT NOT NULL DEFAULT 0,
    quantity_complete BOOLEAN NOT NULL DEFAULT FALSE,
    returned_serials TEXT NULL,
    return_reason VARCHAR(40) NOT NULL DEFAULT 'END_OF_CYCLE',
    months_used INT NOT NULL DEFAULT 3,
    condition_grade VARCHAR(10) NOT NULL DEFAULT 'A',
    missing_accessories INT NOT NULL DEFAULT 0,
    remaining_rate_percent DOUBLE NOT NULL DEFAULT 70.0,
    base_remaining_vnd BIGINT NOT NULL DEFAULT 0,
    depreciation_vnd BIGINT NOT NULL DEFAULT 0,
    damage_deduction_percent INT NOT NULL DEFAULT 0,
    damage_deduction_vnd BIGINT NOT NULL DEFAULT 0,
    accessory_deduction_vnd BIGINT NOT NULL DEFAULT 0,
    net_refund_vnd BIGINT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING_INSPECTION',
    inspection_note VARCHAR(500) NULL,
    financial_transaction_id CHAR(36) NULL,
    inspected_by VARCHAR(120) NULL,
    inspected_at DATETIME NULL,
    refunded_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY ix_ret_insp_elder (elder_id, created_at),
    KEY ix_ret_insp_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS user_notifications (
    id CHAR(36) NOT NULL PRIMARY KEY,
    family_member_id CHAR(36) NULL,
    elder_id CHAR(36) NULL,
    category VARCHAR(32) NOT NULL DEFAULT 'PAYMENT',
    title VARCHAR(200) NOT NULL,
    body VARCHAR(600) NOT NULL,
    reference_code VARCHAR(40) NULL,
    amount_vnd BIGINT NOT NULL DEFAULT 0,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY ix_usr_notif_family (family_member_id, created_at),
    KEY ix_usr_notif_elder (elder_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- If a local DB already created package_cancel_requests, migrate its rows into admin_operations and drop it
DROP PROCEDURE IF EXISTS sp_v22_migrate_cancel_requests;
DELIMITER //
CREATE PROCEDURE sp_v22_migrate_cancel_requests()
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'package_cancel_requests'
    ) THEN
        INSERT IGNORE INTO admin_operations (
            id, record_type, title, status, actor_id, actor_role, payload_json, created_at, updated_at
        )
        SELECT id, 'PACKAGE_CANCEL_REQUEST', request_code, status, elder_id, 'ELDER',
            JSON_OBJECT(
                'requestCode', request_code,
                'elderId', elder_id,
                'elderName', elder_name,
                'familyMemberId', family_member_id,
                'contactPhone', contact_phone,
                'packageCode', package_code,
                'packageName', package_name,
                'deviceSerials', device_serials,
                'customerReason', customer_reason,
                'staffNote', staff_note,
                'handledBy', handled_by,
                'handledAt', IF(handled_at IS NULL, NULL, DATE_FORMAT(handled_at, '%Y-%m-%dT%H:%i:%s'))
            ),
            created_at, COALESCE(handled_at, created_at)
        FROM package_cancel_requests;
        DROP TABLE IF EXISTS package_cancel_requests;
    END IF;
END //
DELIMITER ;

CALL sp_v22_migrate_cancel_requests();
DROP PROCEDURE IF EXISTS sp_v22_migrate_cancel_requests;
