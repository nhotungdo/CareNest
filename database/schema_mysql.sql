-- =============================================================================
-- PLATFORM THEO DÕI & CẢNH BÁO SỨC KHỎE NGƯỜI CAO TUỔI (AI CAMERA + AI WATCH)
-- Hệ quản trị CSDL: MySQL 8.0+ (InnoDB / utf8mb4_unicode_ci)
-- Hỗ trợ Reverse Engineer (Ctrl + R) trực tiếp trên MySQL Workbench
-- =============================================================================

CREATE DATABASE IF NOT EXISTS elder_care_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE elder_care_db;

SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS database_backups;
DROP TABLE IF EXISTS system_updates;
DROP TABLE IF EXISTS website_settings;
DROP TABLE IF EXISTS system_audit_logs;
DROP TABLE IF EXISTS api_keys;
DROP TABLE IF EXISTS ai_conversation_turns;
DROP TABLE IF EXISTS ai_companion_sessions;
DROP TABLE IF EXISTS ai_companion_settings;
DROP TABLE IF EXISTS ai_prompt_templates;
DROP TABLE IF EXISTS ai_voice_profiles;
DROP TABLE IF EXISTS role_permissions;
DROP TABLE IF EXISTS permissions;
DROP TABLE IF EXISTS feedbacks;
DROP TABLE IF EXISTS device_requests;
DROP TABLE IF EXISTS server_maintenances;
DROP TABLE IF EXISTS assignment_offers;
DROP TABLE IF EXISTS matching_locations;
DROP TABLE IF EXISTS booking_payment_attempts;
DROP TABLE IF EXISTS caregiver_job_reviews;
DROP TABLE IF EXISTS financial_transactions;
DROP TABLE IF EXISTS package_policy_configs;
DROP TABLE IF EXISTS service_requests;
DROP TABLE IF EXISTS service_catalog;
DROP TABLE IF EXISTS voice_support_messages;
DROP TABLE IF EXISTS voice_support_sessions;
DROP TABLE IF EXISTS emergency_dispatch_logs;
DROP TABLE IF EXISTS verification_question_templates;
DROP TABLE IF EXISTS camera_recordings;
DROP TABLE IF EXISTS caregiver_docs;
DROP TABLE IF EXISTS device_inventory;
DROP TABLE IF EXISTS caregiver_availability;
DROP TABLE IF EXISTS caregivers;
DROP TABLE IF EXISTS reminders;
DROP TABLE IF EXISTS problem_solvings;
DROP TABLE IF EXISTS emergency_alerts;
DROP TABLE IF EXISTS vital_records;
DROP TABLE IF EXISTS smartwatches;
DROP TABLE IF EXISTS cameras;
DROP TABLE IF EXISTS auth_token_revocations;
DROP TABLE IF EXISTS staff_attendance_logs;
DROP TABLE IF EXISTS staff_elder_assignments;
DROP TABLE IF EXISTS monitoring_shift_elders;
DROP TABLE IF EXISTS monitoring_shifts;
DROP TABLE IF EXISTS elder_medical_attachments;
DROP TABLE IF EXISTS elder_medical_records;
DROP TABLE IF EXISTS elder_guardians;
DROP TABLE IF EXISTS elders;
DROP TABLE IF EXISTS guardian;
DROP TABLE IF EXISTS family_members;
DROP TABLE IF EXISTS managers;
DROP TABLE IF EXISTS staffs;
DROP TABLE IF EXISTS admins;
DROP TABLE IF EXISTS shift_handovers;

SET FOREIGN_KEY_CHECKS = 1;

