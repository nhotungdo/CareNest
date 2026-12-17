-- V19: Chuẩn hóa luồng Bước 1 (Phân công hộ giám sát cho Staff) -> Bước 2 (Lên lịch trực ca)

CREATE TABLE IF NOT EXISTS staff_elder_assignments (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    staff_id CHAR(36) NOT NULL,
    elder_id CHAR(36) NOT NULL,
    assigned_by_manager_id CHAR(36) NULL,
    assigned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    note VARCHAR(255) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_staff_elder_assignment (staff_id, elder_id),
    KEY idx_staff_elder_assignments_elder (elder_id),
    CONSTRAINT fk_staff_elder_assignment_staff FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_elder_assignment_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_elder_assignment_manager FOREIGN KEY (assigned_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Seed dữ liệu hiện có từ cột elders.assigned_staff_id
INSERT IGNORE INTO staff_elder_assignments (id, staff_id, elder_id, assigned_at, note)
SELECT UUID(), e.assigned_staff_id, e.id, CURRENT_TIMESTAMP, 'Đồng bộ từ assigned_staff_id'
FROM elders e
WHERE e.assigned_staff_id IS NOT NULL;

-- Seed thêm từ các ca trực ACTIVE/SCHEDULED hiện có để không làm gián đoạn lịch trực đang chạy
INSERT IGNORE INTO staff_elder_assignments (id, staff_id, elder_id, assigned_at, note)
SELECT UUID(), ms.staff_id, mse.elder_id, CURRENT_TIMESTAMP, 'Đồng bộ từ lịch ca trực hiện có'
FROM monitoring_shifts ms
JOIN monitoring_shift_elders mse ON mse.shift_id = ms.id
WHERE ms.shift_status IN ('ACTIVE', 'SCHEDULED');
