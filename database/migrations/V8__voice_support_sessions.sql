-- =============================================================================
-- Migration V8: Phiên Hỗ trợ Giọng nói giữa Người cao tuổi & Staff (UC-23)
-- =============================================================================

CREATE TABLE IF NOT EXISTS voice_support_sessions (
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

CREATE TABLE IF NOT EXISTS voice_support_messages (
    id CHAR(36) NOT NULL DEFAULT (UUID()),
    session_id CHAR(36) NOT NULL,
    sender_role VARCHAR(20) NOT NULL,
    sender_name VARCHAR(150) NULL,
    message_text TEXT NOT NULL,
    audio_duration_sec INT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_voice_msg_session_created (session_id, created_at),
    CONSTRAINT fk_voice_msg_session
        FOREIGN KEY (session_id) REFERENCES voice_support_sessions(id) ON DELETE CASCADE,
    CONSTRAINT chk_voice_msg_sender_role
        CHECK (sender_role IN ('ELDER', 'STAFF', 'SYSTEM'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
