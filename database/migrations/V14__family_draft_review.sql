ALTER TABLE service_requests
    ADD COLUMN draft_version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN family_decided_at DATETIME NULL,
    ADD COLUMN family_rejection_reason VARCHAR(500) NULL,
    ADD COLUMN watch_rejection_seen_at DATETIME NULL;
