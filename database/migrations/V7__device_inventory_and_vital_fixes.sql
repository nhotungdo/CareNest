-- =============================================================================
-- V7: Kho thiết bị (20 Camera + 20 Smartwatch) & Cấp phát gói tự động (UC-08)
--     + Giữ lịch sử vital_records khi gỡ/thay Smartwatch (ON DELETE SET NULL)
-- =============================================================================

USE elder_care_db;

CREATE TABLE IF NOT EXISTS device_inventory (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    device_type VARCHAR(20) NOT NULL,
    serial_number VARCHAR(80) NOT NULL,
    model_name VARCHAR(80) NOT NULL DEFAULT 'CareNest Standard',
    inventory_status VARCHAR(20) NOT NULL DEFAULT 'IN_STOCK',
    assigned_elder_id CHAR(36) NULL,
    assigned_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_device_inventory_serial (serial_number),
    KEY idx_device_inventory_type_status (device_type, inventory_status),
    CONSTRAINT fk_device_inventory_elder
        FOREIGN KEY (assigned_elder_id) REFERENCES elders(id) ON DELETE SET NULL,
    CONSTRAINT chk_device_inventory_type CHECK (device_type IN ('CAMERA', 'SMARTWATCH')),
    CONSTRAINT chk_device_inventory_status CHECK (inventory_status IN ('IN_STOCK', 'ASSIGNED', 'MAINTENANCE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Đổi vital_records.smartwatch_id sang ON DELETE SET NULL để không mất lịch sử khi thay đồng hồ
ALTER TABLE vital_records
    DROP FOREIGN KEY fk_vital_records_watch;

ALTER TABLE vital_records
    MODIFY COLUMN smartwatch_id CHAR(36) NULL,
    ADD CONSTRAINT fk_vital_records_watch
        FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL;

-- Seed 20 Camera AI sẵn sàng trong kho (CAM-AI-001 -> CAM-AI-020)
INSERT INTO device_inventory (id, device_type, serial_number, model_name, inventory_status)
VALUES
    (UUID(), 'CAMERA', 'CAM-AI-001', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-002', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-003', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-004', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-005', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-006', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-007', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-008', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-009', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-010', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-011', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-012', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-013', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-014', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-015', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-016', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-017', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-018', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-019', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-020', 'CareNest Cam Pro 2K', 'IN_STOCK')
ON DUPLICATE KEY UPDATE model_name = VALUES(model_name);

-- Seed 20 Smartwatch AI sẵn sàng trong kho (WATCH-AI-001 -> WATCH-AI-020)
INSERT INTO device_inventory (id, device_type, serial_number, model_name, inventory_status)
VALUES
    (UUID(), 'SMARTWATCH', 'WATCH-AI-001', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-002', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-003', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-004', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-005', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-006', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-007', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-008', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-009', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-010', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-011', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-012', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-013', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-014', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-015', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-016', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-017', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-018', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-019', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-020', 'CareNest Watch S2', 'IN_STOCK')
ON DUPLICATE KEY UPDATE model_name = VALUES(model_name);
