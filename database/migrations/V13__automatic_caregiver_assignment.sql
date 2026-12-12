ALTER TABLE caregivers ADD COLUMN registration_work_address VARCHAR(255) NULL;

-- The existing work area is the only available registration address for legacy profiles.
SET @v13_safe_updates = @@SESSION.SQL_SAFE_UPDATES;
SET SESSION SQL_SAFE_UPDATES = 0;
UPDATE caregivers
SET registration_work_address = preferred_work_area
WHERE submitted_at IS NOT NULL AND preferred_work_area IS NOT NULL;
SET SESSION SQL_SAFE_UPDATES = @v13_safe_updates;

ALTER TABLE service_requests
    ADD COLUMN service_address TEXT NULL,
    ADD COLUMN matching_state VARCHAR(24) NOT NULL DEFAULT 'NOT_STARTED',
    ADD COLUMN matching_round INT NOT NULL DEFAULT 0,
    ADD COLUMN matching_failures INT NOT NULL DEFAULT 0,
    ADD COLUMN matching_reason VARCHAR(100) NULL,
    ADD INDEX ix_request_matching (matching_state, status, requested_time);

CREATE TABLE matching_locations (
    address_key VARCHAR(500) NOT NULL PRIMARY KEY,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    approximate BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (latitude BETWEEN -90 AND 90),
    CHECK (longitude BETWEEN -180 AND 180)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE assignment_offers (
    id CHAR(36) NOT NULL PRIMARY KEY,
    request_id CHAR(36) NOT NULL,
    caregiver_id CHAR(36) NOT NULL,
    round INT NOT NULL,
    state VARCHAR(20) NOT NULL,
    offered_at DATETIME NOT NULL,
    expires_at DATETIME NOT NULL,
    responded_at DATETIME NULL,
    preference_points INT NOT NULL,
    specialty_points INT NOT NULL,
    experience_points INT NOT NULL,
    distance_points DOUBLE NOT NULL,
    distance_km DOUBLE NULL,
    estimated_distance BOOLEAN NOT NULL,
    UNIQUE KEY uq_offer_round_caregiver (request_id, round, caregiver_id),
    KEY ix_offer_expiry (state, expires_at),
    KEY ix_offer_inbox (caregiver_id, state, expires_at),
    CONSTRAINT fk_offer_request FOREIGN KEY (request_id) REFERENCES service_requests(id),
    CONSTRAINT fk_offer_caregiver FOREIGN KEY (caregiver_id) REFERENCES caregivers(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
