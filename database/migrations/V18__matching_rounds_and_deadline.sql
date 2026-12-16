ALTER TABLE service_requests
    ADD COLUMN booking_confirmed_at DATETIME NULL,
    ADD COLUMN matching_stage INT NOT NULL DEFAULT 0,
    ADD COLUMN matching_next_at DATETIME NULL,
    ADD COLUMN matching_warning_due_at DATETIME NULL,
    ADD COLUMN matching_warned_at DATETIME NULL,
    ADD COLUMN matching_failed_at DATETIME NULL;
