-- =============================================================================
-- Migration V6: Dashboard Họp ca & Bàn giao ca cho Staff (shift_handovers)
-- =============================================================================

CREATE TABLE IF NOT EXISTS shift_handovers (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    shift_id CHAR(36) NULL,
    shift_date DATE NOT NULL,
    work_shift VARCHAR(20) NOT NULL,
    handed_over_by_staff_id CHAR(36) NOT NULL,
    received_by_staff_id CHAR(36) NULL,
    handover_status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    open_alerts_snapshot INT NOT NULL DEFAULT 0,
    dispatched_115_snapshot INT NOT NULL DEFAULT 0,
    summary_note TEXT NOT NULL,
    urgent_cases_note TEXT NULL,
    device_issues_note TEXT NULL,
    checklist_json JSON NULL,
    receiver_note TEXT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    acknowledged_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_shift_handovers_date_shift (shift_date, work_shift),
    KEY idx_shift_handovers_from_staff (handed_over_by_staff_id),
    KEY idx_shift_handovers_status (handover_status),
    CONSTRAINT fk_shift_handovers_shift
        FOREIGN KEY (shift_id) REFERENCES monitoring_shifts(id) ON DELETE SET NULL,
    CONSTRAINT fk_shift_handovers_from_staff
        FOREIGN KEY (handed_over_by_staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT fk_shift_handovers_to_staff
        FOREIGN KEY (received_by_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    CONSTRAINT chk_shift_handovers_work_shift
        CHECK (work_shift IN ('MORNING', 'AFTERNOON', 'NIGHT')),
    CONSTRAINT chk_shift_handovers_status
        CHECK (handover_status IN ('SUBMITTED', 'ACKNOWLEDGED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
