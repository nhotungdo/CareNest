ALTER TABLE caregivers
    MODIFY COLUMN submitted_at DATETIME(6) NULL,
    ADD COLUMN reviewed_at DATETIME(6) NULL,
    ADD COLUMN rejection_reason VARCHAR(1000) NULL;
