-- V5: Iteration 2 (Tùng) — Mẫu câu hỏi xác minh (UC-38), Xác minh giọng nói 1 lần (UC-17),
-- Nhật ký điều phối cấp cứu 115 & liên hệ Guardian (UC-18), Báo động giả & Đóng sự cố (UC-19).

-- 1. Bảng verification_question_templates (UC-38)
CREATE TABLE IF NOT EXISTS verification_question_templates (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    trigger_source VARCHAR(40) NOT NULL,
    title VARCHAR(150) NOT NULL,
    questions_json JSON NOT NULL,
    sort_order INT NOT NULL DEFAULT 1,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_manager_id CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_vqt_source_order (trigger_source, sort_order),
    CONSTRAINT fk_vqt_manager
        FOREIGN KEY (created_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT chk_vqt_source
        CHECK (trigger_source IN ('CAMERA_STROKE', 'WATCH_VITAL_VIOLATION', 'WATCH_SOS', 'NO_RESPONSE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Bảng emergency_dispatch_logs (UC-18)
CREATE TABLE IF NOT EXISTS emergency_dispatch_logs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    alert_id CHAR(36) NOT NULL,
    problem_solving_id CHAR(36) NULL,
    staff_id CHAR(36) NOT NULL,
    dispatch_hotline VARCHAR(30) NOT NULL DEFAULT '115',
    dispatch_unit VARCHAR(120) NULL,
    elder_address_snapshot TEXT NULL,
    symptoms_note TEXT NULL,
    guardian_name VARCHAR(120) NULL,
    guardian_phone VARCHAR(20) NULL,
    guardian_notified BOOLEAN NOT NULL DEFAULT FALSE,
    dispatch_status VARCHAR(30) NOT NULL DEFAULT 'DISPATCHED',
    dispatched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_dispatch_alert_time (alert_id, dispatched_at DESC),
    KEY idx_dispatch_staff (staff_id),
    CONSTRAINT fk_dispatch_alert
        FOREIGN KEY (alert_id) REFERENCES emergency_alerts(id) ON DELETE CASCADE,
    CONSTRAINT fk_dispatch_ps
        FOREIGN KEY (problem_solving_id) REFERENCES problem_solvings(id) ON DELETE SET NULL,
    CONSTRAINT fk_dispatch_staff
        FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT chk_dispatch_status
        CHECK (dispatch_status IN ('DISPATCHED', 'ARRIVED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Mở rộng problem_solvings phục vụ UC-17 (xác minh 1x) & UC-19 (lý do báo động giả & đo lại)
ALTER TABLE problem_solvings
    ADD COLUMN verification_status VARCHAR(30) NULL AFTER elder_confirm_reply,
    ADD COLUMN verification_sent_at DATETIME NULL AFTER verification_status,
    ADD COLUMN verification_replied_at DATETIME NULL AFTER verification_sent_at,
    ADD COLUMN false_alarm_reason VARCHAR(60) NULL AFTER resolution_note,
    ADD COLUMN remeasure_requested BOOLEAN NOT NULL DEFAULT FALSE AFTER false_alarm_reason;

-- 4. Dữ liệu mẫu 4 bộ câu hỏi xác minh chuẩn tiếng Việt (UC-38)
INSERT INTO verification_question_templates (id, trigger_source, title, questions_json, sort_order, is_active, created_by_manager_id)
VALUES
    ('f1000000-0000-0000-0000-000000000001', 'WATCH_SOS', 'Xác minh nhanh nút SOS khẩn cấp',
     JSON_ARRAY('Bác ơi, trạm trực CareNest nhận được tín hiệu SOS. Bác có đang tỉnh táo không?', 'Bác có bị ngã, đau ngực hay cần gọi cấp cứu 115 ngay không?'),
     1, TRUE, 'c0000000-0000-0000-0000-000000000001'),
    ('f1000000-0000-0000-0000-000000000002', 'CAMERA_STROKE', 'Xác minh dấu hiệu đột quỵ / té ngã từ Camera AI',
     JSON_ARRAY('Bác ơi, Camera phát hiện bác vừa ngã hoặc bất động. Bác có nghe rõ cháu nói không?', 'Bác có cử động được tay chân và thở bình thường không?'),
     1, TRUE, 'c0000000-0000-0000-0000-000000000001'),
    ('f1000000-0000-0000-0000-000000000003', 'WATCH_VITAL_VIOLATION', 'Xác minh chỉ số nhịp tim / SpO2 vượt ngưỡng',
     JSON_ARRAY('Bác ơi, đồng hồ báo nhịp tim hoặc SpO2 đang bất thường. Bác có thấy chóng mặt hay khó thở không?', 'Đồng hồ có đang đeo lỏng cổ tay không, bác thử ngồi nghỉ và đo lại nhé?'),
     1, TRUE, 'c0000000-0000-0000-0000-000000000001'),
    ('f1000000-0000-0000-0000-000000000004', 'NO_RESPONSE', 'Xác minh lại 1 lần khi không phản hồi Camera Check',
     JSON_ARRAY('Bác ơi, cháu gọi từ trung tâm CareNest, bác có nghe thấy tiếng từ đồng hồ không?', 'Nếu bác vẫn ổn, bác bấm nút TÔI ỔN màu xanh trên mặt đồng hồ giúp cháu nhé.'),
     1, TRUE, 'c0000000-0000-0000-0000-000000000001')
ON DUPLICATE KEY UPDATE title = VALUES(title);
