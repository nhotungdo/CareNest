-- =============================================================================
-- TÀI KHOẢN MẪU CHO TẤT CẢ CÁC ROLE (MẬT KHẨU CHUNG: 12345678)
-- Thuật toán hash: Spring Security BCryptPasswordEncoder ($2a$10$)
-- =============================================================================
SET NAMES utf8mb4;

SET @CARENEST_SAMPLE_HASH = '$2a$10$jFhDVkSeRSZTwcJj4SDAOOwLoYDWM.YVz1SD2PkGH634pgEr/Tmfm';

-- 1. ADMIN
INSERT INTO admins (id, password_hash, full_name, phone, status)
VALUES (
    'a0000000-0000-0000-0000-000000000001',
    @CARENEST_SAMPLE_HASH,
    'Nguyễn Quản Trị',
    '0901000111',
    'ACTIVE'
)
ON DUPLICATE KEY UPDATE
    password_hash = VALUES(password_hash),
    full_name = VALUES(full_name),
    status = 'ACTIVE';

-- 2. STAFF
INSERT INTO staffs (
    id, staff_code, created_by_admin_id, password_hash, full_name, phone,
    work_shift, monitoring_zone, emergency_skills, max_concurrent_elders,
    is_online_on_duty, account_status
)
VALUES (
    'b0000000-0000-0000-0000-000000000001',
    'STF-B000',
    'a0000000-0000-0000-0000-000000000001',
    @CARENEST_SAMPLE_HASH,
    'Trần Minh Trực',
    '0902000222',
    'MORNING',
    'Cụm Camera AI Trung tâm',
    'Giám sát Camera AI, Xử lý SOS, Điều phối 115',
    10,
    TRUE,
    'ACTIVE'
)
ON DUPLICATE KEY UPDATE
    password_hash = VALUES(password_hash),
    full_name = VALUES(full_name),
    account_status = 'ACTIVE';

-- 3. MANAGER
INSERT INTO managers (id, created_by_admin_id, password_hash, full_name, phone, account_status)
VALUES (
    'c0000000-0000-0000-0000-000000000001',
    'a0000000-0000-0000-0000-000000000001',
    @CARENEST_SAMPLE_HASH,
    'Lê Thu Quản Lý',
    '0903000333',
    'ACTIVE'
)
ON DUPLICATE KEY UPDATE
    password_hash = VALUES(password_hash),
    full_name = VALUES(full_name),
    account_status = 'ACTIVE';

-- 4. FAMILY_MEMBER (Người giám hộ)
INSERT INTO guardian (id, managed_by_admin_id, phone, password_hash, full_name, account_status)
VALUES (
    'd0000000-0000-0000-0000-000000000001',
    'a0000000-0000-0000-0000-000000000001',
    '0912345678',
    @CARENEST_SAMPLE_HASH,
    'Nguyễn Quốc Hùng',
    'ACTIVE'
)
ON DUPLICATE KEY UPDATE
    password_hash = VALUES(password_hash),
    full_name = VALUES(full_name),
    account_status = 'ACTIVE';

-- 5. CAREGIVER (Người chăm sóc)
INSERT INTO caregivers (
    id, approved_by_manager_id, phone, password_hash, full_name,
    personal_bio, experience_years, skills, desired_jobs,
    specialty_groups, preferred_work_area, registration_work_address,
    recruitment_status, account_status, submitted_at, reviewed_at
)
VALUES (
    'g0000000-0000-0000-0000-000000000001',
    'c0000000-0000-0000-0000-000000000001',
    '0904000444',
    @CARENEST_SAMPLE_HASH,
    'Phạm Thị Hoa',
    'Điều dưỡng lão khoa 5 năm kinh nghiệm chăm sóc người cao tuổi sau tai biến và tăng huyết áp.',
    5,
    JSON_ARRAY('Đo huyết áp & SpO2', 'Chăm sóc phục hồi chức năng', 'Hỗ trợ sinh hoạt'),
    JSON_ARRAY('Chăm sóc tại nhà theo ca', 'Theo dõi uống thuốc'),
    JSON_ARRAY('Lão khoa', 'Tim mạch'),
    'Quận Cầu Giấy, Hà Nội',
    'Số 12 Duy Tân, Cầu Giấy, Hà Nội',
    'APPROVED',
    'ACTIVE',
    NOW(),
    NOW()
)
ON DUPLICATE KEY UPDATE
    password_hash = VALUES(password_hash),
    full_name = VALUES(full_name),
    recruitment_status = 'APPROVED',
    account_status = 'ACTIVE';

-- 6. ELDER (Người cao tuổi - dùng cho Watch / hồ sơ liên kết)
INSERT INTO elders (
    id, managed_by_manager_id, assigned_staff_id, phone, password_hash,
    account_status, full_name, date_of_birth, gender, relationship_with_family,
    home_address, medical_history_notes, local_emergency_phone, profile_status
)
VALUES (
    'e0000000-0000-0000-0000-000000000001',
    'c0000000-0000-0000-0000-000000000001',
    'b0000000-0000-0000-0000-000000000001',
    '0905000555',
    @CARENEST_SAMPLE_HASH,
    'ACTIVE',
    'Ông Nguyễn Văn An',
    '1948-05-15',
    'MALE',
    'Con trai',
    'Số 18 Cầu Giấy, Hà Nội',
    'Tiền sử tăng huyết áp, nguy cơ đột quỵ cao',
    '0912345678',
    'ACTIVE'
)
ON DUPLICATE KEY UPDATE
    password_hash = VALUES(password_hash),
    full_name = VALUES(full_name),
    account_status = 'ACTIVE',
    profile_status = 'ACTIVE';

-- Liên kết Người giám hộ <-> Người cao tuổi & thiết bị mẫu
INSERT INTO elder_guardians (id, elder_id, family_member_id, relationship_with_elder, is_primary)
VALUES (
    'eg000000-0000-0000-0000-000000000001',
    'e0000000-0000-0000-0000-000000000001',
    'd0000000-0000-0000-0000-000000000001',
    'Con trai',
    TRUE
)
ON DUPLICATE KEY UPDATE
    relationship_with_elder = VALUES(relationship_with_elder),
    is_primary = TRUE;

INSERT INTO cameras (id, elder_id, serial_number, room_name, stream_rtsp_or_webrtc_url)
VALUES (
    'f0000000-0000-0000-0000-000000000001',
    'e0000000-0000-0000-0000-000000000001',
    'CAM-AI-HN-001',
    'Phòng khách',
    'webrtc://stream.eldercare.vn/live/cam-001'
)
ON DUPLICATE KEY UPDATE
    room_name = VALUES(room_name);

INSERT INTO smartwatches (
    id, elder_id, serial_number, battery_percent,
    min_heart_rate_setup, max_heart_rate_setup, min_spo2_setup,
    companion_role_title, companion_questions
)
VALUES (
    '10000000-0000-0000-0000-000000000001',
    'e0000000-0000-0000-0000-000000000001',
    'WATCH-AI-HN-001',
    88,
    50,
    100,
    94,
    'Con trai Quốc Hùng',
    JSON_ARRAY(
        'Hôm nay bố ăn cơm trưa có ngon miệng không?',
        'Chiều nay bố có thấy mỏi vai hay chóng mặt không?',
        'Cây trà hoa vàng ngoài sân nay nở hoa chưa bố?'
    )
)
ON DUPLICATE KEY UPDATE
    battery_percent = VALUES(battery_percent);
