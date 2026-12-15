-- =============================================================================
-- V16: Cấu hình chính sách khấu hao gói thiết bị & Lịch sử giao dịch doanh thu
-- =============================================================================

CREATE TABLE IF NOT EXISTS package_policy_configs (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    device_price_vnd BIGINT NOT NULL DEFAULT 6000000,
    monthly_fee_vnd BIGINT NOT NULL DEFAULT 500000,
    trial_months INT NOT NULL DEFAULT 3,
    refund_rate_percent INT NOT NULL DEFAULT 70,
    upgrade_fund_rate_percent INT NOT NULL DEFAULT 20,
    trial_return_fund_share_vnd BIGINT NOT NULL DEFAULT 400000,
    grade_a_deduction_percent INT NOT NULL DEFAULT 0,
    grade_b_deduction_percent INT NOT NULL DEFAULT 5,
    grade_c_deduction_percent INT NOT NULL DEFAULT 50,
    missing_accessory_fee_vnd BIGINT NOT NULL DEFAULT 150000,
    lost_device_deduction_percent INT NOT NULL DEFAULT 100,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO package_policy_configs (id)
VALUES ('DEFAULT')
ON DUPLICATE KEY UPDATE id = id;

CREATE TABLE IF NOT EXISTS financial_transactions (
    id CHAR(36) NOT NULL PRIMARY KEY,
    transaction_code VARCHAR(40) NOT NULL UNIQUE,
    family_member_id CHAR(36) NULL,
    elder_id CHAR(36) NULL,
    elder_name VARCHAR(120) NULL,
    category VARCHAR(32) NOT NULL,
    direction VARCHAR(16) NOT NULL,
    package_code VARCHAR(40) NULL,
    title VARCHAR(200) NOT NULL,
    gross_amount_vnd BIGINT NOT NULL,
    depreciation_amount_vnd BIGINT NOT NULL DEFAULT 0,
    damage_deduction_vnd BIGINT NOT NULL DEFAULT 0,
    accessory_deduction_vnd BIGINT NOT NULL DEFAULT 0,
    upgrade_fund_vnd BIGINT NOT NULL DEFAULT 0,
    net_amount_vnd BIGINT NOT NULL,
    months_used INT NULL,
    condition_grade VARCHAR(10) NULL,
    missing_accessories INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    payment_method VARCHAR(32) NOT NULL DEFAULT 'QR_TRANSFER',
    note VARCHAR(500) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY ix_fin_tx_family (family_member_id, created_at),
    KEY ix_fin_tx_elder (elder_id, created_at),
    KEY ix_fin_tx_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
