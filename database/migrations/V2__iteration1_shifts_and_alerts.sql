-- =============================================================================
-- Incremental Migration V2 for elder_care_db (Iteration 1: UC-37, UC-15, UC-16)
-- Use this when upgrading an existing elder_care_db without dropping tables.
-- =============================================================================

USE elder_care_db;

CREATE TABLE IF NOT EXISTS monitoring_shifts (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    staff_id CHAR(36) NOT NULL,
    shift_date DATE NOT NULL,
    work_shift VARCHAR(20) NOT NULL DEFAULT 'AFTERNOON',
    shift_start TIME NOT NULL,
    shift_end TIME NOT NULL,
    shift_status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    note VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_monitoring_shifts_staff_date (staff_id, shift_date),
    KEY idx_monitoring_shifts_date_status (shift_date, shift_status),
    CONSTRAINT fk_monitoring_shifts_staff
        FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT chk_monitoring_shifts_work CHECK (work_shift IN ('MORNING', 'AFTERNOON', 'NIGHT')),
    CONSTRAINT chk_monitoring_shifts_status CHECK (shift_status IN ('SCHEDULED', 'ACTIVE', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS monitoring_shift_elders (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    shift_id CHAR(36) NOT NULL,
    elder_id CHAR(36) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shift_elder (shift_id, elder_id),
    KEY idx_shift_elders_elder (elder_id),
    CONSTRAINT fk_shift_elders_shift
        FOREIGN KEY (shift_id) REFERENCES monitoring_shifts(id) ON DELETE CASCADE,
    CONSTRAINT fk_shift_elders_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE emergency_alerts
    DROP CHECK chk_alerts_source,
    ADD COLUMN assigned_staff_id CHAR(36) NULL AFTER smartwatch_id,
    ADD COLUMN severity VARCHAR(20) NOT NULL DEFAULT 'CRITICAL' AFTER trigger_source,
    ADD COLUMN occurrence_count INT NOT NULL DEFAULT 1 AFTER alert_status,
    ADD COLUMN last_triggered_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER occurrence_count,
    ADD COLUMN is_simulated BOOLEAN NOT NULL DEFAULT FALSE AFTER last_triggered_at,
    ADD COLUMN description TEXT NULL AFTER is_simulated,
    ADD KEY idx_alerts_staff (assigned_staff_id, alert_status),
    ADD KEY idx_alerts_dedup (elder_id, trigger_source, alert_status, last_triggered_at),
    ADD CONSTRAINT fk_alerts_staff
        FOREIGN KEY (assigned_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    ADD CONSTRAINT chk_alerts_source
        CHECK (trigger_source IN ('CAMERA_STROKE', 'WATCH_VITAL_VIOLATION', 'WATCH_SOS', 'NO_RESPONSE')),
    ADD CONSTRAINT chk_alerts_severity
        CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL'));