-- =============================================================================
-- 1. BẢNG ADMINS (Quản lý Web, Tài khoản toàn hệ thống, Bảo trì Server, Feedback)
-- =============================================================================
CREATE TABLE admins (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_admins_phone (phone),
    CONSTRAINT chk_admins_phone CHECK (phone REGEXP '^0[0-9]{9}$'),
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
    CONSTRAINT chk_staffs_phone CHECK (phone REGEXP '^0[0-9]{9}$'),
    CONSTRAINT chk_staffs_shift CHECK (work_shift IN ('MORNING', 'AFTERNOON', 'NIGHT')),
    CONSTRAINT chk_staffs_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 3. BẢNG MANAGERS (Quản lý Hồ sơ Người cao tuổi, Tuyển nhận & Phân công Người chăm sóc)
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
    CONSTRAINT chk_managers_phone CHECK (phone REGEXP '^0[0-9]{9}$'),
    CONSTRAINT chk_managers_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 4. BẢNG GUARDIAN (Tài khoản Người giám hộ sử dụng Mobile App)
-- =============================================================================
CREATE TABLE guardian (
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
    CONSTRAINT chk_family_members_phone CHECK (phone REGEXP '^0[0-9]{9}$'),
    CONSTRAINT chk_family_members_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 5. BẢNG ELDERS (Hồ sơ Người cao tuổi được Người giám hộ theo dõi; Người cao tuổi chỉ dùng Smartwatch)
-- =============================================================================
CREATE TABLE elders (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    managed_by_manager_id CHAR(36) NULL,
    assigned_staff_id CHAR(36) NULL,
    phone VARCHAR(20) NULL,
    password_hash TEXT NULL,
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    full_name VARCHAR(120) NOT NULL,
    date_of_birth DATE NOT NULL,
    gender VARCHAR(10) NOT NULL,
    relationship_with_family VARCHAR(50) NULL DEFAULT 'Người giám hộ',
    home_address TEXT NOT NULL,
    medical_history_notes TEXT NULL,
    local_emergency_phone VARCHAR(20) NULL,
    emergency_contacts JSON NULL,
    profile_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_elders_phone (phone),
    KEY idx_elders_manager (managed_by_manager_id),
    KEY idx_elders_staff (assigned_staff_id),
    CONSTRAINT fk_elders_manager
        FOREIGN KEY (managed_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT fk_elders_staff
        FOREIGN KEY (assigned_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    CONSTRAINT chk_elders_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT chk_elders_account_status CHECK (account_status IN ('ACTIVE', 'LOCKED')),
    CONSTRAINT chk_elders_status CHECK (profile_status IN ('ACTIVE', 'INACTIVE', 'PENDING_VERIFY'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 5-1. BẢNG ELDER_GUARDIANS (Quan hệ Nhiều-Nhiều giữa Người cao tuổi và Người giám hộ)
-- =============================================================================
CREATE TABLE elder_guardians (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    family_member_id CHAR(36) NOT NULL,
    relationship_with_elder VARCHAR(50) NOT NULL DEFAULT 'Người giám hộ',
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_elder_guardians_pair (elder_id, family_member_id),
    KEY idx_elder_guardians_elder (elder_id),
    KEY idx_elder_guardians_family (family_member_id),
    CONSTRAINT fk_elder_guardians_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_elder_guardians_family
        FOREIGN KEY (family_member_id) REFERENCES guardian(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 5A. BẢNG ELDER_MEDICAL_RECORDS (Hồ sơ bệnh án của Người cao tuổi do Family Member / Manager nộp)
-- =============================================================================
CREATE TABLE elder_medical_records (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    uploaded_by_family_id CHAR(36) NULL,
    title VARCHAR(160) NOT NULL,
    record_type VARCHAR(40) NOT NULL DEFAULT 'GENERAL',
    hospital_name VARCHAR(160) NULL,
    record_date DATE NULL,
    notes TEXT NULL,
    file_name VARCHAR(255) NULL,
    content_type VARCHAR(120) NULL,
    file_data LONGBLOB NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_medical_records_elder (elder_id, created_at DESC),
    CONSTRAINT fk_medical_records_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_medical_records_family
        FOREIGN KEY (uploaded_by_family_id) REFERENCES guardian(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 5A-1. BẢNG ELDER_MEDICAL_ATTACHMENTS (Mỗi tệp bệnh án đính kèm 1 dòng, lưu file trên GCS)
-- =============================================================================
CREATE TABLE elder_medical_attachments (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    storage_object_key VARCHAR(255) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    file_size BIGINT NOT NULL DEFAULT 0,
    sheet_object_key VARCHAR(255) NULL,
    extracted_spo2 DOUBLE NULL,
    extracted_heart_rate INT NULL,
    extracted_pulse INT NULL,
    extracted_info_summary TEXT NULL,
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
    check_in_at DATETIME NULL,
    check_out_at DATETIME NULL,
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

CREATE TABLE staff_elder_assignments (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    staff_id CHAR(36) NOT NULL,
    elder_id CHAR(36) NOT NULL,
    assigned_by_manager_id CHAR(36) NULL,
    assigned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    note VARCHAR(255) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_staff_elder_assignment (staff_id, elder_id),
    KEY idx_staff_elder_assignments_elder (elder_id),
    CONSTRAINT fk_staff_elder_assignment_staff
        FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_elder_assignment_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_elder_assignment_manager
        FOREIGN KEY (assigned_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE staff_attendance_logs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    staff_id CHAR(36) NOT NULL,
    shift_id CHAR(36) NULL,
    work_date DATE NOT NULL,
    work_shift VARCHAR(20) NULL,
    check_in_at DATETIME NOT NULL,
    check_out_at DATETIME NULL,
    attendance_status VARCHAR(20) NOT NULL DEFAULT 'CHECKED_IN',
    check_in_source VARCHAR(20) NOT NULL DEFAULT 'LOGIN',
    check_out_source VARCHAR(20) NULL,
    note VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_staff_attendance_staff_date (staff_id, work_date),
    KEY idx_staff_attendance_date_status (work_date, attendance_status),
    KEY idx_staff_attendance_shift (shift_id),
    CONSTRAINT fk_staff_attendance_staff
        FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT fk_staff_attendance_shift
        FOREIGN KEY (shift_id) REFERENCES monitoring_shifts(id) ON DELETE SET NULL,
    CONSTRAINT chk_staff_attendance_status CHECK (attendance_status IN ('CHECKED_IN', 'CHECKED_OUT')),
    CONSTRAINT chk_staff_attendance_in_source CHECK (check_in_source IN ('LOGIN', 'MANUAL')),
    CONSTRAINT chk_staff_attendance_out_source CHECK (check_out_source IS NULL OR check_out_source IN ('LOGOUT', 'MANUAL'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE auth_token_revocations (
    account_id CHAR(36) NOT NULL,
    account_role VARCHAR(20) NOT NULL,
    revoked_before DATETIME(3) NOT NULL,
    PRIMARY KEY (account_id, account_role)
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
    smartwatch_id CHAR(36) NULL,
    elder_id CHAR(36) NOT NULL,
    heart_rate INT NOT NULL,
    spo2 INT NOT NULL,
    is_violated BOOLEAN NOT NULL DEFAULT FALSE,
    measured_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_vital_records_elder_time (elder_id, measured_at DESC),
    CONSTRAINT fk_vital_records_watch
        FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL,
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
        CHECK (action_taken IN ('VERIFYING', 'SAFE_CONFIRMED', 'FALSE_ALARM', 'DISPATCH_AMBULANCE', 'FIRST_AID_GUIDE', 'DANGEROUS_CONFIRMED')),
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
    family_member_id CHAR(36) NULL,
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
        FOREIGN KEY (family_member_id) REFERENCES guardian(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 11. BẢNG CAREGIVERS (Người chăm sóc dịch vụ bên ngoài: tắm rửa, dọn dẹp...)
-- =============================================================================
CREATE TABLE caregivers (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    approved_by_manager_id CHAR(36) NULL,
    phone VARCHAR(20) NOT NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    personal_bio TEXT NULL,
    experience_years INT NULL,
    submitted_at DATETIME(6) NULL,
    reviewed_at DATETIME(6) NULL,
    rejection_reason VARCHAR(1000) NULL,
    skills JSON NULL,
    desired_jobs JSON NULL,
    specialty_groups JSON NULL,
    preferred_work_area VARCHAR(255) NULL,
    registration_work_address VARCHAR(255) NULL,
    recruitment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_caregivers_phone (phone),
    CONSTRAINT fk_caregivers_manager
        FOREIGN KEY (approved_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT chk_caregivers_phone CHECK (phone REGEXP '^0[0-9]{9}$'),
    CONSTRAINT chk_caregivers_recruitment CHECK (recruitment_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_caregivers_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 12. BẢNG CAREGIVER_DOCS (Chứng chỉ, Lý lịch tư pháp, CV, Hợp đồng lao động)
-- =============================================================================
CREATE TABLE caregiver_availability (
    id CHAR(36) NOT NULL PRIMARY KEY,
    caregiver_id CHAR(36) NOT NULL,
    starts_at DATETIME NOT NULL,
    ends_at DATETIME NOT NULL,
    INDEX ix_caregiver_availability_start (caregiver_id, starts_at),
    CONSTRAINT fk_caregiver_availability_owner FOREIGN KEY (caregiver_id)
        REFERENCES caregivers (id) ON DELETE CASCADE,
    CONSTRAINT ck_caregiver_availability_range CHECK (starts_at < ends_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE caregiver_docs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    caregiver_id CHAR(36) NOT NULL,
    doc_type VARCHAR(30) NOT NULL,
    file_url TEXT NOT NULL,
    file_content LONGBLOB NULL,
    storage_object_key VARCHAR(255) NULL,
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
CREATE TABLE IF NOT EXISTS service_catalog (
    id CHAR(36) NOT NULL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    duration_minutes INT NOT NULL,
    price_vnd BIGINT NOT NULL,
    required_skill VARCHAR(120) NOT NULL,
    preferred_job VARCHAR(30) NULL,
    active BOOLEAN NOT NULL,
    service_group VARCHAR(30) NOT NULL,
    CONSTRAINT uq_catalog_group_name UNIQUE (service_group, name),
    CONSTRAINT ck_catalog_group CHECK (service_group IN ('PERSONAL_CARE', 'DAILY_LIVING', 'EMOTIONAL_SUPPORT', 'OUTSIDE_SUPPORT')),
    CONSTRAINT ck_catalog_duration CHECK (duration_minutes BETWEEN 1 AND 1440),
    CONSTRAINT ck_catalog_price CHECK (price_vnd >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO service_catalog
    (id, code, service_group, name, price_vnd, duration_minutes, description, required_skill, preferred_job, active)
SELECT UUID(), seed.code, seed.service_group, seed.name, seed.price_vnd, seed.duration_minutes,
    seed.description, seed.name, seed.code, TRUE
FROM (
    SELECT 'BATHING' AS code, 'PERSONAL_CARE' AS service_group, 'Hỗ trợ vệ sinh cá nhân' AS name, 100000 AS price_vnd, 60 AS duration_minutes, 'Hỗ trợ tắm rửa, thay quần áo và vệ sinh cá nhân thông thường.' AS description
    UNION ALL SELECT 'MEAL_ASSISTANCE', 'PERSONAL_CARE', 'Hỗ trợ ăn uống', 60000, 30, 'Hỗ trợ người cao tuổi ăn uống theo nhu cầu và hướng dẫn chăm sóc.'
    UNION ALL SELECT 'MOBILITY_ASSISTANCE', 'PERSONAL_CARE', 'Hỗ trợ vận động và di chuyển', 100000, 60, 'Hỗ trợ đi lại, vận động nhẹ và di chuyển an toàn.'
    UNION ALL SELECT 'MEDICATION_REMINDER', 'PERSONAL_CARE', 'Nhắc nhở uống thuốc', 50000, 30, 'Nhắc người cao tuổi uống thuốc theo lịch có sẵn, không tự kê đơn hoặc thay đổi liều lượng.'
    UNION ALL SELECT 'HOUSE_CLEANING', 'DAILY_LIVING', 'Dọn dẹp không gian sinh hoạt', 150000, 120, 'Hỗ trợ vệ sinh phòng ở và khu vực sinh hoạt.'
    UNION ALL SELECT 'MEAL_PREPARATION', 'DAILY_LIVING', 'Chuẩn bị bữa ăn', 90000, 60, 'Hỗ trợ chuẩn bị và nấu bữa ăn.'
    UNION ALL SELECT 'GROCERY_SHOPPING', 'DAILY_LIVING', 'Đi chợ và mua nhu yếu phẩm', 80000, 60, 'Hỗ trợ mua thực phẩm và đồ dùng thiết yếu, không bao gồm tiền mua hàng.'
    UNION ALL SELECT 'COMPANIONSHIP', 'EMOTIONAL_SUPPORT', 'Đồng hành và trò chuyện', 80000, 60, 'Trò chuyện, đọc sách và tham gia các hoạt động giải trí nhẹ nhàng.'
    UNION ALL SELECT 'MEDICAL_ESCORT', 'OUTSIDE_SUPPORT', 'Hỗ trợ đi khám bệnh', 250000, 180, 'Đồng hành khi đi khám, không bao gồm viện phí, thuốc và chi phí phương tiện.'
    UNION ALL SELECT 'TRAVEL_COMPANION', 'OUTSIDE_SUPPORT', 'Đồng hành đi dạo và đi chơi', 160000, 120, 'Hỗ trợ người cao tuổi tham gia các hoạt động bên ngoài phù hợp.'
) AS seed
WHERE NOT EXISTS (
    SELECT 1 FROM service_catalog AS existing
    WHERE existing.code = seed.code OR existing.preferred_job = seed.code
       OR (existing.service_group = seed.service_group AND existing.name = seed.name)
);

CREATE TABLE service_requests (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    smartwatch_id CHAR(36) NULL,
    family_member_id CHAR(36) NULL,
    manager_id CHAR(36) NULL,
    caregiver_id CHAR(36) NULL,
    service_name VARCHAR(120) NOT NULL,
    elder_voice_transcript TEXT NULL,
    requested_time DATETIME NOT NULL,
    catalog_service_id CHAR(36) NULL,
    scheduled_end DATETIME NULL,
    booked_price_vnd BIGINT NULL,
    paid_at DATETIME NULL,
    assigned_at DATETIME NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT_WAITING_FAMILY',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    service_address TEXT NULL,
    draft_version BIGINT NOT NULL DEFAULT 0,
    family_decided_at DATETIME NULL,
    family_rejection_reason VARCHAR(500) NULL,
    watch_rejection_seen_at DATETIME NULL,
    matching_state VARCHAR(24) NOT NULL DEFAULT 'NOT_STARTED',
    matching_round INT NOT NULL DEFAULT 0,
    matching_failures INT NOT NULL DEFAULT 0,
    matching_reason VARCHAR(100) NULL,
    booking_confirmed_at DATETIME NULL,
    matching_stage INT NOT NULL DEFAULT 0,
    matching_next_at DATETIME NULL,
    matching_warning_due_at DATETIME NULL,
    matching_warned_at DATETIME NULL,
    matching_failed_at DATETIME NULL,
    KEY ix_request_matching (matching_state, status, requested_time),
    checked_in_at DATETIME(6) NULL,
    check_in_category VARCHAR(12) NULL,
    late_check_in_reason VARCHAR(500) NULL,
    care_progress VARCHAR(1000) NULL,
    checked_out_at DATETIME(6) NULL,
    check_out_category VARCHAR(12) NULL,
    early_check_out_reason TEXT NULL,
    care_report JSON NULL,
    KEY idx_service_requests_status (status),
    KEY ix_service_request_caregiver_schedule (caregiver_id, status, requested_time),
    CONSTRAINT fk_service_request_catalog FOREIGN KEY (catalog_service_id) REFERENCES service_catalog (id),
    CONSTRAINT fk_service_requests_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_service_requests_watch
        FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL,
    CONSTRAINT fk_service_requests_family
        FOREIGN KEY (family_member_id) REFERENCES guardian(id) ON DELETE SET NULL,
    CONSTRAINT fk_service_requests_manager
        FOREIGN KEY (manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT fk_service_requests_caregiver
        FOREIGN KEY (caregiver_id) REFERENCES caregivers(id) ON DELETE SET NULL,
    CONSTRAINT chk_service_requests_status
        CHECK (status IN ('DRAFT_WAITING_FAMILY', 'FAMILY_APPROVED', 'FAMILY_REJECTED', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED', 'NOT_PERFORMED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 14. BẢNG SERVER_MAINTENANCES (Nhật ký Admin bảo trì Server & Hệ thống)
-- =============================================================================
CREATE TABLE caregiver_job_reviews (
    booking_id CHAR(36) NOT NULL,
    stars TINYINT NOT NULL,
    comment VARCHAR(500) NULL,
    reviewed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (booking_id),
    CONSTRAINT fk_job_review_booking FOREIGN KEY (booking_id) REFERENCES service_requests(id) ON DELETE CASCADE,
    CONSTRAINT chk_job_review_stars CHECK (stars BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE booking_payment_attempts (
    id CHAR(36) NOT NULL PRIMARY KEY,
    request_id CHAR(36) NOT NULL,
    amount_vnd BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    resolved_at DATETIME(6) NULL,
    KEY ix_booking_payment_latest (request_id, created_at, id),
    CONSTRAINT fk_booking_payment_request FOREIGN KEY (request_id) REFERENCES service_requests(id),
    CHECK (amount_vnd > 0),
    CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'EXPIRED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE matching_locations (
    address_key VARCHAR(500) NOT NULL PRIMARY KEY,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    approximate BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (latitude BETWEEN -90 AND 90),
    CHECK (longitude BETWEEN -180 AND 180)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE assignment_offers (
    id CHAR(36) NOT NULL PRIMARY KEY,
    request_id CHAR(36) NOT NULL,
    caregiver_id CHAR(36) NOT NULL,
    round INT NOT NULL,
    state VARCHAR(20) NOT NULL,
    offered_at DATETIME NOT NULL,
    expires_at DATETIME NOT NULL,
    responded_at DATETIME NULL,
    preference_points INT NOT NULL,
    specialty_points INT NOT NULL,
    experience_points INT NOT NULL,
    distance_points DOUBLE NOT NULL,
    distance_km DOUBLE NULL,
    estimated_distance BOOLEAN NOT NULL,
    UNIQUE KEY uq_offer_round_caregiver (request_id, round, caregiver_id),
    KEY ix_offer_expiry (state, expires_at),
    KEY ix_offer_inbox (caregiver_id, state, expires_at),
    CONSTRAINT fk_offer_request FOREIGN KEY (request_id) REFERENCES service_requests(id),
    CONSTRAINT fk_offer_caregiver FOREIGN KEY (caregiver_id) REFERENCES caregivers(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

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
-- 14B. BẢNG DEVICE_REQUESTS (Yêu cầu hỗ trợ thiết bị hỏng/lỗi từ Người giám hộ tới Admin)
-- =============================================================================
CREATE TABLE device_requests (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    family_member_id CHAR(36) NOT NULL,
    device_type VARCHAR(30) NOT NULL DEFAULT 'CAMERA',
    issue_summary VARCHAR(255) NULL,
    description TEXT NOT NULL,
    contact_phone VARCHAR(20) NULL,
    elder_address TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    handled_by_admin_id CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_device_requests_status_created (status, created_at DESC),
    KEY idx_device_requests_elder (elder_id),
    KEY idx_device_requests_family (family_member_id),
    CONSTRAINT fk_device_requests_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_device_requests_family
        FOREIGN KEY (family_member_id) REFERENCES guardian(id) ON DELETE CASCADE,
    CONSTRAINT fk_device_requests_admin
        FOREIGN KEY (handled_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_device_requests_type CHECK (device_type IN ('CAMERA', 'SMARTWATCH', 'BOTH', 'OTHER')),
    CONSTRAINT chk_device_requests_status CHECK (status IN ('PENDING', 'RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 14C. BẢNG WEBSITE_SETTINGS (Cấu hình nền tảng Website do Admin quản lý)
-- =============================================================================
CREATE TABLE website_settings (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    site_name VARCHAR(160) NOT NULL DEFAULT 'CareNest — Cổng Quản trị & Trực Camera',
    language_tz VARCHAR(60) NOT NULL DEFAULT 'Tiếng Việt (UTC+07:00)',
    maintenance_mode BOOLEAN NOT NULL DEFAULT FALSE,
    auto_refresh BOOLEAN NOT NULL DEFAULT TRUE,
    fall_alert_push BOOLEAN NOT NULL DEFAULT TRUE,
    family_parallel_alert BOOLEAN NOT NULL DEFAULT TRUE,
    auto_dispatch_caregiver BOOLEAN NOT NULL DEFAULT TRUE,
    ai_confidence_threshold VARCHAR(40) NOT NULL DEFAULT '88% (Khuyên dùng)',
    two_factor_required BOOLEAN NOT NULL DEFAULT TRUE,
    camera_access_audit BOOLEAN NOT NULL DEFAULT TRUE,
    announcement_banner TEXT NULL,
    updated_by_admin_id CHAR(36) NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_website_settings_admin
        FOREIGN KEY (updated_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 14D. BẢNG SYSTEM_UPDATES (Quản lý bản cập nhật & triển khai hệ thống)
-- =============================================================================
CREATE TABLE system_updates (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    version_tag VARCHAR(40) NOT NULL,
    title VARCHAR(160) NOT NULL,
    environment VARCHAR(30) NOT NULL DEFAULT 'PRODUCTION',
    changelog TEXT NOT NULL,
    deployment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    deployed_by_admin_id CHAR(36) NULL,
    deployed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_system_updates_created (created_at DESC),
    CONSTRAINT fk_system_updates_admin
        FOREIGN KEY (deployed_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_system_updates_env CHECK (environment IN ('PRODUCTION', 'STAGING', 'MOBILE', 'WATCH')),
    CONSTRAINT chk_system_updates_status CHECK (deployment_status IN ('PENDING', 'DEPLOYING', 'DEPLOYED', 'ROLLED_BACK'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 14E. BẢNG DATABASE_BACKUPS (Sao lưu & Khôi phục CSDL MySQL)
-- =============================================================================
CREATE TABLE database_backups (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    backup_name VARCHAR(160) NOT NULL,
    backup_type VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    file_size_bytes BIGINT NOT NULL DEFAULT 0,
    table_count INT NOT NULL DEFAULT 0,
    total_rows BIGINT NOT NULL DEFAULT 0,
    checksum VARCHAR(64) NOT NULL,
    snapshot_json LONGTEXT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    created_by_admin_id CHAR(36) NULL,
    restored_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_database_backups_created (created_at DESC),
    CONSTRAINT fk_database_backups_admin
        FOREIGN KEY (created_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_database_backups_type CHECK (backup_type IN ('MANUAL', 'SCHEDULED', 'PRE_UPDATE')),
    CONSTRAINT chk_database_backups_status CHECK (status IN ('COMPLETED', 'RESTORED', 'FAILED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 14A. BẢNG API_KEYS (Admin quản lý API Keys hệ thống & tích hợp)
-- =============================================================================
CREATE TABLE api_keys (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    name VARCHAR(120) NOT NULL,
    provider VARCHAR(40) NOT NULL DEFAULT 'CUSTOM',
    key_prefix VARCHAR(24) NOT NULL,
    key_mask VARCHAR(40) NOT NULL,
    key_hash VARCHAR(128) NOT NULL,
    secret_ciphertext TEXT NULL,
    scope VARCHAR(60) NOT NULL DEFAULT 'ALL',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    last_test_status VARCHAR(30) NULL,
    last_test_message VARCHAR(255) NULL,
    last_tested_at DATETIME NULL,
    created_by_admin_id CHAR(36) NULL,
    last_used_at DATETIME NULL,
    revoked_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_api_keys_status (status),
    KEY idx_api_keys_provider_status (provider, status),
    CONSTRAINT fk_api_keys_admin
        FOREIGN KEY (created_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_api_keys_status CHECK (status IN ('ACTIVE', 'REVOKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 14B. BẢNG SYSTEM_AUDIT_LOGS (Nhật ký thao tác toàn hệ thống cho Admin)
-- =============================================================================
CREATE TABLE system_audit_logs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    actor_id CHAR(36) NULL,
    actor_role VARCHAR(30) NULL,
    actor_name VARCHAR(120) NULL,
    action VARCHAR(80) NOT NULL,
    http_method VARCHAR(10) NOT NULL,
    endpoint VARCHAR(255) NOT NULL,
    resource_type VARCHAR(60) NULL,
    resource_id VARCHAR(64) NULL,
    details TEXT NULL,
    ip_address VARCHAR(64) NULL,
    status_code INT NOT NULL DEFAULT 200,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_audit_logs_created_at (created_at DESC),
    KEY idx_audit_logs_actor_role (actor_role, created_at DESC)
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
    resolution_note TEXT NULL,
    resolved_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_feedbacks_category_status (category, status),
    CONSTRAINT fk_feedbacks_admin
        FOREIGN KEY (handled_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT fk_feedbacks_manager
        FOREIGN KEY (handled_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT chk_feedbacks_category CHECK (category IN ('AI', 'SYSTEM', 'CAREGIVER')),
    CONSTRAINT chk_feedbacks_sender CHECK (sender_type IN ('FAMILY_MEMBER', 'ELDER', 'CAREGIVER', 'STAFF')),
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
-- 17. BẢNG AI_VOICE_PROFILES (Danh mục giọng đọc Google Cloud TTS cho Watch)
-- =============================================================================
CREATE TABLE ai_voice_profiles (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    code VARCHAR(64) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    language_code VARCHAR(16) NOT NULL DEFAULT 'vi-VN',
    region VARCHAR(20) NOT NULL DEFAULT 'NORTH',
    gender VARCHAR(10) NOT NULL DEFAULT 'FEMALE',
    provider_voice_id VARCHAR(120) NOT NULL,
    default_speech_rate DECIMAL(4, 2) NOT NULL DEFAULT 0.90,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_voice_profiles_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 18. BẢNG AI_PROMPT_TEMPLATES (Mẫu nhân cách & safety guardrails cho AI Watch)
-- =============================================================================
CREATE TABLE ai_prompt_templates (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    code VARCHAR(64) NOT NULL,
    name VARCHAR(120) NOT NULL,
    style_category VARCHAR(40) NOT NULL DEFAULT 'FAMILY_WARM',
    system_prompt TEXT NOT NULL,
    safety_guardrails TEXT NOT NULL,
    sample_greeting VARCHAR(255) NOT NULL,
    model_name VARCHAR(80) NOT NULL DEFAULT 'gemini-2.5-flash',
    temperature DECIMAL(3, 2) NOT NULL DEFAULT 0.60,
    current_version INT NOT NULL DEFAULT 1,
    status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    updated_by_admin_id CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_prompt_templates_code (code),
    CONSTRAINT fk_ai_templates_admin
        FOREIGN KEY (updated_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 19. BẢNG AI_COMPANION_SETTINGS (UC-21: Cấu hình Bạn đồng hành AI theo Elder)
-- =============================================================================
CREATE TABLE ai_companion_settings (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    prompt_template_id CHAR(36) NOT NULL,
    voice_profile_id CHAR(36) NOT NULL,
    companion_name VARCHAR(60) NOT NULL DEFAULT 'An Nhiên',
    elder_honorific VARCHAR(40) NOT NULL DEFAULT 'Bố',
    ai_self_pronoun VARCHAR(40) NOT NULL DEFAULT 'Con',
    speech_rate DECIMAL(4, 2) NOT NULL DEFAULT 0.90,
    volume_level INT NOT NULL DEFAULT 85,
    mic_sensitivity VARCHAR(16) NOT NULL DEFAULT 'HIGH',
    wake_word_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    quiet_hours_start TIME NOT NULL DEFAULT '22:00:00',
    quiet_hours_end TIME NOT NULL DEFAULT '06:30:00',
    custom_family_instructions TEXT NULL,
    auto_escalate_distress BOOLEAN NOT NULL DEFAULT TRUE,
    config_version INT NOT NULL DEFAULT 1,
    updated_by_family_id CHAR(36) NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_settings_elder (elder_id),
    CONSTRAINT fk_ai_settings_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_settings_template
        FOREIGN KEY (prompt_template_id) REFERENCES ai_prompt_templates(id),
    CONSTRAINT fk_ai_settings_voice
        FOREIGN KEY (voice_profile_id) REFERENCES ai_voice_profiles(id),
    CONSTRAINT fk_ai_settings_family
        FOREIGN KEY (updated_by_family_id) REFERENCES guardian(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 20. BẢNG AI_COMPANION_SESSIONS (UC-22: Phiên trò chuyện giọng nói trên Watch)
-- =============================================================================
CREATE TABLE ai_companion_sessions (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    smartwatch_id CHAR(36) NULL,
    trigger_type VARCHAR(30) NOT NULL DEFAULT 'MANUAL_PTT',
    applied_template_id CHAR(36) NULL,
    applied_config_version INT NOT NULL DEFAULT 1,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    turn_count INT NOT NULL DEFAULT 0,
    overall_sentiment VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN',
    summary_text TEXT NULL,
    safety_escalated BOOLEAN NOT NULL DEFAULT FALSE,
    emergency_alert_id CHAR(36) NULL,
    started_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ended_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_ai_sessions_elder_started (elder_id, started_at DESC),
    CONSTRAINT fk_ai_sessions_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_sessions_watch
        FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL,
    CONSTRAINT fk_ai_sessions_alert
        FOREIGN KEY (emergency_alert_id) REFERENCES emergency_alerts(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 21. BẢNG AI_CONVERSATION_TURNS (Từng lượt hội thoại trong phiên AI Watch)
-- =============================================================================
CREATE TABLE ai_conversation_turns (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    session_id CHAR(36) NOT NULL,
    turn_index INT NOT NULL,
    speaker VARCHAR(20) NOT NULL,
    transcript_text TEXT NOT NULL,
    detected_intent VARCHAR(64) NULL,
    safety_flag VARCHAR(30) NOT NULL DEFAULT 'NONE',
    total_latency_ms INT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_turns_session_idx (session_id, turn_index),
    CONSTRAINT fk_ai_turns_session
        FOREIGN KEY (session_id) REFERENCES ai_companion_sessions(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 21B. BẢNG PERMISSIONS (Danh mục quyền cố định gắn với từng trang Web của Staff & Manager)
-- =============================================================================
CREATE TABLE permissions (
    code VARCHAR(60) NOT NULL,
    role_code VARCHAR(30) NOT NULL,
    page_path VARCHAR(120) NOT NULL,
    page_title VARCHAR(120) NOT NULL,
    description VARCHAR(255) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY (code),
    UNIQUE KEY uk_permissions_role_path (role_code, page_path),
    CONSTRAINT chk_permissions_role CHECK (role_code IN ('MANAGER', 'STAFF'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- 22. BẢNG ROLE_PERMISSIONS (UC-43: Quản lý Vai trò & Phân quyền động của Admin)
-- =============================================================================
CREATE TABLE role_permissions (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    role_code VARCHAR(30) NOT NULL,
    display_name VARCHAR(120) NOT NULL,
    portal VARCHAR(40) NOT NULL,
    summary TEXT NOT NULL,
    allowed_permissions JSON NOT NULL,
    restricted_permissions JSON NOT NULL,
    updated_by_admin_id CHAR(36) NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permissions_code (role_code),
    CONSTRAINT fk_role_permissions_admin
        FOREIGN KEY (updated_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_role_permissions_code CHECK (role_code IN ('ADMIN', 'MANAGER', 'STAFF', 'FAMILY_MEMBER', 'CAREGIVER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- =============================================================================
-- DỮ LIỆU MẪU PHỤC VỤ DEMO ĐỒ ÁN (SEED DATA CHO MYSQL)
-- =============================================================================
-- Mật khẩu mặc định của tất cả tài khoản mẫu bên dưới: 12345678
INSERT INTO admins (id, password_hash, full_name, phone)
VALUES ('a0000000-0000-0000-0000-000000000001', '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke', 'Nguyễn Quản Trị', '0901000111');

INSERT INTO staffs (id, staff_code, created_by_admin_id, password_hash, full_name, phone, work_shift, monitoring_zone, emergency_skills, max_concurrent_elders, is_online_on_duty)
VALUES ('b0000000-0000-0000-0000-000000000001', 'STF-B000', 'a0000000-0000-0000-0000-000000000001', '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke', 'Trần Minh Trực', '0902000222', 'MORNING', 'Cụm Camera AI Trung tâm', 'Giám sát Camera AI, Xử lý SOS, Điều phối 115', 10, TRUE);

INSERT INTO managers (id, created_by_admin_id, password_hash, full_name, phone)
VALUES ('c0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke', 'Lê Thu Quản Lý', '0903000333');

INSERT INTO guardian (id, managed_by_admin_id, phone, password_hash, full_name)
VALUES ('d0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', '0912345678', '$2a$10$NOBESZtdrN4VCRYvIHAqBevLyarqVOeNw/ap2Y2M.vKMQdRqH02Ke', 'Nguyễn Quốc Hùng');

INSERT INTO elders (id, managed_by_manager_id, assigned_staff_id, full_name, date_of_birth, gender, relationship_with_family, home_address, medical_history_notes, local_emergency_phone)
VALUES ('e0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001',
        'Ông Nguyễn Văn An', '1948-05-15', 'MALE', 'Con trai', 'Số 18 Cầu Giấy, Hà Nội', 'Tiền sử tăng huyết áp, nguy cơ đột quỵ cao', '0912345678');

INSERT INTO elder_guardians (id, elder_id, family_member_id, relationship_with_elder, is_primary)
VALUES ('eg000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001', 'Con trai', TRUE);

INSERT INTO cameras (id, elder_id, serial_number, room_name, stream_rtsp_or_webrtc_url)
VALUES ('f0000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', 'CAM-AI-HN-001', 'Phòng khách', 'webrtc://stream.eldercare.vn/live/cam-001');

INSERT INTO smartwatches (id, elder_id, serial_number, battery_percent, min_heart_rate_setup, max_heart_rate_setup, min_spo2_setup, companion_role_title, companion_questions)
VALUES ('10000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', 'WATCH-AI-HN-001', 88, 50, 100, 94, 'Con trai Quốc Hùng',
        JSON_ARRAY('Hôm nay bố ăn cơm trưa có ngon miệng không?', 'Chiều nay bố có thấy mỏi vai hay chóng mặt không?', 'Cây trà hoa vàng ngoài sân nay nở hoa chưa bố?'));

INSERT INTO reminders (id, elder_id, smartwatch_id, family_member_id, reminder_title, voice_prompt_text, remind_time)
VALUES ('20000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001',
        'Uống thuốc huyết áp sáng', 'Bố ơi 8 giờ sáng rồi, bố nhớ uống 1 viên thuốc huyết áp sau ăn sáng nhé!', '08:00');

INSERT INTO ai_voice_profiles (id, code, display_name, language_code, region, gender, provider_voice_id, default_speech_rate)
VALUES
    ('50000000-0000-0000-0000-000000000001', 'vi_north_female_warm', 'Mai Linh (Nữ Miền Bắc - Ấm áp)', 'vi-VN', 'NORTH', 'FEMALE', 'vi-VN-Neural2-A', 0.90),
    ('50000000-0000-0000-0000-000000000002', 'vi_south_female_sweet', 'Thảo Vy (Nữ Miền Nam - Ngọt ngào)', 'vi-VN', 'SOUTH', 'FEMALE', 'vi-VN-Wavenet-C', 0.90);

INSERT INTO website_settings (id, site_name, updated_by_admin_id)
VALUES
    ('70000000-0000-0000-0000-000000000001', 'CareNest — Cổng Quản trị & Trực Camera', 'a0000000-0000-0000-0000-000000000001');

INSERT INTO system_updates (id, version_tag, title, environment, changelog, deployment_status, deployed_by_admin_id, deployed_at)
VALUES
    ('80000000-0000-0000-0000-000000000001', 'v2.4.0', 'Bản phát hành ổn định CareNest Platform', 'PRODUCTION',
     'Đồng bộ giám sát Camera AI, Smartwatch SOS và quản lý hồ sơ bệnh án.', 'DEPLOYED',
     'a0000000-0000-0000-0000-000000000001', CURRENT_TIMESTAMP);

INSERT INTO ai_prompt_templates (id, code, name, style_category, system_prompt, safety_guardrails, sample_greeting, current_version, status, is_default)
VALUES
    ('40000000-0000-0000-0000-000000000001', 'family_warm_default', 'Con cháu ân cần trong gia đình', 'FAMILY_WARM',
     'Bạn là {{companion_name}}, trợ lý giọng nói CareNest đóng vai {{ai_self_pronoun}} của {{elder_honorific}} ({{elder_name}}). Luôn xưng "{{ai_self_pronoun}}" và gọi người dùng là "{{elder_honorific}}". Trả lời tiếng Việt tự nhiên, ấm áp, ngắn gọn dưới 50 từ, dễ nghe trên đồng hồ thông minh. Ghi chú gia đình: {{family_instructions}}. Chỉ số mới nhất: {{health_snapshot}}.',
     'KHÔNG chẩn đoán bệnh hoặc kê đơn. Nếu phát hiện đau ngực, khó thở, chóng mặt nặng, té ngã: lập tức trấn an và thông báo sẽ báo ngay cho gia đình.',
     '{{ai_self_pronoun}} chào {{elder_honorific}}, hôm nay {{elder_honorific}} thấy trong người thế nào ạ?',
     1, 'PUBLISHED', TRUE);

INSERT INTO ai_companion_settings (id, elder_id, prompt_template_id, voice_profile_id, companion_name, elder_honorific, ai_self_pronoun, custom_family_instructions, updated_by_family_id)
VALUES
    ('30000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001',
     '40000000-0000-0000-0000-000000000001', '50000000-0000-0000-0000-000000000001',
     'An Nhiên', 'Bố', 'Con', 'Nhắc bố uống thuốc huyết áp lúc 8h sáng và uống đủ nước ấm.', 'd0000000-0000-0000-0000-000000000001');

INSERT INTO permissions (code, role_code, page_path, page_title, description, sort_order)
VALUES
    ('MANAGER_ELDERS', 'MANAGER', '/manager/elders', 'Người cao tuổi & SĐT Khẩn', 'Quản lý, tạo mới & chỉnh sửa tài khoản/hồ sơ Người cao tuổi và Liên hệ khẩn cấp (UC-05)', 1),
    ('MANAGER_STAFFS', 'MANAGER', '/manager/staffs', 'Quản lý Staff', 'Quản lý hồ sơ Monitoring Staff trực Camera AI (UC-37)', 2),
    ('MANAGER_SHIFTS', 'MANAGER', '/manager/shifts', 'Lịch ca trực', 'Lập lịch và điều phối ca trực 3 ca Sáng/Chiều/Đêm (UC-37)', 3),
    ('MANAGER_TEMPLATES', 'MANAGER', '/manager/templates', 'Mẫu câu hỏi xác minh', 'Quản lý bộ câu hỏi xác minh giọng nói AI trên Đồng hồ', 4),
    ('MANAGER_APPROVALS', 'MANAGER', '/manager/approvals', 'Phê duyệt hồ sơ', 'Xét duyệt hồ sơ tuyển dụng Người chăm sóc (UC-07)', 5),
    ('MANAGER_ASSIGNMENTS', 'MANAGER', '/manager/assignments', 'Phân công công việc', 'Theo dõi Staff theo ca và phân công yêu cầu dịch vụ Người chăm sóc', 6),
    ('MANAGER_DEVICES', 'MANAGER', '/manager/devices', 'Quản lý thiết bị', 'Liên kết & quản lý Camera AI và Smartwatch theo hồ sơ Người cao tuổi (UC-08)', 7),
    ('MANAGER_THRESHOLDS', 'MANAGER', '/manager/thresholds', 'Ngưỡng sức khỏe', 'Cấu hình ngưỡng nhịp tim & SpO2 cho Smartwatch (UC-13)', 8),
    ('MANAGER_PROFILES', 'MANAGER', '/manager/profiles', 'Hồ sơ chung', 'Xem tổng hợp hồ sơ Người cao tuổi, Staff và Người chăm sóc', 9),
    ('MANAGER_FEEDBACK', 'MANAGER', '/manager/feedback', 'Feedback Caregiver', 'Tiếp nhận & xử lý phản hồi về chất lượng Người chăm sóc', 10),
    ('MANAGER_IMPORT', 'MANAGER', '/manager/import', 'Nhập Excel', 'Nhập dữ liệu danh sách từ tệp Excel', 11),
    ('STAFF_ALERTS', 'STAFF', '/staff', 'Cảnh báo AI & SOS', 'Giám sát luồng Camera, cảnh báo SOS từ Đồng hồ AI và xử lý sự cố (UC-16, UC-17, UC-18)', 1),
    ('STAFF_BRIEFING', 'STAFF', '/staff/briefing', 'Họp ca & Bàn giao', 'Lập, xem và xác nhận biên bản họp ca & bàn giao ca trực', 2),
    ('STAFF_FAMILIES', 'STAFF', '/staff/families', 'Hộ được phân công', 'Xem danh sách hộ Người cao tuổi & SĐT khẩn cấp được phân công', 3);

INSERT INTO role_permissions (id, role_code, display_name, portal, summary, allowed_permissions, restricted_permissions, updated_by_admin_id)
VALUES
    ('60000000-0000-0000-0000-000000000001', 'ADMIN', 'Admin · Quản trị hệ thống', 'Web Portal',
     'Quản lý tài khoản Staff & Manager cùng toàn hệ thống, cấu hình phân quyền vai trò, bảo trì Server & API AI, tiếp nhận Feedback hệ thống/AI.',
     JSON_ARRAY('Tạo, chỉnh sửa, đổi vai trò và khóa/mở khóa tài khoản Staff & Manager', 'Chỉnh sửa phân quyền trang của Staff & Manager', 'Bảo trì Server & Cụm API AI', 'Tiếp nhận Feedback về AI & Hệ thống'),
     JSON_ARRAY('Không tự ý truy cập luồng Camera riêng tư của hộ gia đình', 'Không trực tiếp xử lý ca trực SOS thay Staff'),
     'a0000000-0000-0000-0000-000000000001'),
    ('60000000-0000-0000-0000-000000000002', 'MANAGER', 'Manager · Quản lý hồ sơ & Điều phối', 'Web Portal',
     'Quản lý & chỉnh sửa hồ sơ/tài khoản Người cao tuổi và liên hệ khẩn cấp, điều phối Staff & ca trực, quản lý thiết bị & ngưỡng sinh hiệu, xét duyệt Người chăm sóc.',
     JSON_ARRAY('MANAGER_ELDERS', 'MANAGER_STAFFS', 'MANAGER_SHIFTS', 'MANAGER_TEMPLATES', 'MANAGER_APPROVALS', 'MANAGER_ASSIGNMENTS', 'MANAGER_DEVICES', 'MANAGER_THRESHOLDS', 'MANAGER_PROFILES', 'MANAGER_FEEDBACK', 'MANAGER_IMPORT'),
     JSON_ARRAY('Không thay đổi cấu hình bảo trì Server & khóa tài khoản Admin', 'Không xem/quản lý biên bản họp ca nội bộ của Staff'),
     'a0000000-0000-0000-0000-000000000001'),
    ('60000000-0000-0000-0000-000000000003', 'STAFF', 'Monitoring Staff · Nhân viên trực Camera', 'Web Portal',
     'Chuyên trách giám sát Camera & Đồng hồ AI, xử lý sự cố SOS/xác minh giọng nói/gọi 115 và bàn giao biên bản họp ca.',
     JSON_ARRAY('STAFF_ALERTS', 'STAFF_BRIEFING', 'STAFF_FAMILIES'),
     JSON_ARRAY('Không tạo, chỉnh sửa hay xóa hồ sơ Người cao tuổi hoặc Người chăm sóc', 'Không truy cập hồ sơ ngoài danh sách hộ gia đình được phân công'),
     'a0000000-0000-0000-0000-000000000001'),
    ('60000000-0000-0000-0000-000000000004', 'FAMILY_MEMBER', 'Family Member · Người giám hộ', 'Mobile App',
     'Tài khoản Người giám hộ sử dụng Mobile App để theo dõi sức khỏe, Camera AI, Đồng hồ AI và nộp hồ sơ bệnh án cho Người cao tuổi.',
     JSON_ARRAY('Đăng ký tài khoản qua SĐT 10 số & xác thực OTP ngẫu nhiên', 'Tạo mới & chỉnh sửa hồ sơ Người cao tuổi, nộp hồ sơ bệnh án và SĐT khẩn cấp', 'Theo dõi chỉ số sinh tồn, cài đặt AI Companion và đặt lịch Người chăm sóc'),
     JSON_ARRAY('Không truy cập cổng quản trị Web', 'Không xem hồ sơ của gia đình khác'),
     'a0000000-0000-0000-0000-000000000001'),
    ('60000000-0000-0000-0000-000000000005', 'CAREGIVER', 'Caregiver · Đối tác Người chăm sóc', 'Mobile App',
     'Đăng ký đối tác Người chăm sóc tại nhà qua Mobile, nộp hồ sơ xác minh và nhận ca dịch vụ.',
     JSON_ARRAY('Đăng ký tài khoản Người chăm sóc qua SĐT 10 số & OTP ngẫu nhiên', 'Nộp hồ sơ chuyên môn và giấy tờ xác minh để Manager xét duyệt', 'Nhận và thực hiện yêu cầu dịch vụ chăm sóc tại nhà'),
     JSON_ARRAY('Không truy cập cổng quản trị Web hoặc Camera giám sát gia đình', 'Không tạo/chỉnh sửa hồ sơ Người cao tuổi'),
     'a0000000-0000-0000-0000-000000000001');

-- =============================================================================
-- 22. BẢNG DEVICE_INVENTORY (Kho 20 Camera + 20 Smartwatch cấp phát tự động)
-- =============================================================================
CREATE TABLE device_inventory (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    device_type VARCHAR(20) NOT NULL,
    serial_number VARCHAR(80) NOT NULL,
    model_name VARCHAR(80) NOT NULL DEFAULT 'CareNest Standard',
    inventory_status VARCHAR(20) NOT NULL DEFAULT 'IN_STOCK',
    assigned_elder_id CHAR(36) NULL,
    assigned_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_device_inventory_serial (serial_number),
    KEY idx_device_inventory_type_status (device_type, inventory_status),
    CONSTRAINT fk_device_inventory_elder
        FOREIGN KEY (assigned_elder_id) REFERENCES elders(id) ON DELETE SET NULL,
    CONSTRAINT chk_device_inventory_type CHECK (device_type IN ('CAMERA', 'SMARTWATCH')),
    CONSTRAINT chk_device_inventory_status CHECK (inventory_status IN ('IN_STOCK', 'ASSIGNED', 'MAINTENANCE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO device_inventory (id, device_type, serial_number, model_name, inventory_status)
VALUES
    (UUID(), 'CAMERA', 'CAM-AI-001', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-002', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-003', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-004', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-005', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-006', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-007', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-008', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-009', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-010', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-011', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-012', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-013', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-014', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-015', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-016', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-017', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-018', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-019', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'CAMERA', 'CAM-AI-020', 'CareNest Cam Pro 2K', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-001', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-002', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-003', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-004', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-005', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-006', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-007', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-008', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-009', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-010', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-011', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-012', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-013', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-014', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-015', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-016', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-017', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-018', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-019', 'CareNest Watch S2', 'IN_STOCK'),
    (UUID(), 'SMARTWATCH', 'WATCH-AI-020', 'CareNest Watch S2', 'IN_STOCK');

-- =============================================================================
-- 23. CÁC BẢNG HỖ TRỢ BỔ SUNG (Verification Templates, Dispatch Logs, Voice Support, Camera Recordings, Revenue)
-- =============================================================================
CREATE TABLE verification_question_templates (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    trigger_source VARCHAR(120) NOT NULL,
    title VARCHAR(150) NOT NULL,
    questions_json JSON NOT NULL,
    sort_order INT NOT NULL DEFAULT 1,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by_manager_id CHAR(36) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_vqt_source_order (trigger_source, sort_order),
    CONSTRAINT fk_vqt_manager
        FOREIGN KEY (created_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE emergency_dispatch_logs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    alert_id CHAR(36) NOT NULL,
    problem_solving_id CHAR(36) NULL,
    staff_id CHAR(36) NOT NULL,
    dispatch_hotline VARCHAR(30) NOT NULL DEFAULT '115',
    dispatch_unit VARCHAR(120) NULL,
    elder_address_snapshot TEXT NULL,
    symptoms_note TEXT NULL,
    guardian_name VARCHAR(120) NULL,
    guardian_phone VARCHAR(20) NULL,
    guardian_notified BOOLEAN NOT NULL DEFAULT FALSE,
    dispatch_status VARCHAR(30) NOT NULL DEFAULT 'DISPATCHED',
    dispatched_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_dispatch_alert_time (alert_id, dispatched_at DESC),
    KEY idx_dispatch_staff (staff_id),
    CONSTRAINT fk_dispatch_alert
        FOREIGN KEY (alert_id) REFERENCES emergency_alerts(id) ON DELETE CASCADE,
    CONSTRAINT fk_dispatch_ps
        FOREIGN KEY (problem_solving_id) REFERENCES problem_solvings(id) ON DELETE SET NULL,
    CONSTRAINT fk_dispatch_staff
        FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT chk_dispatch_status
        CHECK (dispatch_status IN ('DISPATCHED', 'ARRIVED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE voice_support_sessions (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    assigned_staff_id CHAR(36) NULL,
    handled_by_staff_id CHAR(36) NULL,
    session_status VARCHAR(20) NOT NULL DEFAULT 'REQUESTED',
    request_reason VARCHAR(500) NULL,
    summary_note TEXT NULL,
    escalated_alert_id CHAR(36) NULL,
    requested_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    accepted_at DATETIME NULL,
    ended_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_voice_support_elder (elder_id),
    KEY idx_voice_support_status (session_status),
    KEY idx_voice_support_staff (handled_by_staff_id),
    KEY idx_voice_support_requested_at (requested_at),
    CONSTRAINT fk_voice_support_elder
        FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_voice_support_assigned_staff
        FOREIGN KEY (assigned_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    CONSTRAINT fk_voice_support_handled_staff
        FOREIGN KEY (handled_by_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    CONSTRAINT fk_voice_support_escalated_alert
        FOREIGN KEY (escalated_alert_id) REFERENCES emergency_alerts(id) ON DELETE SET NULL,
    CONSTRAINT chk_voice_support_status
        CHECK (session_status IN ('REQUESTED', 'CONNECTED', 'COMPLETED', 'CANCELLED', 'ESCALATED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE voice_support_messages (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    session_id CHAR(36) NOT NULL,
    sender_role VARCHAR(20) NOT NULL,
    sender_name VARCHAR(150) NULL,
    message_text TEXT NOT NULL,
    audio_duration_sec INT NULL,
    audio_storage_path VARCHAR(500) NULL,
    audio_mime_type VARCHAR(64) NULL,
    audio_size_bytes INT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_voice_msg_session_created (session_id, created_at),
    CONSTRAINT fk_voice_msg_session
        FOREIGN KEY (session_id) REFERENCES voice_support_sessions(id) ON DELETE CASCADE,
    CONSTRAINT chk_voice_msg_sender_role
        CHECK (sender_role IN ('ELDER', 'STAFF', 'SYSTEM'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE camera_recordings (
    id CHAR(36) NOT NULL PRIMARY KEY,
    camera_id CHAR(36) NULL,
    elder_id CHAR(36) NULL,
    serial_number VARCHAR(80) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    mime_type VARCHAR(80) NOT NULL DEFAULT 'video/webm',
    duration_seconds INT NOT NULL DEFAULT 15,
    size_bytes BIGINT NOT NULL DEFAULT 0,
    trigger_type VARCHAR(20) NOT NULL DEFAULT 'AUTO',
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_cam_rec_serial_time (serial_number, recorded_at DESC),
    INDEX idx_cam_rec_elder_time (elder_id, recorded_at DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE package_policy_configs (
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

CREATE TABLE financial_transactions (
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

INSERT INTO verification_question_templates (id, trigger_source, title, questions_json, sort_order, is_active, created_by_manager_id)
VALUES
    ('f1000000-0000-0000-0000-000000000001', 'WATCH_SOS', 'Xác minh nhanh nút SOS khẩn cấp',
     JSON_ARRAY('Bác ơi, trạm trực CareNest nhận được tín hiệu SOS. Bác có đang tỉnh táo không?', 'Bác có bị ngã, đau ngực hay cần gọi cấp cứu 115 ngay không?'),
     1, TRUE, 'c0000000-0000-0000-0000-000000000001'),
    ('f1000000-0000-0000-0000-000000000002', 'CAMERA_STROKE', 'Xác minh dấu hiệu đột quỵ / té ngã từ Camera AI',
     JSON_ARRAY('Bác ơi, Camera phát hiện bác vừa ngã hoặc bất động. Bác có nghe rõ cháu nói không?', 'Bác có cử động được tay chân và thở bình thường không?'),
     2, TRUE, 'c0000000-0000-0000-0000-000000000001'),
    ('f1000000-0000-0000-0000-000000000003', 'WATCH_VITAL_VIOLATION', 'Xác minh chỉ số nhịp tim / SpO2 vượt ngưỡng',
     JSON_ARRAY('Bác ơi, đồng hồ báo nhịp tim hoặc SpO2 đang bất thường. Bác có thấy chóng mặt hay khó thở không?', 'Đồng hồ có đang đeo lỏng cổ tay không, bác thử ngồi nghỉ và đo lại nhé?'),
     3, TRUE, 'c0000000-0000-0000-0000-000000000001'),
    ('f1000000-0000-0000-0000-000000000004', 'NO_RESPONSE', 'Xác minh lại 1 lần khi không phản hồi Camera Check',
     JSON_ARRAY('Bác ơi, cháu gọi từ trung tâm CareNest, bác có nghe thấy tiếng từ đồng hồ không?', 'Nếu bác vẫn ổn, bác bấm nút TÔI ỔN màu xanh trên mặt đồng hồ giúp cháu nhé.'),
     4, TRUE, 'c0000000-0000-0000-0000-000000000001');
