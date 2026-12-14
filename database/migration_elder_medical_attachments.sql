USE elder_care_db;

CREATE TABLE IF NOT EXISTS elder_medical_attachments (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    storage_object_key VARCHAR(255) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL DEFAULT 0,
    uploaded_by_id CHAR(36) NULL,
    uploaded_by_role VARCHAR(30) NULL,
    uploaded_by_name VARCHAR(120) NULL,
    uploaded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_elder_medical_att_key (storage_object_key),
    KEY idx_elder_medical_att_elder (elder_id, uploaded_at DESC),
    CONSTRAINT fk_elder_medical_att_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
