-- =============================================================================
-- Flyway V1: Full elder_care_db schema + seed data (MySQL 8.0+)
-- =============================================================================

CREATE TABLE IF NOT EXISTS admins (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    username VARCHAR(50) NOT NULL,
    email VARCHAR(120) NOT NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_admins_username (username),
    UNIQUE KEY uk_admins_email (email),
    CONSTRAINT chk_admins_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS staffs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    created_by_admin_id CHAR(36) NULL,
    email VARCHAR(120) NOT NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    work_shift VARCHAR(20) NOT NULL DEFAULT 'MORNING',
    is_online_on_duty BOOLEAN NOT NULL DEFAULT FALSE,
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_staffs_email (email),
    CONSTRAINT fk_staffs_admin FOREIGN KEY (created_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_staffs_shift CHECK (work_shift IN ('MORNING', 'AFTERNOON', 'NIGHT')),
    CONSTRAINT chk_staffs_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS managers (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    created_by_admin_id CHAR(36) NULL,
    email VARCHAR(120) NOT NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_managers_email (email),
    CONSTRAINT fk_managers_admin FOREIGN KEY (created_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_managers_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS family_members (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    managed_by_admin_id CHAR(36) NULL,
    phone VARCHAR(20) NOT NULL,
    email VARCHAR(120) NULL,
    password_hash TEXT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    mobile_push_token TEXT NULL,
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_family_members_phone (phone),
    UNIQUE KEY uk_family_members_email (email),
    CONSTRAINT fk_family_members_admin FOREIGN KEY (managed_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT chk_family_members_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS elders (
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
    CONSTRAINT fk_elders_family FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE CASCADE,
    CONSTRAINT fk_elders_manager FOREIGN KEY (managed_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT fk_elders_staff FOREIGN KEY (assigned_staff_id) REFERENCES staffs(id) ON DELETE SET NULL,
    CONSTRAINT chk_elders_gender CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    CONSTRAINT chk_elders_status CHECK (profile_status IN ('ACTIVE', 'INACTIVE', 'PENDING_VERIFY'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS cameras (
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
    CONSTRAINT fk_cameras_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT chk_cameras_status CHECK (status IN ('ONLINE', 'OFFLINE', 'MAINTENANCE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS smartwatches (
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
    CONSTRAINT fk_smartwatches_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT chk_smartwatches_battery CHECK (battery_percent BETWEEN 0 AND 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS vital_records (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    smartwatch_id CHAR(36) NOT NULL,
    elder_id CHAR(36) NOT NULL,
    heart_rate INT NOT NULL,
    spo2 INT NOT NULL,
    is_violated BOOLEAN NOT NULL DEFAULT FALSE,
    measured_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_vital_records_elder_time (elder_id, measured_at DESC),
    CONSTRAINT fk_vital_records_watch FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE CASCADE,
    CONSTRAINT fk_vital_records_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT chk_vital_hr CHECK (heart_rate BETWEEN 0 AND 300),
    CONSTRAINT chk_vital_spo2 CHECK (spo2 BETWEEN 0 AND 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS emergency_alerts (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    elder_id CHAR(36) NOT NULL,
    camera_id CHAR(36) NULL,
    smartwatch_id CHAR(36) NULL,
    trigger_source VARCHAR(30) NOT NULL,
    watch_voice_asked BOOLEAN NOT NULL DEFAULT FALSE,
    elder_responded_on_watch BOOLEAN NOT NULL DEFAULT FALSE,
    snapshot_clip_url TEXT NULL,
    alert_status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_alerts_status_created (alert_status, created_at DESC),
    KEY idx_alerts_elder (elder_id),
    CONSTRAINT fk_alerts_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_alerts_camera FOREIGN KEY (camera_id) REFERENCES cameras(id) ON DELETE SET NULL,
    CONSTRAINT fk_alerts_watch FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL,
    CONSTRAINT chk_alerts_source CHECK (trigger_source IN ('CAMERA_STROKE', 'WATCH_VITAL_VIOLATION', 'WATCH_SOS')),
    CONSTRAINT chk_alerts_status CHECK (alert_status IN ('NEW', 'PROCESSING', 'RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS problem_solvings (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    alert_id CHAR(36) NOT NULL,
    staff_id CHAR(36) NOT NULL,
    confirm_questions JSON NULL,
    elder_confirm_reply TEXT NULL,
    action_taken VARCHAR(40) NOT NULL DEFAULT 'VERIFYING',
    emergency_dispatched BOOLEAN NOT NULL DEFAULT FALSE,
    family_contacted BOOLEAN NOT NULL DEFAULT FALSE,
    resolution_note TEXT NULL,
    solving_status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    solved_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_problem_solvings_alert (alert_id),
    KEY idx_problem_solvings_staff (staff_id),
    CONSTRAINT fk_problem_solvings_alert FOREIGN KEY (alert_id) REFERENCES emergency_alerts(id) ON DELETE CASCADE,
    CONSTRAINT fk_problem_solvings_staff FOREIGN KEY (staff_id) REFERENCES staffs(id) ON DELETE CASCADE,
    CONSTRAINT chk_problem_solvings_action CHECK (action_taken IN ('VERIFYING', 'FALSE_ALARM', 'DISPATCH_AMBULANCE', 'FIRST_AID_GUIDE')),
    CONSTRAINT chk_problem_solvings_status CHECK (solving_status IN ('IN_PROGRESS', 'RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS reminders (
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
    CONSTRAINT fk_reminders_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_reminders_watch FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE CASCADE,
    CONSTRAINT fk_reminders_family FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS caregivers (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    approved_by_manager_id CHAR(36) NULL,
    phone VARCHAR(20) NOT NULL,
    email VARCHAR(120) NULL,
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
    UNIQUE KEY uk_caregivers_email (email),
    CONSTRAINT fk_caregivers_manager FOREIGN KEY (approved_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT chk_caregivers_recruitment CHECK (recruitment_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_caregivers_status CHECK (account_status IN ('ACTIVE', 'LOCKED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS caregiver_docs (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    caregiver_id CHAR(36) NOT NULL,
    doc_type VARCHAR(30) NOT NULL,
    file_url TEXT NOT NULL,
    verify_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    uploaded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_caregiver_docs_cg (caregiver_id),
    CONSTRAINT fk_caregiver_docs_caregiver FOREIGN KEY (caregiver_id) REFERENCES caregivers(id) ON DELETE CASCADE,
    CONSTRAINT chk_caregiver_docs_type CHECK (doc_type IN ('CERTIFICATE', 'CRIMINAL_RECORD', 'CV', 'LABOR_CONTRACT')),
    CONSTRAINT chk_caregiver_docs_verify CHECK (verify_status IN ('PENDING', 'APPROVED', 'REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS service_requests (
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
    CONSTRAINT fk_service_requests_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_service_requests_watch FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL,
    CONSTRAINT fk_service_requests_family FOREIGN KEY (family_member_id) REFERENCES family_members(id) ON DELETE CASCADE,
    CONSTRAINT fk_service_requests_manager FOREIGN KEY (manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT fk_service_requests_caregiver FOREIGN KEY (caregiver_id) REFERENCES caregivers(id) ON DELETE SET NULL,
    CONSTRAINT chk_service_requests_status CHECK (status IN ('DRAFT_WAITING_FAMILY', 'FAMILY_APPROVED', 'FAMILY_REJECTED', 'ASSIGNED', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS server_maintenances (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    admin_id CHAR(36) NOT NULL,
    server_module VARCHAR(40) NOT NULL,
    action_title VARCHAR(200) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    technical_log TEXT NULL,
    performed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_maintenances_admin FOREIGN KEY (admin_id) REFERENCES admins(id) ON DELETE CASCADE,
    CONSTRAINT chk_maintenances_module CHECK (server_module IN ('WEB_PORTAL', 'STREAM_SERVER', 'AI_ENGINE', 'DATABASE')),
    CONSTRAINT chk_maintenances_status CHECK (status IN ('SCHEDULED', 'IN_PROGRESS', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS feedbacks (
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
    CONSTRAINT fk_feedbacks_admin FOREIGN KEY (handled_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL,
    CONSTRAINT fk_feedbacks_manager FOREIGN KEY (handled_by_manager_id) REFERENCES managers(id) ON DELETE SET NULL,
    CONSTRAINT chk_feedbacks_category CHECK (category IN ('AI', 'SYSTEM', 'CAREGIVER')),
    CONSTRAINT chk_feedbacks_sender CHECK (sender_type IN ('FAMILY_MEMBER', 'CAREGIVER', 'STAFF')),
    CONSTRAINT chk_feedbacks_status CHECK (status IN ('NEW', 'REVIEWED', 'RESOLVED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Seed dữ liệu mẫu demo
INSERT IGNORE INTO admins (id, username, email, password_hash, full_name, phone)
VALUES ('a0000000-0000-0000-0000-000000000001', 'sysadmin', 'admin@eldercare.vn', '$2b$10$demoHashAdmin', 'Nguyễn Quản Trị', '0901000111');

INSERT IGNORE INTO staffs (id, created_by_admin_id, email, password_hash, full_name, phone, work_shift, is_online_on_duty)
VALUES ('b0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', 'staff.cam1@eldercare.vn', '$2b$10$demoHashStaff', 'Trần Minh Trực', '0902000222', 'MORNING', TRUE);

INSERT IGNORE INTO managers (id, created_by_admin_id, email, password_hash, full_name, phone)
VALUES ('c0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', 'manager1@eldercare.vn', '$2b$10$demoHashMgr', 'Lê Thu Quản Lý', '0903000333');

INSERT IGNORE INTO family_members (id, managed_by_admin_id, phone, email, password_hash, full_name)
VALUES ('d0000000-0000-0000-0000-000000000001', 'a0000000-0000-0000-0000-000000000001', '0912345678', 'hung.nguyen@gmail.com', '$2b$10$demoHashFam', 'Nguyễn Quốc Hùng');

INSERT IGNORE INTO elders (id, family_member_id, managed_by_manager_id, assigned_staff_id, full_name, date_of_birth, gender, relationship_with_family, home_address, medical_history_notes, local_emergency_phone)
VALUES ('e0000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001', 'c0000000-0000-0000-0000-000000000001', 'b0000000-0000-0000-0000-000000000001',
        'Nguyễn Văn An', '1948-05-15', 'MALE', 'Bố ruột', 'Số 18 Cầu Giấy, Hà Nội', 'Tiền sử tăng huyết áp, nguy cơ đột quỵ cao', '115');

INSERT IGNORE INTO cameras (id, elder_id, serial_number, room_name, stream_rtsp_or_webrtc_url)
VALUES ('f0000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', 'CAM-AI-HN-001', 'Phòng khách', 'webrtc://stream.eldercare.vn/live/cam-001');

INSERT IGNORE INTO smartwatches (id, elder_id, serial_number, battery_percent, min_heart_rate_setup, max_heart_rate_setup, min_spo2_setup, companion_role_title, companion_questions)
VALUES ('10000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', 'WATCH-AI-HN-001', 88, 55, 110, 94, 'Con trai Quốc Hùng',
        JSON_ARRAY('Hôm nay bố ăn cơm trưa có ngon miệng không?', 'Chiều nay bố có thấy mỏi vai hay chóng mặt không?', 'Cây trà hoa vàng ngoài sân nay nở hoa chưa bố?'));

INSERT IGNORE INTO reminders (id, elder_id, smartwatch_id, family_member_id, reminder_title, voice_prompt_text, remind_time)
VALUES ('20000000-0000-0000-0000-000000000001', 'e0000000-0000-0000-0000-000000000001', '10000000-0000-0000-0000-000000000001', 'd0000000-0000-0000-0000-000000000001',
        'Uống thuốc huyết áp sáng', 'Bố ơi 8 giờ sáng rồi, bố nhớ uống 1 viên thuốc huyết áp sau ăn sáng nhé!', '08:00');
