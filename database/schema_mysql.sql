-- =============================================================================
-- PLATFORM THEO DÕI & CẢNH BÁO SỨC KHỎE NGƯỜI CAO TUỔI (AI CAMERA + AI WATCH)
-- Hệ quản trị CSDL: MySQL 8.0+ (InnoDB / utf8mb4_unicode_ci)
-- Hỗ trợ Reverse Engineer (Ctrl + R) trực tiếp trên MySQL Workbench
-- =============================================================================

CREATE DATABASE IF NOT EXISTS elder_care_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE elder_care_db;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS feedbacks;
DROP TABLE IF EXISTS server_maintenances;
DROP TABLE IF EXISTS service_requests;
DROP TABLE IF EXISTS caregiver_docs;
DROP TABLE IF EXISTS caregivers;
DROP TABLE IF EXISTS reminders;
DROP TABLE IF EXISTS problem_solvings;
DROP TABLE IF EXISTS emergency_alerts;
DROP TABLE IF EXISTS vital_records;
DROP TABLE IF EXISTS smartwatches;
DROP TABLE IF EXISTS cameras;
DROP TABLE IF EXISTS monitoring_shift_elders;
DROP TABLE IF EXISTS monitoring_shifts;
DROP TABLE IF EXISTS elders;
DROP TABLE IF EXISTS family_members;
DROP TABLE IF EXISTS managers;
DROP TABLE IF EXISTS staffs;
DROP TABLE IF EXISTS admins;

SET FOREIGN_KEY_CHECKS = 1;

