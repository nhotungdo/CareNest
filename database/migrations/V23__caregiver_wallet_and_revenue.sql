SET NAMES utf8mb4;

-- 1. caregivers.wallet_balance_vnd
SET @sql_cg := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE caregivers ADD COLUMN wallet_balance_vnd BIGINT NOT NULL DEFAULT 0',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'caregivers' AND COLUMN_NAME = 'wallet_balance_vnd'
);
PREPARE s1 FROM @sql_cg; EXECUTE s1; DEALLOCATE PREPARE s1;

-- 2. service_requests commission & payout columns
SET @sql_sr1 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE service_requests ADD COLUMN platform_fee_vnd BIGINT NULL AFTER booked_price_vnd',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service_requests' AND COLUMN_NAME = 'platform_fee_vnd'
);
PREPARE s2 FROM @sql_sr1; EXECUTE s2; DEALLOCATE PREPARE s2;

SET @sql_sr2 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE service_requests ADD COLUMN caregiver_payout_vnd BIGINT NULL AFTER platform_fee_vnd',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service_requests' AND COLUMN_NAME = 'caregiver_payout_vnd'
);
PREPARE s3 FROM @sql_sr2; EXECUTE s3; DEALLOCATE PREPARE s3;

SET @sql_sr3 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE service_requests ADD COLUMN payout_settled_at DATETIME NULL AFTER caregiver_payout_vnd',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'service_requests' AND COLUMN_NAME = 'payout_settled_at'
);
PREPARE s4 FROM @sql_sr3; EXECUTE s4; DEALLOCATE PREPARE s4;

-- 3. financial_transactions caregiver & commission split columns
SET @sql_ft1 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE financial_transactions ADD COLUMN caregiver_id CHAR(36) NULL AFTER elder_name',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'financial_transactions' AND COLUMN_NAME = 'caregiver_id'
);
PREPARE s5 FROM @sql_ft1; EXECUTE s5; DEALLOCATE PREPARE s5;

SET @sql_ft2 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE financial_transactions ADD COLUMN caregiver_name VARCHAR(120) NULL AFTER caregiver_id',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'financial_transactions' AND COLUMN_NAME = 'caregiver_name'
);
PREPARE s6 FROM @sql_ft2; EXECUTE s6; DEALLOCATE PREPARE s6;

SET @sql_ft3 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE financial_transactions ADD COLUMN service_request_id CHAR(36) NULL AFTER caregiver_name',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'financial_transactions' AND COLUMN_NAME = 'service_request_id'
);
PREPARE s7 FROM @sql_ft3; EXECUTE s7; DEALLOCATE PREPARE s7;

SET @sql_ft4 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE financial_transactions ADD COLUMN platform_fee_vnd BIGINT NOT NULL DEFAULT 0 AFTER upgrade_fund_vnd',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'financial_transactions' AND COLUMN_NAME = 'platform_fee_vnd'
);
PREPARE s8 FROM @sql_ft4; EXECUTE s8; DEALLOCATE PREPARE s8;

SET @sql_ft5 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE financial_transactions ADD COLUMN caregiver_net_vnd BIGINT NOT NULL DEFAULT 0 AFTER platform_fee_vnd',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'financial_transactions' AND COLUMN_NAME = 'caregiver_net_vnd'
);
PREPARE s9 FROM @sql_ft5; EXECUTE s9; DEALLOCATE PREPARE s9;

SET @sql_idx1 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE financial_transactions ADD INDEX ix_fin_tx_caregiver (caregiver_id, created_at)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'financial_transactions' AND INDEX_NAME = 'ix_fin_tx_caregiver'
);
PREPARE s10 FROM @sql_idx1; EXECUTE s10; DEALLOCATE PREPARE s10;

SET @sql_idx2 := (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE financial_transactions ADD INDEX ix_fin_tx_request (service_request_id)',
        'SELECT 1')
    FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'financial_transactions' AND INDEX_NAME = 'ix_fin_tx_request'
);
PREPARE s11 FROM @sql_idx2; EXECUTE s11; DEALLOCATE PREPARE s11;

-- 4. Default CAREGIVER_WALLET_POLICY config (10% commission, 100k min deposit)
INSERT INTO system_configs (id, config_group, config_key, payload_json, is_active)
VALUES (
    UUID(),
    'CAREGIVER_WALLET_POLICY',
    'DEFAULT',
    JSON_OBJECT('commissionPercent', 10, 'minWalletVnd', 100000),
    TRUE
)
ON DUPLICATE KEY UPDATE updated_at = CURRENT_TIMESTAMP;
