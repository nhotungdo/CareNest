-- =====================================================================
-- V24: Chống trùng giao dịch doanh thu / hoàn tiền cho cùng 1 đơn đặt lịch
-- =====================================================================
-- Lưu ý: MySQL cho phép nhiều giá trị NULL trên UNIQUE INDEX, nên các giao dịch
-- không gắn đơn đặt lịch (service_request_id IS NULL như CAREGIVER_TOPUP / WITHDRAW)
-- hoàn toàn không bị ảnh hưởng.

SET @idx_uq_fin_tx = (
    SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'financial_transactions'
      AND INDEX_NAME = 'uq_fin_tx_request_category'
);
SET @sql = IF(
    @idx_uq_fin_tx = 0,
    'ALTER TABLE financial_transactions ADD UNIQUE INDEX uq_fin_tx_request_category (service_request_id, category)',
    'SELECT 1'
);
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
