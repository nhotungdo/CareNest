-- Bảng lưu yêu cầu báo hỏng / lỗi / hỗ trợ thiết bị từ Người giám hộ gửi lên Admin
CREATE TABLE IF NOT EXISTS device_requests (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    family_member_id CHAR(36) NOT NULL,
    device_type VARCHAR(30) NOT NULL DEFAULT 'CAMERA',
    issue_summary VARCHAR(255) NULL,
    description TEXT NOT NULL,
    contact_phone VARCHAR(20) NULL,
    elder_address TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    handled_by_admin_id CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_device_requests_status_created (status, created_at DESC),
    KEY idx_device_requests_elder (elder_id),
    KEY idx_device_requests_family (family_member_id),
    CONSTRAINT fk_device_requests_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_device_requests_family
        FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE CASCADE,
    CONSTRAINT fk_device_requests_admin
        FOREIGN KEY (handled_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_device_requests_type CHECK (device_type IN ('CAMERA', 'SMARTWATCH', 'BOTH', 'OTHER')),
    CONSTRAINT chk_device_requests_status CHECK (status IN ('PENDING', 'RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
