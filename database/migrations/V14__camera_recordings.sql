-- Migration: Bảng lưu metadata các đoạn video tự động ghi hình từ Camera (UC-10 / UC-11)
CREATE TABLE IF NOT EXISTS camera_recordings (
    id CHAR(36) NOT NULL PRIMARY KEY,
    camera_id CHAR(36) NULL,
    elder_id CHAR(36) NULL,
    serial_number VARCHAR(80) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    mime_type VARCHAR(80) NOT NULL DEFAULT 'video/webm',
    duration_seconds INT NOT NULL DEFAULT 15,
    size_bytes BIGINT NOT NULL DEFAULT 0,
    trigger_type VARCHAR(20) NOT NULL DEFAULT 'AUTO',
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_cam_rec_serial_time (serial_number, recorded_at DESC),
    INDEX idx_cam_rec_elder_time (elder_id, recorded_at DESC)
);
