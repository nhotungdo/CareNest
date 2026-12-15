ALTER TABLE service_requests
    DROP CHECK chk_service_requests_status,
    ADD CONSTRAINT chk_service_requests_status CHECK (status IN (
        'DRAFT_WAITING_FAMILY', 'FAMILY_APPROVED', 'FAMILY_REJECTED', 'ASSIGNED',
        'IN_PROGRESS', 'COMPLETED', 'CANCELLED', 'NOT_PERFORMED'));

CREATE TABLE caregiver_job_reviews (
    booking_id CHAR(36) NOT NULL,
    stars TINYINT NOT NULL,
    comment VARCHAR(500) NULL,
    reviewed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (booking_id),
    CONSTRAINT fk_job_review_booking FOREIGN KEY (booking_id) REFERENCES service_requests(id) ON DELETE CASCADE,
    CONSTRAINT chk_job_review_stars CHECK (stars BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
