-- =============================================================================
-- PLATFORM THEO DÕI & CẢNH BÁO SỨC KHỎE NGƯỜI CAO TUỔI (AI CAMERA + AI WATCH)
-- Hệ quản trị CSDL: MySQL 8.0+ (InnoDB / utf8mb4_unicode_ci)
-- Schema tinh gọn 30 bảng (<= 30 bảng) — đồng bộ 100% với carenest_backend
-- Hỗ trợ Reverse Engineer (Ctrl + R) trực tiếp trên MySQL Workbench
-- =============================================================================

CREATE DATABASE IF NOT EXISTS elder_care_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE elder_care_db;

SET NAMES utf8mb4 COLLATE utf8mb4_unicode_ci;
SET FOREIGN_KEY_CHECKS = 0;

-- Drop legacy consolidated tables (if re-importing over an older schema)
DROP TABLE IF EXISTS package_cancel_requests;
DROP TABLE IF EXISTS website_settings;
DROP TABLE IF EXISTS package_policy_configs;
DROP TABLE IF EXISTS permissions;
DROP TABLE IF EXISTS role_permissions;
DROP TABLE IF EXISTS verification_question_templates;
DROP TABLE IF EXISTS matching_locations;
DROP TABLE IF EXISTS ai_voice_profiles;
DROP TABLE IF EXISTS ai_prompt_templates;
DROP TABLE IF EXISTS auth_token_revocations;
DROP TABLE IF EXISTS server_maintenances;
DROP TABLE IF EXISTS system_updates;
DROP TABLE IF EXISTS database_backups;
DROP TABLE IF EXISTS system_audit_logs;
DROP TABLE IF EXISTS api_keys;
DROP TABLE IF EXISTS staff_elder_assignments;
DROP TABLE IF EXISTS monitoring_shift_elders;
DROP TABLE IF EXISTS ai_companion_settings;
DROP TABLE IF EXISTS elder_medical_attachments;
DROP TABLE IF EXISTS emergency_dispatch_logs;
DROP TABLE IF EXISTS voice_support_messages;
DROP TABLE IF EXISTS ai_conversation_turns;
DROP TABLE IF EXISTS caregiver_availability;
DROP TABLE IF EXISTS caregiver_docs;
DROP TABLE IF EXISTS caregiver_job_reviews;
DROP TABLE IF EXISTS booking_payment_attempts;
DROP TABLE IF EXISTS device_requests;
DROP TABLE IF EXISTS family_members;

