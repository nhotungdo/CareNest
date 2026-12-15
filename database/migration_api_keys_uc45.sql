USE elder_care_db;

ALTER TABLE api_keys
    ADD COLUMN IF NOT EXISTS provider VARCHAR(40) NOT NULL DEFAULT 'CUSTOM' AFTER name,
    ADD COLUMN IF NOT EXISTS secret_ciphertext TEXT NULL AFTER key_hash,
    ADD COLUMN IF NOT EXISTS last_test_status VARCHAR(30) NULL AFTER status,
    ADD COLUMN IF NOT EXISTS last_test_message VARCHAR(255) NULL AFTER last_test_status,
    ADD COLUMN IF NOT EXISTS last_tested_at DATETIME NULL AFTER last_test_message;

CREATE INDEX idx_api_keys_provider_status ON api_keys (provider, status);