-- =============================================================================
-- 1. BẢNG ADMINS (Quản lý Web, Tài khoản toàn hệ thống, Bảo trì Server, Feedback)
-- =============================================================================
CREATE TABLE admins (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    username VARCHAR(50) NOT NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_admins_username (username),
    UNIQUE KEY uk_admins_phone (phone),
    CONSTRAINT chk_admins_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 2. BẢNG STAFFS (Nhân viên trực Camera trên Website)
-- =============================================================================
CREATE TABLE staffs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    staff_code VARCHAR(30) NULL,
    created_by_admin_id CHAR(36) NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    backup_phone VARCHAR(20) NULL,
    work_shift VARCHAR(20) NOT NULL DEFAULT 'MORNING',
    monitoring_zone VARCHAR(120) NULL,
    emergency_skills VARCHAR(255) NULL,
    max_concurrent_elders INT NOT NULL DEFAULT 10,
    dispatch_notes TEXT NULL,
    is_online_on_duty BOOLEAN NOT NULL DEFAULT FALSE,
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_staffs_phone (phone),
    UNIQUE KEY uk_staffs_code (staff_code),
    CONSTRAINT fk_staffs_admin
        FOREIGN KEY (created_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_staffs_shift CHECK (work_shift IN ('MORNING', 'AFTERNOON', 'NIGHT')),
    CONSTRAINT chk_staffs_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 3. BẢNG MANAGERS (Quản lý Hồ sơ Người già, Tuyển nhận & Phân công Caregiver)
-- =============================================================================
CREATE TABLE managers (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    created_by_admin_id CHAR(36) NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_managers_phone (phone),
    CONSTRAINT fk_managers_admin
        FOREIGN KEY (created_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_managers_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 4. BẢNG FAMILY_MEMBERS (Người nhà sử dụng Mobile App)
-- =============================================================================
CREATE TABLE family_members (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    managed_by_admin_id CHAR(36) NULL,
    phone VARCHAR(20) NOT NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    mobile_push_token TEXT NULL,
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_family_members_phone (phone),
    CONSTRAINT fk_family_members_admin
        FOREIGN KEY (managed_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_family_members_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 5. BẢNG ELDERS (Hồ sơ Người cao tuổi - trung tâm theo dõi sức khỏe)
-- =============================================================================
CREATE TABLE elders (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    family_member_id CHAR(36) NOT NULL,
    managed_by_manager_id CHAR(36) NULL,
    assigned_staff_id CHAR(36) NULL,
    full_name VARCHAR(120) NOT NULL,
    date_of_birth DATE NOT NULL,
    gender VARCHAR(10) NOT NULL,
    relationship_with_family VARCHAR(50) NOT NULL,
    home_address TEXT NOT NULL,
    medical_history_notes TEXT NULL,
    local_emergency_phone VARCHAR(20) NULL,
    profile_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_elders_family (family_member_id),
    KEY idx_elders_manager (managed_by_manager_id),
    KEY idx_elders_staff (assigned_staff_id),
    CONSTRAINT fk_elders_family
        FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE CASCADE,
    CONSTRAINT fk_elders_manager
        FOREIGN KEY (managed_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT fk_elders_staff
        FOREIGN KEY (assigned_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    CONSTRAINT chk_elders_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT chk_elders_status CHECK (profile_status IN ('ACTIVE', 'INACTIVE', 'PENDING_VERIFY'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 5B. BẢNG MONITORING_SHIFTS & MONITORING_SHIFT_ELDERS (UC-37: Lịch ca trực Staff)
-- =============================================================================
CREATE TABLE monitoring_shifts (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    staff_id CHAR(36) NOT NULL,
    shift_date DATE NOT NULL,
    work_shift VARCHAR(20) NOT NULL DEFAULT 'AFTERNOON',
    shift_start TIME NOT NULL,
    shift_end TIME NOT NULL,
    shift_status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    note VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_monitoring_shifts_staff_date (staff_id, shift_date),
    KEY idx_monitoring_shifts_date_status (shift_date, shift_status),
    CONSTRAINT fk_monitoring_shifts_staff
        FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT chk_monitoring_shifts_work CHECK (work_shift IN ('MORNING', 'AFTERNOON', 'NIGHT')),
    CONSTRAINT chk_monitoring_shifts_status CHECK (shift_status IN ('SCHEDULED', 'ACTIVE', 'COMPLETED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE monitoring_shift_elders (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    shift_id CHAR(36) NOT NULL,
    elder_id CHAR(36) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_shift_elder (shift_id, elder_id),
    KEY idx_shift_elders_elder (elder_id),
    CONSTRAINT fk_shift_elders_shift
        FOREIGN KEY (shift_id) REFERENCES monitoring_shifts(id) ON DELETE CASCADE,
    CONSTRAINT fk_shift_elders_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 6. BẢNG CAMERAS (Camera AI lắp tại nhà - gửi hình ảnh về Điện thoại & Web)
-- =============================================================================
CREATE TABLE cameras (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    serial_number VARCHAR(80) NOT NULL,
    room_name VARCHAR(80) NOT NULL,
    stream_rtsp_or_webrtc_url TEXT NOT NULL,
    send_to_mobile_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    send_to_web_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ONLINE',
    installed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cameras_serial (serial_number),
    KEY idx_cameras_elder (elder_id),
    CONSTRAINT fk_cameras_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT chk_cameras_status CHECK (status IN ('ONLINE', 'OFFLINE', 'MAINTENANCE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 7. BẢNG SMARTWATCHES (Đồng hồ AI do Elder đeo - gộp sẵn cấu hình Tâm sự AI)
-- =============================================================================
CREATE TABLE smartwatches (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    serial_number VARCHAR(80) NOT NULL,
    battery_percent INT NOT NULL DEFAULT 100,
    is_connected BOOLEAN NOT NULL DEFAULT TRUE,
    min_heart_rate_setup INT NOT NULL DEFAULT 50,
    max_heart_rate_setup INT NOT NULL DEFAULT 110,
    min_spo2_setup INT NOT NULL DEFAULT 94,
    companion_role_title VARCHAR(80) DEFAULT 'Con cháu trong nhà',
    companion_questions JSON NULL,
    last_conversation_note TEXT NULL,
    last_sync_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_smartwatches_elder (elder_id),
    UNIQUE KEY uk_smartwatches_serial (serial_number),
    CONSTRAINT fk_smartwatches_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT chk_smartwatches_battery CHECK (battery_percent BETWEEN 0 AND 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 8. BẢNG VITAL_RECORDS (Lịch sử đo chỉ số Nhịp tim, SpO2 từ Smartwatch)
-- =============================================================================
CREATE TABLE vital_records (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    smartwatch_id CHAR(36) NOT NULL,
    elder_id CHAR(36) NOT NULL,
    heart_rate INT NOT NULL,
    spo2 INT NOT NULL,
    is_violated BOOLEAN NOT NULL DEFAULT FALSE,
    measured_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_vital_records_elder_time (elder_id, measured_at DESC),
    CONSTRAINT fk_vital_records_watch
        FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE CASCADE,
    CONSTRAINT fk_vital_records_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT chk_vital_hr CHECK (heart_rate BETWEEN 0 AND 300),
    CONSTRAINT chk_vital_spo2 CHECK (spo2 BETWEEN 0 AND 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 9. BẢNG EMERGENCY_ALERTS (Sự cố phát sinh từ Camera AI hoặc Smartwatch AI)
-- =============================================================================
CREATE TABLE emergency_alerts (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    camera_id CHAR(36) NULL,
    smartwatch_id CHAR(36) NULL,
    assigned_staff_id CHAR(36) NULL,
    trigger_source VARCHAR(30) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'CRITICAL',
    watch_voice_asked BOOLEAN NOT NULL DEFAULT FALSE,
    elder_responded_on_watch BOOLEAN NOT NULL DEFAULT FALSE,
    snapshot_clip_url TEXT NULL,
    alert_status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    occurrence_count INT NOT NULL DEFAULT 1,
    last_triggered_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    is_simulated BOOLEAN NOT NULL DEFAULT FALSE,
    description TEXT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_alerts_status_created (alert_status, created_at DESC),
    KEY idx_alerts_elder (elder_id),
    KEY idx_alerts_staff (assigned_staff_id, alert_status),
    KEY idx_alerts_dedup (elder_id, trigger_source, alert_status, last_triggered_at),
    CONSTRAINT fk_alerts_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_alerts_camera
        FOREIGN KEY (camera_id) REFERENCES cameras(id) ON DELETE SET NULL,
    CONSTRAINT fk_alerts_watch
        FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL,
    CONSTRAINT fk_alerts_staff
        FOREIGN KEY (assigned_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    CONSTRAINT chk_alerts_source CHECK (trigger_source IN ('CAMERA_STROKE', 'WATCH_VITAL_VIOLATION', 'WATCH_SOS', 'NO_RESPONSE')),
    CONSTRAINT chk_alerts_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_alerts_status CHECK (alert_status IN ('NEW', 'PROCESSING', 'RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 10. BẢNG PROBLEM_SOLVINGS (Staff giải quyết các sự cố xảy ra)
-- =============================================================================
CREATE TABLE problem_solvings (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    alert_id CHAR(36) NOT NULL,
    staff_id CHAR(36) NOT NULL,
    confirm_questions JSON NULL,
    elder_confirm_reply TEXT NULL,
    verification_status VARCHAR(30) NULL,
    verification_sent_at DATETIME NULL,
    verification_replied_at DATETIME NULL,
    action_taken VARCHAR(40) NOT NULL DEFAULT 'VERIFYING',
    emergency_dispatched BOOLEAN NOT NULL DEFAULT FALSE,
    family_contacted BOOLEAN NOT NULL DEFAULT FALSE,
    resolution_note TEXT NULL,
    false_alarm_reason VARCHAR(60) NULL,
    remeasure_requested BOOLEAN NOT NULL DEFAULT FALSE,
    solving_status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    solved_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_problem_solvings_alert (alert_id),
    KEY idx_problem_solvings_staff (staff_id),
    CONSTRAINT fk_problem_solvings_alert
        FOREIGN KEY (alert_id) REFERENCES emergency_alerts(id) ON DELETE CASCADE,
    CONSTRAINT fk_problem_solvings_staff
        FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT chk_problem_solvings_action
        CHECK (action_taken IN ('VERIFYING', 'FALSE_ALARM', 'DISPATCH_AMBULANCE', 'FIRST_AID_GUIDE')),
    CONSTRAINT chk_problem_solvings_status
        CHECK (solving_status IN ('IN_PROGRESS', 'RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 10. BẢNG REMINDERS (Lịch nhắc uống thuốc / sinh hoạt cố định hàng ngày)
-- =============================================================================
CREATE TABLE reminders (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    smartwatch_id CHAR(36) NOT NULL,
    family_member_id CHAR(36) NOT NULL,
    reminder_title VARCHAR(150) NOT NULL,
    voice_prompt_text TEXT NOT NULL,
    remind_time VARCHAR(5) NOT NULL,
    is_daily_fixed BOOLEAN NOT NULL DEFAULT TRUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    last_reminded_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_reminders_elder_time (elder_id, remind_time),
    CONSTRAINT fk_reminders_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_reminders_watch
        FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE CASCADE,
    CONSTRAINT fk_reminders_family
        FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 11. BẢNG CAREGIVERS (Nhân viên làm dịch vụ phụ trợ bên ngoài: tắm rửa, dọn dẹp...)
-- =============================================================================
CREATE TABLE caregivers (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    approved_by_manager_id CHAR(36) NULL,
    phone VARCHAR(20) NOT NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    personal_bio TEXT NULL,
    skills JSON NULL,
    desired_jobs JSON NULL,
    recruitment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_caregivers_phone (phone),
    CONSTRAINT fk_caregivers_manager
        FOREIGN KEY (approved_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT chk_caregivers_recruitment CHECK (recruitment_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_caregivers_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 12. BẢNG CAREGIVER_DOCS (Chứng chỉ, Lý lịch tư pháp, CV, Hợp đồng lao động)
-- =============================================================================
CREATE TABLE caregiver_docs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    caregiver_id CHAR(36) NOT NULL,
    doc_type VARCHAR(30) NOT NULL,
    file_url TEXT NOT NULL,
    verify_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    uploaded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_caregiver_docs_cg (caregiver_id),
    CONSTRAINT fk_caregiver_docs_caregiver
        FOREIGN KEY (caregiver_id) REFERENCES caregivers(id) ON DELETE CASCADE,
    CONSTRAINT chk_caregiver_docs_type CHECK (doc_type IN ('CERTIFICATE', 'CRIMINAL_RECORD', 'CV', 'LABOR_CONTRACT')),
    CONSTRAINT chk_caregiver_docs_verify CHECK (verify_status IN ('PENDING', 'APPROVED', 'REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 13. BẢNG SERVICE_REQUESTS (Luồng phụ: Yêu cầu dịch vụ ngoài qua giọng nói)
-- =============================================================================
CREATE TABLE service_requests (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    smartwatch_id CHAR(36) NULL,
    family_member_id CHAR(36) NOT NULL,
    manager_id CHAR(36) NULL,
    caregiver_id CHAR(36) NULL,
    service_name VARCHAR(120) NOT NULL,
    elder_voice_transcript TEXT NULL,
    requested_time DATETIME NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT_WAITING_FAMILY',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_service_requests_status (status),
    CONSTRAINT fk_service_requests_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_service_requests_watch
        FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL,
    CONSTRAINT fk_service_requests_family
        FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE CASCADE,
    CONSTRAINT fk_service_requests_manager
        FOREIGN KEY (manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT fk_service_requests_caregiver
        FOREIGN KEY (caregiver_id) REFERENCES caregivers(id) ON DELETE SET NULL,
    CONSTRAINT chk_service_requests_status
        CHECK (status IN ('DRAFT_WAITING_FAMILY', 'FAMILY_APPROVED', 'FAMILY_REJECTED', 'ASSIGNED', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 14. BẢNG SERVER_MAINTENANCES (Nhật ký Admin bảo trì Server & Hệ thống)
-- =============================================================================
CREATE TABLE server_maintenances (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    admin_id CHAR(36) NOT NULL,
    server_module VARCHAR(40) NOT NULL,
    action_title VARCHAR(200) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    technical_log TEXT NULL,
    performed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_maintenances_admin
        FOREIGN KEY (admin_id) REFERENCES admins(id) ON DELETE CASCADE,
    CONSTRAINT chk_maintenances_module CHECK (server_module IN ('WEB_PORTAL', 'STREAM_SERVER', 'AI_ENGINE', 'DATABASE')),
    CONSTRAINT chk_maintenances_status CHECK (status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 15. BẢNG FEEDBACKS (Admin nhận feedback AI/System; Manager nhận feedback Caregiver)
-- =============================================================================
CREATE TABLE feedbacks (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    category VARCHAR(20) NOT NULL,
    handled_by_admin_id CHAR(36) NULL,
    handled_by_manager_id CHAR(36) NULL,
    sender_type VARCHAR(20) NOT NULL,
    sender_id CHAR(36) NOT NULL,
    content TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_feedbacks_category_status (category, status),
    CONSTRAINT fk_feedbacks_admin
        FOREIGN KEY (handled_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT fk_feedbacks_manager
        FOREIGN KEY (handled_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT chk_feedbacks_category CHECK (category IN ('AI', 'SYSTEM', 'CAREGIVER')),
    CONSTRAINT chk_feedbacks_sender CHECK (sender_type IN ('FAMILY_MEMBER', 'CAREGIVER', 'STAFF')),
    CONSTRAINT chk_feedbacks_status CHECK (status IN ('NEW', 'REVIEWED', 'RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 16. BẢNG SHIFT_HANDOVERS (Biên bản họp ca & bàn giao ca trực cho Staff)
-- =============================================================================
CREATE TABLE shift_handovers (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    shift_id CHAR(36) NULL,
    shift_date DATE NOT NULL,
    work_shift VARCHAR(20) NOT NULL,
    handed_over_by_staff_id CHAR(36) NOT NULL,
    received_by_staff_id CHAR(36) NULL,
    handover_status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED',
    open_alerts_snapshot INT NOT NULL DEFAULT 0,
    dispatched_115_snapshot INT NOT NULL DEFAULT 0,
    summary_note TEXT NOT NULL,
    urgent_cases_note TEXT NULL,
    device_issues_note TEXT NULL,
    checklist_json JSON NULL,
    receiver_note TEXT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    acknowledged_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_shift_handovers_date_shift (shift_date, work_shift),
    KEY idx_shift_handovers_from_staff (handed_over_by_staff_id),
    KEY idx_shift_handovers_status (handover_status),
    CONSTRAINT fk_shift_handovers_shift
        FOREIGN KEY (shift_id) REFERENCES monitoring_shifts(id) ON DELETE SET NULL,
    CONSTRAINT fk_shift_handovers_from_staff
        FOREIGN KEY (handed_over_by_staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT fk_shift_handovers_to_staff
        FOREIGN KEY (received_by_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    CONSTRAINT chk_shift_handovers_work_shift
        CHECK (work_shift IN ('MORNING', 'AFTERNOON', 'NIGHT')),
    CONSTRAINT chk_shift_handovers_status
        CHECK (handover_status IN ('SUBMITTED', 'ACKNOWLEDGED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- DỮ LIỆU MẪU PHỤC VỤ DEMO ĐỒ ÁN (SEED DATA CHO MYSQL)
-- =============================================================================
INSERT INTO admins (id, username, password_hash, full_name, phone)
VALUES ('a0000000-0000-0000-0000-000000000001', 'sysadmin', '$2b$10$demoHashAdmin', 'Nguyễn Quản Trị', '0901000111');

INSERT INTO staffs (id, staff_code, created_by_admin_id, password_hash, full_name, phone, work_shift, monitoring_zone, emergency_skills, max_concurrent_elders, is_online_on_duty)
VALUES ('b0000000-0000-0000-0000-000000000001', 'STF-B000', 'a0000000-0000-0000-0000-000000000001', '$2b$10$demoHashStaff', 'Trần Minh Trực', '0902000222', 'MORNING', 'Cụm Camera AI Trung tâm', 'Giám sát Camera AI, Xử lý SOS, Điều phối 115', 10, TRUE);

INSERT INTO managers (id, created_by_admin_id, password_hash, full_name, phone)
VALUES ('c0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', '$2b$10$demoHashMgr', 'Lê Thu Quản Lý', '0903000333');

INSERT INTO family_members (id, managed_by_admin_id, phone, password_hash, full_name)
VALUES ('d0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', '0912345678', '$2b$10$demoHashFam', 'Nguyễn Quốc Hùng');

INSERT INTO elders (id, family_member_id, managed_by_manager_id, assigned_staff_id, full_name, date_of_birth, gender, relationship_with_family, home_address, medical_history_notes, local_emergency_phone)
VALUES ('e0000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001',
        'Nguyễn Văn An', '1948-05-15', 'MALE', 'Bố ruột', 'Số 18 Cầu Giấy, Hà Nội', 'Tiền sử tăng huyết áp, nguy cơ đột quỵ cao', '115');

INSERT INTO cameras (id, elder_id, serial_number, room_name, stream_rtsp_or_webrtc_url)
VALUES ('f0000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', 'CAM-AI-HN-001', 'Phòng khách', 'webrtc://stream.eldercare.vn/live/cam-001');

INSERT INTO smartwatches (id, elder_id, serial_number, battery_percent, min_heart_rate_setup, max_heart_rate_setup, min_spo2_setup, companion_role_title, companion_questions)
VALUES ('10000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', 'WATCH-AI-HN-001', 88, 55, 110, 94, 'Con trai Quốc Hùng',
        JSON_ARRAY('Hôm nay bố ăn cơm trưa có ngon miệng không?', 'Chiều nay bố có thấy mỏi vai hay chóng mặt không?', 'Cây trà hoa vàng ngoài sân nay nở hoa chưa bố?'));

INSERT INTO reminders (id, elder_id, smartwatch_id, family_member_id, reminder_title, voice_prompt_text, remind_time)
VALUES ('20000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001',
        'Uống thuốc huyết áp sáng', 'Bố ơi 8 giờ sáng rồi, bố nhớ uống 1 viên thuốc huyết áp sau ăn sáng nhé!', '08:00');
