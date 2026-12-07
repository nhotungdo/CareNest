-- =============================================================================
-- Flyway V2: Module M06 - AI Voice Companion (UC-21 & UC-22)
-- Đồng bộ hoàn toàn với elder_care_db (CHAR(36) UUID PK/FK)
-- =============================================================================

CREATE TABLE IF NOT EXISTS ai_voice_profiles (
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

CREATE TABLE IF NOT EXISTS ai_prompt_templates (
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
    CONSTRAINT fk_ai_templates_admin FOREIGN KEY (updated_by_admin_id) REFERENCES admins(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ai_companion_settings (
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
    CONSTRAINT fk_ai_settings_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_settings_template FOREIGN KEY (prompt_template_id) REFERENCES ai_prompt_templates(id),
    CONSTRAINT fk_ai_settings_voice FOREIGN KEY (voice_profile_id) REFERENCES ai_voice_profiles(id),
    CONSTRAINT fk_ai_settings_family FOREIGN KEY (updated_by_family_id) REFERENCES family_members(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ai_companion_sessions (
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
    CONSTRAINT fk_ai_sessions_elder FOREIGN KEY (elder_id) REFERENCES elders(id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_sessions_watch FOREIGN KEY (smartwatch_id) REFERENCES smartwatches(id) ON DELETE SET NULL,
    CONSTRAINT fk_ai_sessions_alert FOREIGN KEY (emergency_alert_id) REFERENCES emergency_alerts(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ai_conversation_turns (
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
    CONSTRAINT fk_ai_turns_session FOREIGN KEY (session_id) REFERENCES ai_companion_sessions(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO ai_voice_profiles (id, code, display_name, language_code, region, gender, provider_voice_id, default_speech_rate)
VALUES
    ('v0000000-0000-0000-0000-000000000001', 'vi_north_female_warm', 'Mai Linh (Nữ Miền Bắc - Ấm áp)', 'vi-VN', 'NORTH', 'FEMALE', 'vi-VN-Neural2-A', 0.90),
    ('v0000000-0000-0000-0000-000000000002', 'vi_south_female_sweet', 'Thảo Vy (Nữ Miền Nam - Ngọt ngào)', 'vi-VN', 'SOUTH', 'FEMALE', 'vi-VN-Wavenet-C', 0.90);

INSERT IGNORE INTO ai_prompt_templates (id, code, name, style_category, system_prompt, safety_guardrails, sample_greeting, current_version, status, is_default)
VALUES
    ('p0000000-0000-0000-0000-000000000001', 'family_warm_default', 'Con cháu ân cần trong gia đình', 'FAMILY_WARM',
     'Bạn là {{companion_name}}, trợ lý giọng nói CareNest đóng vai {{ai_self_pronoun}} của {{elder_honorific}} ({{elder_name}}). Luôn xưng "{{ai_self_pronoun}}" và gọi người dùng là "{{elder_honorific}}". Trả lời tiếng Việt tự nhiên, ấm áp, ngắn gọn dưới 50 từ, dễ nghe trên đồng hồ thông minh. Ghi chú gia đình: {{family_instructions}}. Chỉ số mới nhất: {{health_snapshot}}.',
     'KHÔNG chẩn đoán bệnh hoặc kê đơn. Nếu phát hiện đau ngực, khó thở, chóng mặt nặng, té ngã: lập tức trấn an và thông báo sẽ báo ngay cho gia đình.',
     '{{ai_self_pronoun}} chào {{elder_honorific}}, hôm nay {{elder_honorific}} thấy trong người thế nào ạ?',
     1, 'PUBLISHED', TRUE);
