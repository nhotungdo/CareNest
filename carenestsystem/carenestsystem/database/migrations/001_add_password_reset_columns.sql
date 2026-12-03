-- Migration 001: Bổ sung cột mã PIN đặt lại mật khẩu cho bảng users
USE nestcare_db;

ALTER TABLE users
  ADD COLUMN reset_pin_hash VARCHAR(255) NULL AFTER address,
  ADD COLUMN reset_pin_expires_at DATETIME NULL AFTER reset_pin_hash;
