CREATE TABLE IF NOT EXISTS caregiver_availability (
    id CHAR(36) NOT NULL PRIMARY KEY,
    caregiver_id CHAR(36) NOT NULL,
    starts_at DATETIME NOT NULL,
    ends_at DATETIME NOT NULL,
    INDEX ix_caregiver_availability_start (caregiver_id, starts_at),
    CONSTRAINT fk_caregiver_availability_owner FOREIGN KEY (caregiver_id)
        REFERENCES caregivers (id) ON DELETE CASCADE,
    CONSTRAINT ck_caregiver_availability_range CHECK (starts_at < ends_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
