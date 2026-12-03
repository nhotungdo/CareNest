CREATE DATABASE IF NOT EXISTS nestcare_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE nestcare_db;

-- 1. Tài khoản người dùng (người già, người thân, người chăm sóc, admin)
CREATE TABLE IF NOT EXISTS users (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  full_name VARCHAR(120) NOT NULL,
  phone VARCHAR(20) NOT NULL,
  email VARCHAR(160) NULL,
  password_hash VARCHAR(255) NOT NULL,
  role ENUM('elderly', 'relative', 'caregiver', 'admin') NOT NULL DEFAULT 'relative',
  avatar_url VARCHAR(255) NULL,
  date_of_birth DATE NULL,
  address VARCHAR(255) NULL,
  reset_pin_hash VARCHAR(255) NULL,
  reset_pin_expires_at DATETIME NULL,
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_users_phone (phone),
  UNIQUE KEY uq_users_email (email),
  KEY idx_users_role (role)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Liên kết người già với người thân
CREATE TABLE IF NOT EXISTS family_links (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  elderly_user_id BIGINT UNSIGNED NOT NULL,
  relative_user_id BIGINT UNSIGNED NOT NULL,
  relationship VARCHAR(60) NOT NULL,
  is_primary_contact TINYINT(1) NOT NULL DEFAULT 0,
  status ENUM('pending', 'active', 'revoked') NOT NULL DEFAULT 'active',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_family_links_pair (elderly_user_id, relative_user_id),
  CONSTRAINT fk_family_links_elderly FOREIGN KEY (elderly_user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_family_links_relative FOREIGN KEY (relative_user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Hồ sơ người chăm sóc
CREATE TABLE IF NOT EXISTS caregiver_profiles (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  bio TEXT NULL,
  experience_years TINYINT UNSIGNED NOT NULL DEFAULT 0,
  hourly_rate DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
  certifications VARCHAR(255) NULL,
  rating_avg DECIMAL(3, 2) NOT NULL DEFAULT 5.00,
  total_reviews INT UNSIGNED NOT NULL DEFAULT 0,
  is_available TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_caregiver_profiles_user_id (user_id),
  CONSTRAINT fk_caregiver_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Dịch vụ chăm sóc
CREATE TABLE IF NOT EXISTS services (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name VARCHAR(120) NOT NULL,
  slug VARCHAR(120) NOT NULL,
  description TEXT NULL,
  price DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
  duration_minutes SMALLINT UNSIGNED NOT NULL DEFAULT 60,
  icon_name VARCHAR(60) NULL,
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_services_slug (slug)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Lịch đặt dịch vụ
CREATE TABLE IF NOT EXISTS bookings (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  elderly_user_id BIGINT UNSIGNED NOT NULL,
  booked_by_user_id BIGINT UNSIGNED NOT NULL,
  caregiver_user_id BIGINT UNSIGNED NULL,
  service_id BIGINT UNSIGNED NOT NULL,
  scheduled_at DATETIME NOT NULL,
  duration_minutes SMALLINT UNSIGNED NOT NULL DEFAULT 60,
  total_price DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
  status ENUM('pending', 'confirmed', 'in_progress', 'completed', 'cancelled') NOT NULL DEFAULT 'pending',
  notes TEXT NULL,
  address VARCHAR(255) NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_bookings_scheduled_at (scheduled_at),
  KEY idx_bookings_status (status),
  CONSTRAINT fk_bookings_elderly FOREIGN KEY (elderly_user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_bookings_booked_by FOREIGN KEY (booked_by_user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_bookings_caregiver FOREIGN KEY (caregiver_user_id) REFERENCES users (id) ON DELETE SET NULL,
  CONSTRAINT fk_bookings_service FOREIGN KEY (service_id) REFERENCES services (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Thiết bị (đồng hồ thông minh, camera)
CREATE TABLE IF NOT EXISTS devices (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  device_type ENUM('smartwatch', 'camera') NOT NULL,
  device_name VARCHAR(120) NOT NULL,
  serial_number VARCHAR(100) NOT NULL,
  stream_url VARCHAR(255) NULL,
  battery_level TINYINT UNSIGNED NULL,
  status ENUM('online', 'offline', 'maintenance') NOT NULL DEFAULT 'online',
  last_seen_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uq_devices_serial_number (serial_number),
  KEY idx_devices_user_type (user_id, device_type),
  CONSTRAINT fk_devices_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Chỉ số sức khỏe
CREATE TABLE IF NOT EXISTS health_records (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  device_id BIGINT UNSIGNED NULL,
  heart_rate SMALLINT UNSIGNED NULL,
  systolic_bp SMALLINT UNSIGNED NULL,
  diastolic_bp SMALLINT UNSIGNED NULL,
  spo2 TINYINT UNSIGNED NULL,
  temperature DECIMAL(4, 1) NULL,
  steps INT UNSIGNED NOT NULL DEFAULT 0,
  recorded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_health_records_user_recorded (user_id, recorded_at),
  CONSTRAINT fk_health_records_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_health_records_device FOREIGN KEY (device_id) REFERENCES devices (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Lịch uống thuốc
CREATE TABLE IF NOT EXISTS medication_schedules (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  medication_name VARCHAR(120) NOT NULL,
  dosage VARCHAR(80) NOT NULL,
  schedule_time TIME NOT NULL,
  frequency VARCHAR(80) NOT NULL DEFAULT 'Hàng ngày',
  instructions VARCHAR(255) NULL,
  is_taken_today TINYINT(1) NOT NULL DEFAULT 0,
  is_active TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_medication_schedules_user_time (user_id, schedule_time),
  CONSTRAINT fk_medication_schedules_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. Cảnh báo khẩn cấp
CREATE TABLE IF NOT EXISTS emergency_alerts (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  triggered_by_user_id BIGINT UNSIGNED NOT NULL,
  alert_type ENUM('sos', 'fall', 'heart_rate', 'offline') NOT NULL DEFAULT 'sos',
  severity ENUM('low', 'medium', 'high', 'critical') NOT NULL DEFAULT 'critical',
  latitude DECIMAL(10, 7) NULL,
  longitude DECIMAL(10, 7) NULL,
  location_address VARCHAR(255) NULL,
  status ENUM('active', 'acknowledged', 'resolved') NOT NULL DEFAULT 'active',
  resolved_by_user_id BIGINT UNSIGNED NULL,
  resolved_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_emergency_alerts_status_created (status, created_at),
  CONSTRAINT fk_emergency_alerts_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_emergency_alerts_triggered_by FOREIGN KEY (triggered_by_user_id) REFERENCES users (id) ON DELETE CASCADE,
  CONSTRAINT fk_emergency_alerts_resolved_by FOREIGN KEY (resolved_by_user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. Thông báo
CREATE TABLE IF NOT EXISTS notifications (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  title VARCHAR(160) NOT NULL,
  body TEXT NOT NULL,
  notification_type ENUM('health', 'medication', 'booking', 'emergency', 'system') NOT NULL DEFAULT 'system',
  reference_id BIGINT UNSIGNED NULL,
  is_read TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_notifications_user_read (user_id, is_read),
  CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
