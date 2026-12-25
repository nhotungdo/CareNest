-- V18: Mở rộng kết luận sự cố (SAFE_CONFIRMED, DANGEROUS_CONFIRMED) và thêm chấm công Check-in / Check-out cho Staff

ALTER TABLE problem_solvings
    DROP CHECK chk_problem_solvings_action,
    ADD CONSTRAINT chk_problem_solvings_action CHECK (action_taken IN (
        'VERIFYING',
        'SAFE_CONFIRMED',
        'FALSE_ALARM',
        'DISPATCH_AMBULANCE',
        'FIRST_AID_GUIDE',
        'DANGEROUS_CONFIRMED'
    ));

ALTER TABLE monitoring_shifts
    ADD COLUMN check_in_at DATETIME NULL AFTER note,
    ADD COLUMN check_out_at DATETIME NULL AFTER check_in_at;

CREATE TABLE IF NOT EXISTS staff_attendance_logs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    staff_id CHAR(36) NOT NULL,
    shift_id CHAR(36) NULL,
    work_date DATE NOT NULL,
    work_shift VARCHAR(20) NULL,
    check_in_at DATETIME NOT NULL,
    check_out_at DATETIME NULL,
    attendance_status VARCHAR(20) NOT NULL DEFAULT 'CHECKED_IN',
    check_in_source VARCHAR(20) NOT NULL DEFAULT 'LOGIN',
    check_out_source VARCHAR(20) NULL,
    note VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_staff_attendance_staff_date (staff_id, work_date),
    KEY idx_staff_attendance_date_status (work_date, attendance_status),
    KEY idx_staff_attendance_shift (shift_id),
    CONSTRAINT fk_staff_attendance_staff FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_attendance_shift FOREIGN KEY (shift_id) REFERENCES monitoring_shifts(id) ON DELETE SET NULL,
    CONSTRAINT chk_staff_attendance_status CHECK (attendance_status IN ('CHECKED_IN', 'CHECKED_OUT')),
    CONSTRAINT chk_staff_attendance_in_source CHECK (check_in_source IN ('LOGIN', 'MANUAL')),
    CONSTRAINT chk_staff_attendance_out_source CHECK (check_out_source IS NULL OR check_out_source IN ('LOGOUT', 'MANUAL', 'FORGOT_CHECKOUT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
