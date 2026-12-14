USE elder_care_db;

CREATE TABLE IF NOT EXISTS api_keys (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    name VARCHAR(120) NOT NULL,
    key_prefix VARCHAR(24) NOT NULL,
    key_mask VARCHAR(40) NOT NULL,
    key_hash VARCHAR(128) NOT NULL,
    scope VARCHAR(60) NOT NULL DEFAULT 'ALL',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by_admin_id CHAR(36) NULL,
    last_used_at DATETIME NULL,
    revoked_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_api_keys_status (status),
    CONSTRAINT fk_api_keys_admin
        FOREIGN KEY (created_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_api_keys_status CHECK (status IN ('ACTIVE', 'REVOKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS system_audit_logs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    actor_id CHAR(36) NULL,
    actor_role VARCHAR(30) NULL,
    actor_name VARCHAR(120) NULL,
    action VARCHAR(80) NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    endpoint VARCHAR(255) NOT NULL,
    resource_type VARCHAR(60) NULL,
    resource_id VARCHAR(64) NULL,
    details TEXT NULL,
    ip_address VARCHAR(64) NULL,
    status_code INT NOT NULL DEFAULT 200,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_audit_logs_created_at (created_at DESC),
    KEY idx_audit_logs_actor_role (actor_role, created_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