-- Drop current 30 tables
DROP TABLE IF EXISTS user_notifications;
DROP TABLE IF EXISTS device_return_inspections;
DROP TABLE IF EXISTS admin_operations;
DROP TABLE IF EXISTS system_configs;
DROP TABLE IF EXISTS voice_support_sessions;
DROP TABLE IF EXISTS ai_companion_sessions;
DROP TABLE IF EXISTS feedbacks;
DROP TABLE IF EXISTS financial_transactions;
DROP TABLE IF EXISTS assignment_offers;
DROP TABLE IF EXISTS service_requests;
DROP TABLE IF EXISTS service_catalog;
DROP TABLE IF EXISTS caregivers;
DROP TABLE IF EXISTS reminders;
DROP TABLE IF EXISTS problem_solvings;
DROP TABLE IF EXISTS emergency_alerts;
DROP TABLE IF EXISTS vital_records;
DROP TABLE IF EXISTS device_inventory;
DROP TABLE IF EXISTS smartwatches;
DROP TABLE IF EXISTS camera_recordings;
DROP TABLE IF EXISTS cameras;
DROP TABLE IF EXISTS shift_handovers;
DROP TABLE IF EXISTS staff_attendance_logs;
DROP TABLE IF EXISTS monitoring_shifts;
DROP TABLE IF EXISTS elder_medical_records;
DROP TABLE IF EXISTS elder_guardians;
DROP TABLE IF EXISTS elders;
DROP TABLE IF EXISTS guardian;
DROP TABLE IF EXISTS managers;
DROP TABLE IF EXISTS staffs;
DROP TABLE IF EXISTS admins;
CREATE TABLE `admin_operations` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `record_type` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL,
  `title` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `status` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `actor_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `actor_role` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `payload_json` json NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_admin_ops_type_created` (`record_type`,`created_at`),
  KEY `idx_admin_ops_type_status` (`record_type`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `admins` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `password_hash` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `full_name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_admins_phone` (`phone`),
  CONSTRAINT `chk_admins_status` CHECK ((`status` in (_utf8mb4'ACTIVE',_utf8mb4'INACTIVE')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `ai_companion_sessions` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `smartwatch_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `trigger_type` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'MANUAL_PTT',
  `applied_template_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `applied_config_version` int NOT NULL DEFAULT '1',
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `turn_count` int NOT NULL DEFAULT '0',
  `overall_sentiment` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'UNKNOWN',
  `summary_text` text COLLATE utf8mb4_unicode_ci,
  `safety_escalated` tinyint(1) NOT NULL DEFAULT '0',
  `emergency_alert_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `started_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `ended_at` datetime DEFAULT NULL,
  `turns_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_ai_sessions_elder_started` (`elder_id`,`started_at` DESC),
  KEY `fk_ai_sessions_watch` (`smartwatch_id`),
  KEY `fk_ai_sessions_alert` (`emergency_alert_id`),
  CONSTRAINT `fk_ai_sessions_alert` FOREIGN KEY (`emergency_alert_id`) REFERENCES `emergency_alerts` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_ai_sessions_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_ai_sessions_watch` FOREIGN KEY (`smartwatch_id`) REFERENCES `smartwatches` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `assignment_offers` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `request_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `caregiver_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `round` int NOT NULL,
  `state` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `offered_at` datetime NOT NULL,
  `expires_at` datetime NOT NULL,
  `responded_at` datetime DEFAULT NULL,
  `preference_points` int NOT NULL,
  `specialty_points` int NOT NULL,
  `experience_points` int NOT NULL,
  `distance_points` double NOT NULL,
  `distance_km` double DEFAULT NULL,
  `estimated_distance` tinyint(1) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_offer_round_caregiver` (`request_id`,`round`,`caregiver_id`),
  KEY `ix_offer_expiry` (`state`,`expires_at`),
  KEY `ix_offer_inbox` (`caregiver_id`,`state`,`expires_at`),
  CONSTRAINT `fk_offer_caregiver` FOREIGN KEY (`caregiver_id`) REFERENCES `caregivers` (`id`),
  CONSTRAINT `fk_offer_request` FOREIGN KEY (`request_id`) REFERENCES `service_requests` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `camera_recordings` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `camera_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `serial_number` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `file_path` varchar(500) COLLATE utf8mb4_unicode_ci NOT NULL,
  `mime_type` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'video/webm',
  `duration_seconds` int NOT NULL DEFAULT '15',
  `size_bytes` bigint NOT NULL DEFAULT '0',
  `trigger_type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'AUTO',
  `recorded_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_cam_rec_serial_time` (`serial_number`,`recorded_at` DESC),
  KEY `idx_cam_rec_elder_time` (`elder_id`,`recorded_at` DESC)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `cameras` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `serial_number` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `room_name` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `stream_rtsp_or_webrtc_url` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `send_to_mobile_enabled` tinyint(1) NOT NULL DEFAULT '1',
  `send_to_web_enabled` tinyint(1) NOT NULL DEFAULT '1',
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ONLINE',
  `installed_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cameras_serial` (`serial_number`),
  KEY `idx_cameras_elder` (`elder_id`),
  CONSTRAINT `fk_cameras_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_cameras_status` CHECK ((`status` in (_utf8mb4'ONLINE',_utf8mb4'OFFLINE',_utf8mb4'MAINTENANCE')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `caregivers` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `approved_by_manager_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `password_hash` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `full_name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `personal_bio` text COLLATE utf8mb4_unicode_ci,
  `experience_years` int DEFAULT NULL,
  `submitted_at` datetime(6) DEFAULT NULL,
  `reviewed_at` datetime(6) DEFAULT NULL,
  `rejection_reason` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `skills` json DEFAULT NULL,
  `desired_jobs` json DEFAULT NULL,
  `recruitment_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING',
  `account_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `preferred_work_area` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `specialty_groups` json DEFAULT NULL,
  `registration_work_address` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `availability_json` json DEFAULT NULL,
  `documents_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_caregivers_phone` (`phone`),
  KEY `fk_caregivers_manager` (`approved_by_manager_id`),
  CONSTRAINT `fk_caregivers_manager` FOREIGN KEY (`approved_by_manager_id`) REFERENCES `managers` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_caregivers_recruitment` CHECK ((`recruitment_status` in (_utf8mb4'PENDING',_utf8mb4'APPROVED',_utf8mb4'REJECTED'))),
  CONSTRAINT `chk_caregivers_status` CHECK ((`account_status` in (_utf8mb4'ACTIVE',_utf8mb4'LOCKED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `device_inventory` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `device_type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `serial_number` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `model_name` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CareNest Standard',
  `inventory_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'IN_STOCK',
  `assigned_elder_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `assigned_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_inventory_serial` (`serial_number`),
  KEY `idx_device_inventory_type_status` (`device_type`,`inventory_status`),
  KEY `fk_device_inventory_elder` (`assigned_elder_id`),
  CONSTRAINT `fk_device_inventory_elder` FOREIGN KEY (`assigned_elder_id`) REFERENCES `elders` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_device_inventory_status` CHECK ((`inventory_status` in (_cp850'IN_STOCK',_cp850'ASSIGNED',_cp850'MAINTENANCE'))),
  CONSTRAINT `chk_device_inventory_type` CHECK ((`device_type` in (_cp850'CAMERA',_cp850'SMARTWATCH')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `device_return_inspections` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `request_code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `elder_name` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `family_member_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `package_code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'TRIAL_3M',
  `package_name` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `device_price_vnd` bigint NOT NULL DEFAULT '6000000',
  `expected_camera_count` int NOT NULL DEFAULT '0',
  `expected_watch_count` int NOT NULL DEFAULT '0',
  `expected_total_devices` int NOT NULL DEFAULT '0',
  `received_camera_count` int NOT NULL DEFAULT '0',
  `received_watch_count` int NOT NULL DEFAULT '0',
  `quantity_complete` tinyint(1) NOT NULL DEFAULT '0',
  `returned_serials` text COLLATE utf8mb4_unicode_ci,
  `return_reason` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'END_OF_CYCLE',
  `months_used` int NOT NULL DEFAULT '3',
  `condition_grade` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'A',
  `missing_accessories` int NOT NULL DEFAULT '0',
  `remaining_rate_percent` double NOT NULL DEFAULT '70',
  `base_remaining_vnd` bigint NOT NULL DEFAULT '0',
  `depreciation_vnd` bigint NOT NULL DEFAULT '0',
  `damage_deduction_percent` int NOT NULL DEFAULT '0',
  `damage_deduction_vnd` bigint NOT NULL DEFAULT '0',
  `accessory_deduction_vnd` bigint NOT NULL DEFAULT '0',
  `net_refund_vnd` bigint NOT NULL DEFAULT '0',
  `status` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PENDING_INSPECTION',
  `inspection_note` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `financial_transaction_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `inspected_by` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `inspected_at` datetime DEFAULT NULL,
  `refunded_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `request_code` (`request_code`),
  KEY `ix_ret_insp_elder` (`elder_id`,`created_at`),
  KEY `ix_ret_insp_status` (`status`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `elder_guardians` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `family_member_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `relationship_with_elder` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'Người giám hộ',
  `is_primary` tinyint(1) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_elder_guardians_pair` (`elder_id`,`family_member_id`),
  KEY `idx_elder_guardians_elder` (`elder_id`),
  KEY `idx_elder_guardians_family` (`family_member_id`),
  CONSTRAINT `fk_elder_guardians_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_elder_guardians_family` FOREIGN KEY (`family_member_id`) REFERENCES `guardian` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `elder_medical_records` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `uploaded_by_family_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `title` varchar(160) COLLATE utf8mb4_unicode_ci NOT NULL,
  `record_type` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'GENERAL',
  `hospital_name` varchar(160) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `record_date` date DEFAULT NULL,
  `notes` text COLLATE utf8mb4_unicode_ci,
  `file_name` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `content_type` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `file_data` longblob,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_medical_records_elder` (`elder_id`,`created_at` DESC),
  KEY `fk_medical_records_family` (`uploaded_by_family_id`),
  CONSTRAINT `fk_medical_records_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_medical_records_family` FOREIGN KEY (`uploaded_by_family_id`) REFERENCES `guardian` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `elders` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `managed_by_manager_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `assigned_staff_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `password_hash` text COLLATE utf8mb4_unicode_ci,
  `account_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `full_name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `date_of_birth` date NOT NULL,
  `gender` varchar(10) COLLATE utf8mb4_unicode_ci NOT NULL,
  `relationship_with_family` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `home_address` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `medical_history_notes` text COLLATE utf8mb4_unicode_ci,
  `local_emergency_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `emergency_contacts` json DEFAULT NULL,
  `profile_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `companion_settings_json` json DEFAULT NULL,
  `medical_attachments_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_elders_phone` (`phone`),
  KEY `idx_elders_manager` (`managed_by_manager_id`),
  KEY `idx_elders_staff` (`assigned_staff_id`),
  CONSTRAINT `fk_elders_manager` FOREIGN KEY (`managed_by_manager_id`) REFERENCES `managers` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_elders_staff` FOREIGN KEY (`assigned_staff_id`) REFERENCES `staffs` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_elders_gender` CHECK ((`gender` in (_utf8mb4'MALE',_utf8mb4'FEMALE',_utf8mb4'OTHER'))),
  CONSTRAINT `chk_elders_status` CHECK ((`profile_status` in (_utf8mb4'ACTIVE',_utf8mb4'INACTIVE',_utf8mb4'PENDING_VERIFY')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `emergency_alerts` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `camera_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `smartwatch_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `assigned_staff_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `trigger_source` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL,
  `severity` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CRITICAL',
  `watch_voice_asked` tinyint(1) NOT NULL DEFAULT '0',
  `elder_responded_on_watch` tinyint(1) NOT NULL DEFAULT '0',
  `snapshot_clip_url` text COLLATE utf8mb4_unicode_ci,
  `alert_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NEW',
  `occurrence_count` int NOT NULL DEFAULT '1',
  `last_triggered_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `is_simulated` tinyint(1) NOT NULL DEFAULT '0',
  `description` text COLLATE utf8mb4_unicode_ci,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `dispatch_logs_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_alerts_status_created` (`alert_status`,`created_at` DESC),
  KEY `idx_alerts_elder` (`elder_id`),
  KEY `fk_alerts_camera` (`camera_id`),
  KEY `fk_alerts_watch` (`smartwatch_id`),
  KEY `idx_alerts_staff` (`assigned_staff_id`,`alert_status`),
  KEY `idx_alerts_dedup` (`elder_id`,`trigger_source`,`alert_status`,`last_triggered_at`),
  CONSTRAINT `fk_alerts_camera` FOREIGN KEY (`camera_id`) REFERENCES `cameras` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_alerts_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_alerts_staff` FOREIGN KEY (`assigned_staff_id`) REFERENCES `staffs` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_alerts_watch` FOREIGN KEY (`smartwatch_id`) REFERENCES `smartwatches` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_alerts_severity` CHECK ((`severity` in (_utf8mb4'LOW',_utf8mb4'MEDIUM',_utf8mb4'HIGH',_utf8mb4'CRITICAL'))),
  CONSTRAINT `chk_alerts_source` CHECK ((`trigger_source` in (_utf8mb4'CAMERA_STROKE',_utf8mb4'WATCH_VITAL_VIOLATION',_utf8mb4'WATCH_SOS',_utf8mb4'NO_RESPONSE'))),
  CONSTRAINT `chk_alerts_status` CHECK ((`alert_status` in (_utf8mb4'NEW',_utf8mb4'PROCESSING',_utf8mb4'RESOLVED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `feedbacks` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `category` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `handled_by_admin_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `handled_by_manager_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `sender_type` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `sender_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `content` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NEW',
  `resolution_note` text COLLATE utf8mb4_unicode_ci,
  `resolved_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `metadata_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_feedbacks_category_status` (`category`,`status`),
  KEY `fk_feedbacks_admin` (`handled_by_admin_id`),
  KEY `fk_feedbacks_manager` (`handled_by_manager_id`),
  CONSTRAINT `fk_feedbacks_admin` FOREIGN KEY (`handled_by_admin_id`) REFERENCES `admins` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_feedbacks_manager` FOREIGN KEY (`handled_by_manager_id`) REFERENCES `managers` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_feedbacks_category` CHECK ((`category` in (_utf8mb4'AI',_utf8mb4'SYSTEM',_utf8mb4'CAREGIVER',_utf8mb4'DEVICE_REQUEST'))),
  CONSTRAINT `chk_feedbacks_sender` CHECK ((`sender_type` in (_utf8mb4'FAMILY_MEMBER',_utf8mb4'CAREGIVER',_utf8mb4'STAFF'))),
  CONSTRAINT `chk_feedbacks_status` CHECK ((`status` in (_utf8mb4'NEW',_utf8mb4'REVIEWED',_utf8mb4'RESOLVED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `financial_transactions` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `transaction_code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `family_member_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `elder_name` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `category` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL,
  `direction` varchar(16) COLLATE utf8mb4_unicode_ci NOT NULL,
  `package_code` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `title` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL,
  `gross_amount_vnd` bigint NOT NULL,
  `depreciation_amount_vnd` bigint NOT NULL DEFAULT '0',
  `damage_deduction_vnd` bigint NOT NULL DEFAULT '0',
  `accessory_deduction_vnd` bigint NOT NULL DEFAULT '0',
  `upgrade_fund_vnd` bigint NOT NULL DEFAULT '0',
  `net_amount_vnd` bigint NOT NULL,
  `months_used` int DEFAULT NULL,
  `condition_grade` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `missing_accessories` int NOT NULL DEFAULT '0',
  `status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'COMPLETED',
  `payment_method` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'QR_TRANSFER',
  `note` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `transaction_code` (`transaction_code`),
  KEY `ix_fin_tx_family` (`family_member_id`,`created_at`),
  KEY `ix_fin_tx_elder` (`elder_id`,`created_at`),
  KEY `ix_fin_tx_status` (`status`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `guardian` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `managed_by_admin_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `password_hash` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `full_name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `mobile_push_token` text COLLATE utf8mb4_unicode_ci,
  `account_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_family_members_phone` (`phone`),
  KEY `fk_family_members_admin` (`managed_by_admin_id`),
  CONSTRAINT `fk_family_members_admin` FOREIGN KEY (`managed_by_admin_id`) REFERENCES `admins` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_family_members_status` CHECK ((`account_status` in (_utf8mb4'ACTIVE',_utf8mb4'LOCKED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `managers` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `created_by_admin_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `password_hash` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `full_name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `account_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_managers_phone` (`phone`),
  KEY `fk_managers_admin` (`created_by_admin_id`),
  CONSTRAINT `fk_managers_admin` FOREIGN KEY (`created_by_admin_id`) REFERENCES `admins` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_managers_status` CHECK ((`account_status` in (_utf8mb4'ACTIVE',_utf8mb4'LOCKED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `monitoring_shifts` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `staff_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `shift_date` date NOT NULL,
  `work_shift` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'AFTERNOON',
  `shift_start` time NOT NULL,
  `shift_end` time NOT NULL,
  `shift_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'SCHEDULED',
  `note` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `check_in_at` datetime DEFAULT NULL,
  `check_out_at` datetime DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `elder_ids_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_monitoring_shifts_staff_date` (`staff_id`,`shift_date`),
  KEY `idx_monitoring_shifts_date_status` (`shift_date`,`shift_status`),
  CONSTRAINT `fk_monitoring_shifts_staff` FOREIGN KEY (`staff_id`) REFERENCES `staffs` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_monitoring_shifts_status` CHECK ((`shift_status` in (_utf8mb4'SCHEDULED',_utf8mb4'ACTIVE',_utf8mb4'COMPLETED',_utf8mb4'CANCELLED'))),
  CONSTRAINT `chk_monitoring_shifts_work` CHECK ((`work_shift` in (_utf8mb4'MORNING',_utf8mb4'AFTERNOON',_utf8mb4'NIGHT')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `problem_solvings` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `alert_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `staff_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `confirm_questions` json DEFAULT NULL,
  `elder_confirm_reply` text COLLATE utf8mb4_unicode_ci,
  `verification_status` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `verification_sent_at` datetime DEFAULT NULL,
  `verification_replied_at` datetime DEFAULT NULL,
  `action_taken` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'VERIFYING',
  `emergency_dispatched` tinyint(1) NOT NULL DEFAULT '0',
  `family_contacted` tinyint(1) NOT NULL DEFAULT '0',
  `resolution_note` text COLLATE utf8mb4_unicode_ci,
  `false_alarm_reason` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `remeasure_requested` tinyint(1) NOT NULL DEFAULT '0',
  `solving_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'IN_PROGRESS',
  `solved_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_problem_solvings_alert` (`alert_id`),
  KEY `idx_problem_solvings_staff` (`staff_id`),
  CONSTRAINT `fk_problem_solvings_alert` FOREIGN KEY (`alert_id`) REFERENCES `emergency_alerts` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_problem_solvings_staff` FOREIGN KEY (`staff_id`) REFERENCES `staffs` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_problem_solvings_action` CHECK ((`action_taken` in (_utf8mb4'VERIFYING',_utf8mb4'SAFE_CONFIRMED',_utf8mb4'FALSE_ALARM',_utf8mb4'DISPATCH_AMBULANCE',_utf8mb4'FIRST_AID_GUIDE',_utf8mb4'DANGEROUS_CONFIRMED'))),
  CONSTRAINT `chk_problem_solvings_status` CHECK ((`solving_status` in (_utf8mb4'IN_PROGRESS',_utf8mb4'RESOLVED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `reminders` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `smartwatch_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `family_member_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `reminder_title` varchar(150) COLLATE utf8mb4_unicode_ci NOT NULL,
  `voice_prompt_text` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `remind_time` varchar(5) COLLATE utf8mb4_unicode_ci NOT NULL,
  `is_daily_fixed` tinyint(1) NOT NULL DEFAULT '1',
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `last_reminded_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_reminders_elder_time` (`elder_id`,`remind_time`),
  KEY `fk_reminders_watch` (`smartwatch_id`),
  KEY `fk_reminders_family` (`family_member_id`),
  CONSTRAINT `fk_reminders_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_reminders_family` FOREIGN KEY (`family_member_id`) REFERENCES `guardian` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_reminders_watch` FOREIGN KEY (`smartwatch_id`) REFERENCES `smartwatches` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `service_catalog` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `code` varchar(40) COLLATE utf8mb4_unicode_ci NOT NULL,
  `name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `description` varchar(1000) COLLATE utf8mb4_unicode_ci NOT NULL,
  `duration_minutes` int NOT NULL,
  `price_vnd` bigint NOT NULL,
  `required_skill` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `preferred_job` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `active` tinyint(1) NOT NULL,
  `service_group` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `code` (`code`),
  UNIQUE KEY `uq_catalog_group_name` (`service_group`,`name`),
  CONSTRAINT `ck_catalog_duration` CHECK ((`duration_minutes` between 1 and 1440)),
  CONSTRAINT `ck_catalog_group` CHECK ((`service_group` in (_utf8mb4'PERSONAL_CARE',_utf8mb4'DAILY_LIVING',_utf8mb4'EMOTIONAL_SUPPORT',_utf8mb4'OUTSIDE_SUPPORT'))),
  CONSTRAINT `ck_catalog_price` CHECK ((`price_vnd` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `service_requests` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `smartwatch_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `family_member_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `manager_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `caregiver_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `service_name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `elder_voice_transcript` text COLLATE utf8mb4_unicode_ci,
  `requested_time` datetime NOT NULL,
  `status` varchar(30) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'DRAFT_WAITING_FAMILY',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `catalog_service_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `scheduled_end` datetime DEFAULT NULL,
  `booked_price_vnd` bigint DEFAULT NULL,
  `paid_at` datetime DEFAULT NULL,
  `assigned_at` datetime DEFAULT NULL,
  `service_address` text COLLATE utf8mb4_unicode_ci,
  `matching_state` varchar(24) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'NOT_STARTED',
  `matching_round` int NOT NULL DEFAULT '0',
  `matching_failures` int NOT NULL DEFAULT '0',
  `matching_reason` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `draft_version` bigint NOT NULL DEFAULT '0',
  `family_decided_at` datetime DEFAULT NULL,
  `family_rejection_reason` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `watch_rejection_seen_at` datetime DEFAULT NULL,
  `checked_in_at` datetime(6) DEFAULT NULL,
  `check_in_category` varchar(12) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `late_check_in_reason` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `care_progress` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `checked_out_at` datetime(6) DEFAULT NULL,
  `check_out_category` varchar(12) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `early_check_out_reason` text COLLATE utf8mb4_unicode_ci,
  `care_report` json DEFAULT NULL,
  `booking_confirmed_at` datetime DEFAULT NULL,
  `matching_stage` int NOT NULL DEFAULT '0',
  `matching_next_at` datetime DEFAULT NULL,
  `matching_warning_due_at` datetime DEFAULT NULL,
  `matching_warned_at` datetime DEFAULT NULL,
  `matching_failed_at` datetime DEFAULT NULL,
  `review_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_service_requests_status` (`status`),
  KEY `fk_service_requests_elder` (`elder_id`),
  KEY `fk_service_requests_watch` (`smartwatch_id`),
  KEY `fk_service_requests_family` (`family_member_id`),
  KEY `fk_service_requests_manager` (`manager_id`),
  KEY `ix_service_request_caregiver_schedule` (`caregiver_id`,`status`,`requested_time`),
  KEY `fk_service_request_catalog` (`catalog_service_id`),
  KEY `ix_request_matching` (`matching_state`,`status`,`requested_time`),
  CONSTRAINT `fk_service_request_catalog` FOREIGN KEY (`catalog_service_id`) REFERENCES `service_catalog` (`id`),
  CONSTRAINT `fk_service_requests_caregiver` FOREIGN KEY (`caregiver_id`) REFERENCES `caregivers` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_service_requests_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_service_requests_family` FOREIGN KEY (`family_member_id`) REFERENCES `guardian` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_service_requests_manager` FOREIGN KEY (`manager_id`) REFERENCES `managers` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_service_requests_watch` FOREIGN KEY (`smartwatch_id`) REFERENCES `smartwatches` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_service_requests_status` CHECK ((`status` in (_utf8mb4'DRAFT_WAITING_FAMILY',_utf8mb4'FAMILY_APPROVED',_utf8mb4'FAMILY_REJECTED',_utf8mb4'ASSIGNED',_utf8mb4'IN_PROGRESS',_utf8mb4'COMPLETED',_utf8mb4'CANCELLED',_utf8mb4'NOT_PERFORMED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `shift_handovers` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `shift_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `shift_date` date NOT NULL,
  `work_shift` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `handed_over_by_staff_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `received_by_staff_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `handover_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'SUBMITTED',
  `open_alerts_snapshot` int NOT NULL DEFAULT '0',
  `dispatched_115_snapshot` int NOT NULL DEFAULT '0',
  `summary_note` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `urgent_cases_note` text COLLATE utf8mb4_unicode_ci,
  `device_issues_note` text COLLATE utf8mb4_unicode_ci,
  `checklist_json` json DEFAULT NULL,
  `receiver_note` text COLLATE utf8mb4_unicode_ci,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `acknowledged_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_shift_handovers_date_shift` (`shift_date`,`work_shift`),
  KEY `idx_shift_handovers_from_staff` (`handed_over_by_staff_id`),
  KEY `idx_shift_handovers_status` (`handover_status`),
  KEY `fk_shift_handovers_shift` (`shift_id`),
  KEY `fk_shift_handovers_to_staff` (`received_by_staff_id`),
  CONSTRAINT `fk_shift_handovers_from_staff` FOREIGN KEY (`handed_over_by_staff_id`) REFERENCES `staffs` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_shift_handovers_shift` FOREIGN KEY (`shift_id`) REFERENCES `monitoring_shifts` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_shift_handovers_to_staff` FOREIGN KEY (`received_by_staff_id`) REFERENCES `staffs` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_shift_handovers_status` CHECK ((`handover_status` in (_utf8mb4'SUBMITTED',_utf8mb4'ACKNOWLEDGED'))),
  CONSTRAINT `chk_shift_handovers_work_shift` CHECK ((`work_shift` in (_utf8mb4'MORNING',_utf8mb4'AFTERNOON',_utf8mb4'NIGHT')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `smartwatches` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `serial_number` varchar(80) COLLATE utf8mb4_unicode_ci NOT NULL,
  `battery_percent` int NOT NULL DEFAULT '100',
  `is_connected` tinyint(1) NOT NULL DEFAULT '1',
  `min_heart_rate_setup` int NOT NULL DEFAULT '50',
  `max_heart_rate_setup` int NOT NULL DEFAULT '110',
  `min_spo2_setup` int NOT NULL DEFAULT '94',
  `companion_role_title` varchar(80) COLLATE utf8mb4_unicode_ci DEFAULT 'Con cháu trong nhà',
  `companion_questions` json DEFAULT NULL,
  `last_conversation_note` text COLLATE utf8mb4_unicode_ci,
  `last_sync_at` datetime DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_smartwatches_elder` (`elder_id`),
  UNIQUE KEY `uk_smartwatches_serial` (`serial_number`),
  CONSTRAINT `fk_smartwatches_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_smartwatches_battery` CHECK ((`battery_percent` between 0 and 100))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `staff_attendance_logs` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `staff_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `shift_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `work_date` date NOT NULL,
  `work_shift` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `check_in_at` datetime NOT NULL,
  `check_out_at` datetime DEFAULT NULL,
  `attendance_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'CHECKED_IN',
  `check_in_source` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'LOGIN',
  `check_out_source` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `note` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_staff_attendance_staff_date` (`staff_id`,`work_date`),
  KEY `idx_staff_attendance_date_status` (`work_date`,`attendance_status`),
  KEY `idx_staff_attendance_shift` (`shift_id`),
  CONSTRAINT `fk_staff_attendance_shift` FOREIGN KEY (`shift_id`) REFERENCES `monitoring_shifts` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_staff_attendance_staff` FOREIGN KEY (`staff_id`) REFERENCES `staffs` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_staff_attendance_in_source` CHECK ((`check_in_source` in (_utf8mb4'LOGIN',_utf8mb4'MANUAL'))),
  CONSTRAINT `chk_staff_attendance_out_source` CHECK (((`check_out_source` is null) or (`check_out_source` in (_utf8mb4'LOGOUT',_utf8mb4'MANUAL')))),
  CONSTRAINT `chk_staff_attendance_status` CHECK ((`attendance_status` in (_utf8mb4'CHECKED_IN',_utf8mb4'CHECKED_OUT')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `staffs` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `staff_code` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_by_admin_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `password_hash` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `full_name` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `phone` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL,
  `backup_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `work_shift` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'MORNING',
  `monitoring_zone` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `emergency_skills` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `max_concurrent_elders` int NOT NULL DEFAULT '10',
  `dispatch_notes` text COLLATE utf8mb4_unicode_ci,
  `is_online_on_duty` tinyint(1) NOT NULL DEFAULT '0',
  `account_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'ACTIVE',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `assigned_elder_ids_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_staffs_phone` (`phone`),
  UNIQUE KEY `uk_staffs_code` (`staff_code`),
  KEY `fk_staffs_admin` (`created_by_admin_id`),
  CONSTRAINT `fk_staffs_admin` FOREIGN KEY (`created_by_admin_id`) REFERENCES `admins` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_staffs_shift` CHECK ((`work_shift` in (_utf8mb4'MORNING',_utf8mb4'AFTERNOON',_utf8mb4'NIGHT'))),
  CONSTRAINT `chk_staffs_status` CHECK ((`account_status` in (_utf8mb4'ACTIVE',_utf8mb4'LOCKED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `system_configs` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `config_group` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL,
  `config_key` varchar(120) COLLATE utf8mb4_unicode_ci NOT NULL,
  `payload_json` json NOT NULL,
  `is_active` tinyint(1) NOT NULL DEFAULT '1',
  `updated_by_admin_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_system_configs_group_key` (`config_group`,`config_key`),
  KEY `idx_system_configs_group_active` (`config_group`,`is_active`),
  KEY `fk_system_configs_admin` (`updated_by_admin_id`),
  CONSTRAINT `fk_system_configs_admin` FOREIGN KEY (`updated_by_admin_id`) REFERENCES `admins` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `user_notifications` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `family_member_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `category` varchar(32) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'PAYMENT',
  `title` varchar(200) COLLATE utf8mb4_unicode_ci NOT NULL,
  `body` varchar(600) COLLATE utf8mb4_unicode_ci NOT NULL,
  `reference_code` varchar(40) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `amount_vnd` bigint NOT NULL DEFAULT '0',
  `is_read` tinyint(1) NOT NULL DEFAULT '0',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `ix_usr_notif_family` (`family_member_id`,`created_at`),
  KEY `ix_usr_notif_elder` (`elder_id`,`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `vital_records` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `smartwatch_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `heart_rate` int NOT NULL,
  `spo2` int NOT NULL,
  `is_violated` tinyint(1) NOT NULL DEFAULT '0',
  `measured_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_vital_records_elder_time` (`elder_id`,`measured_at` DESC),
  KEY `fk_vital_records_watch` (`smartwatch_id`),
  CONSTRAINT `fk_vital_records_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_vital_records_watch` FOREIGN KEY (`smartwatch_id`) REFERENCES `smartwatches` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_vital_hr` CHECK ((`heart_rate` between 0 and 300)),
  CONSTRAINT `chk_vital_spo2` CHECK ((`spo2` between 0 and 100))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE TABLE `voice_support_sessions` (
  `id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT (uuid()),
  `elder_id` char(36) COLLATE utf8mb4_unicode_ci NOT NULL,
  `assigned_staff_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `handled_by_staff_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `session_status` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL DEFAULT 'REQUESTED',
  `request_reason` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `summary_note` text COLLATE utf8mb4_unicode_ci,
  `escalated_alert_id` char(36) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
  `requested_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `accepted_at` datetime DEFAULT NULL,
  `ended_at` datetime DEFAULT NULL,
  `messages_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_voice_support_elder` (`elder_id`),
  KEY `idx_voice_support_status` (`session_status`),
  KEY `idx_voice_support_staff` (`handled_by_staff_id`),
  KEY `idx_voice_support_requested_at` (`requested_at`),
  KEY `fk_voice_support_assigned_staff` (`assigned_staff_id`),
  KEY `fk_voice_support_escalated_alert` (`escalated_alert_id`),
  CONSTRAINT `fk_voice_support_assigned_staff` FOREIGN KEY (`assigned_staff_id`) REFERENCES `staffs` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_voice_support_elder` FOREIGN KEY (`elder_id`) REFERENCES `elders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_voice_support_escalated_alert` FOREIGN KEY (`escalated_alert_id`) REFERENCES `emergency_alerts` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_voice_support_handled_staff` FOREIGN KEY (`handled_by_staff_id`) REFERENCES `staffs` (`id`) ON DELETE SET NULL,
  CONSTRAINT `chk_voice_support_status` CHECK ((`session_status` in (_utf8mb4'REQUESTED',_utf8mb4'CONNECTED',_utf8mb4'COMPLETED',_utf8mb4'CANCELLED',_utf8mb4'ESCALATED')))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET FOREIGN_KEY_CHECKS = 1;

-- =============================================================================
-- DỮ LIỆU CẤU HÌNH MẶC ĐỊNH (system_configs)
-- =============================================================================
INSERT INTO system_configs (id, config_group, config_key, payload_json, is_active)
VALUES (
    UUID(),
    'PACKAGE_POLICY',
    'DEFAULT',
    JSON_OBJECT(
        'devicePriceVnd', 6000000,
        'monthlyFeeVnd', 500000,
        'trialMonths', 3,
        'refundRatePercent', 70,
        'upgradeFundRatePercent', 20,
        'trialReturnFundShareVnd', 400000,
        'gradeADeductionPercent', 0,
        'gradeBDeductionPercent', 5,
        'gradeCDeductionPercent', 50,
        'missingAccessoryFeeVnd', 150000,
        'lostDeviceDeductionPercent', 100
    ),
    TRUE
)
ON DUPLICATE KEY UPDATE updated_at = CURRENT_TIMESTAMP;

INSERT INTO system_configs (id, config_group, config_key, payload_json, is_active)
VALUES
    (UUID(), 'VERIFICATION_TEMPLATE', 'f1000000-0000-0000-0000-000000000001',
     JSON_OBJECT('id', 'f1000000-0000-0000-0000-000000000001', 'triggerSource', 'WATCH_SOS', 'title', 'Xác minh nhanh nút SOS khẩn cấp',
                 'questionsJson', JSON_ARRAY('Bác ơi, trạm trực CareNest nhận được tín hiệu SOS. Bác có đang tỉnh táo không?', 'Bác có bị ngã, đau ngực hay cần gọi cấp cứu 115 ngay không?'),
                 'sortOrder', 1, 'isActive', TRUE), TRUE),
    (UUID(), 'VERIFICATION_TEMPLATE', 'f1000000-0000-0000-0000-000000000002',
     JSON_OBJECT('id', 'f1000000-0000-0000-0000-000000000002', 'triggerSource', 'CAMERA_STROKE', 'title', 'Xác minh dấu hiệu đột quỵ / té ngã từ Camera AI',
                 'questionsJson', JSON_ARRAY('Bác ơi, Camera phát hiện bác vừa ngã hoặc bất động. Bác có nghe rõ cháu nói không?', 'Bác có cử động được tay chân và thở bình thường không?'),
                 'sortOrder', 2, 'isActive', TRUE), TRUE),
    (UUID(), 'VERIFICATION_TEMPLATE', 'f1000000-0000-0000-0000-000000000003',
     JSON_OBJECT('id', 'f1000000-0000-0000-0000-000000000003', 'triggerSource', 'WATCH_VITAL_VIOLATION', 'title', 'Xác minh chỉ số nhịp tim / SpO2 vượt ngưỡng',
                 'questionsJson', JSON_ARRAY('Bác ơi, đồng hồ báo nhịp tim hoặc SpO2 đang bất thường. Bác có thấy chóng mặt hay khó thở không?', 'Đồng hồ có đang đeo lỏng cổ tay không, bác thử ngồi nghỉ và đo lại nhé?'),
                 'sortOrder', 3, 'isActive', TRUE), TRUE),
    (UUID(), 'VERIFICATION_TEMPLATE', 'f1000000-0000-0000-0000-000000000004',
     JSON_OBJECT('id', 'f1000000-0000-0000-0000-000000000004', 'triggerSource', 'NO_RESPONSE', 'title', 'Xác minh lại 1 lần khi không phản hồi Camera Check',
                 'questionsJson', JSON_ARRAY('Bác ơi, cháu gọi từ trung tâm CareNest, bác có nghe thấy tiếng từ đồng hồ không?', 'Nếu bác vẫn ổn, bác bấm nút TÔI ỔN màu xanh trên mặt đồng hồ giúp cháu nhé.'),
                 'sortOrder', 4, 'isActive', TRUE), TRUE)
ON DUPLICATE KEY UPDATE updated_at = CURRENT_TIMESTAMP;