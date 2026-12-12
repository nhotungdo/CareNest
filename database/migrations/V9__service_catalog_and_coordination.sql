CREATE TABLE IF NOT EXISTS service_catalog (
    id CHAR(36) NOT NULL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    duration_minutes INT NOT NULL,
    price_vnd BIGINT NOT NULL,
    required_skill VARCHAR(120) NOT NULL,
    preferred_job VARCHAR(30) NULL,
    active BOOLEAN NOT NULL,
    CONSTRAINT ck_catalog_duration CHECK (duration_minutes BETWEEN 1 AND 1440),
    CONSTRAINT ck_catalog_price CHECK (price_vnd >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE service_requests
    ADD COLUMN catalog_service_id CHAR(36) NULL,
    ADD COLUMN scheduled_end DATETIME NULL,
    ADD COLUMN booked_price_vnd BIGINT NULL,
    ADD COLUMN paid_at DATETIME NULL,
    ADD COLUMN assigned_at DATETIME NULL,
    ADD INDEX ix_service_request_caregiver_schedule (caregiver_id, status, requested_time),
    ADD CONSTRAINT fk_service_request_catalog FOREIGN KEY (catalog_service_id) REFERENCES service_catalog (id);
