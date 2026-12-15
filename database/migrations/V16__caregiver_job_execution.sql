ALTER TABLE service_requests
    DROP CHECK chk_service_requests_status,
    ADD COLUMN checked_in_at DATETIME(6) NULL,
    ADD COLUMN check_in_category VARCHAR(12) NULL,
    ADD COLUMN late_check_in_reason VARCHAR(500) NULL,
    ADD COLUMN care_progress VARCHAR(1000) NULL,
    ADD COLUMN checked_out_at DATETIME(6) NULL,
    ADD COLUMN check_out_category VARCHAR(12) NULL,
    ADD COLUMN early_check_out_reason TEXT NULL,
    ADD COLUMN care_report JSON NULL,
    ADD CONSTRAINT chk_service_requests_status
        CHECK (status IN ('DRAFT_WAITING_FAMILY', 'FAMILY_APPROVED', 'FAMILY_REJECTED', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED'));
