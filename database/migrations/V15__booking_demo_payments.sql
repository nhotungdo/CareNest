CREATE TABLE booking_payment_attempts (
    id CHAR(36) NOT NULL PRIMARY KEY,
    request_id CHAR(36) NOT NULL,
    amount_vnd BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6) NULL,
    KEY ix_booking_payment_latest (request_id, created_at, id),
    CONSTRAINT fk_booking_payment_request FOREIGN KEY (request_id) REFERENCES service_requests(id),
    CHECK (amount_vnd > 0),
    CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'EXPIRED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
