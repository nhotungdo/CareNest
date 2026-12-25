-- =============================================================================
-- V24: Hỗ trợ Người cao tuổi (ELDER) tự đăng ký & sử dụng độc lập không cần Family Member
-- =============================================================================
SET NAMES utf8mb4;

-- 1. Cho phép feedbacks.sender_type nhận thêm giá trị 'ELDER'
ALTER TABLE feedbacks DROP CHECK chk_feedbacks_sender;
ALTER TABLE feedbacks
    ADD CONSTRAINT chk_feedbacks_sender
    CHECK (sender_type IN ('FAMILY_MEMBER', 'ELDER', 'CAREGIVER', 'STAFF'));

-- 2. Cho phép service_requests.family_member_id là NULL để Người cao tuổi tự đặt lịch dịch vụ
ALTER TABLE service_requests DROP FOREIGN KEY fk_service_requests_family;
ALTER TABLE service_requests
    MODIFY COLUMN family_member_id CHAR(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL;
ALTER TABLE service_requests
    ADD CONSTRAINT fk_service_requests_family
    FOREIGN KEY (family_member_id) REFERENCES guardian (id) ON DELETE SET NULL;
