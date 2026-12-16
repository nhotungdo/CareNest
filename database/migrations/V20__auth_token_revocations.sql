-- V20: Thu hồi JWT không thời hạn khi người dùng đăng xuất hoặc đặt lại mật khẩu (áp dụng cho cả 6 vai trò)

CREATE TABLE IF NOT EXISTS auth_token_revocations (
    account_id CHAR(36) NOT NULL,
    account_role VARCHAR(20) NOT NULL,
    revoked_before DATETIME(3) NOT NULL,
    PRIMARY KEY (account_id, account_role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
