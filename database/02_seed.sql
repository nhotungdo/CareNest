USE nestcare_db;

-- Tài khoản mẫu (password_hash tương ứng chuỗi demo bcrypt cho '12345678')
INSERT INTO users (id, full_name, phone, email, password_hash, role, address)
VALUES
  (1, 'Nguyễn Văn An', '0901111222', 'an.elderly@carenest.vn', '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5E2jN2B6j3wQ3bG9vM4L1B8sQ9c4G', 'elderly', '123 Nguyễn Trãi, Thanh Xuân, Hà Nội'),
  (2, 'Nguyễn Minh Anh', '0912345678', 'minhanh@carenest.vn', '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5E2jN2B6j3wQ3bG9vM4L1B8sQ9c4G', 'relative', '45 Lê Văn Lương, Cầu Giấy, Hà Nội'),
  (3, 'Trần Thị Hoa', '0987654321', 'hoa.caregiver@carenest.vn', '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5E2jN2B6j3wQ3bG9vM4L1B8sQ9c4G', 'caregiver', '88 Giải Phóng, Hai Bà Trưng, Hà Nội'),
  (4, 'Quản trị CareNest', '0999888777', 'admin@carenest.vn', '$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5E2jN2B6j3wQ3bG9vM4L1B8sQ9c4G', 'admin', 'Hà Nội');

INSERT INTO family_links (elderly_user_id, relative_user_id, relationship, is_primary_contact, status)
VALUES
  (1, 2, 'Con gái', 1, 'active');

INSERT INTO caregiver_profiles (user_id, bio, experience_years, hourly_rate, certifications, rating_avg, total_reviews, is_available)
VALUES
  (3, 'Điều dưỡng viên nhiều năm kinh nghiệm chăm sóc người cao tuổi sau tai biến và sinh hoạt tại nhà.', 6, 180000.00, 'Chứng chỉ Điều dưỡng viên quốc gia', 4.95, 42, 1);

INSERT INTO services (id, name, slug, description, price, duration_minutes, icon_name)
VALUES
  (1, 'Tắm rửa & vệ sinh cá nhân', 'tam-rua-ve-sinh', 'Hỗ trợ tắm rửa, vệ sinh cá nhân và thay đồ an toàn tại nhà.', 180000.00, 60, 'clean_hands'),
  (2, 'Theo dõi thuốc & chỉ số', 'theo-doi-thuoc-chi-so', 'Nhắc uống thuốc đúng giờ và kiểm tra huyết áp, nhịp tim.', 150000.00, 60, 'medication'),
  (3, 'Đồng hành khám bệnh', 'dong-hanh-kham-benh', 'Đưa đón, hỗ trợ làm thủ tục và ghi chú kết quả khám.', 220000.00, 120, 'local_hospital');

INSERT INTO devices (id, user_id, device_type, device_name, serial_number, stream_url, battery_level, status, last_seen_at)
VALUES
  (1, 1, 'smartwatch', 'CareWatch Pro S2', 'CN-WATCH-0001', NULL, 86, 'online', NOW()),
  (2, 1, 'camera', 'Camera Phòng Khách', 'CN-CAM-0001', 'rtsp://stream.carenest.local/living-room', 100, 'online', NOW());

INSERT INTO health_records (user_id, device_id, heart_rate, systolic_bp, diastolic_bp, spo2, temperature, steps, recorded_at)
VALUES
  (1, 1, 74, 122, 78, 98, 36.6, 2450, NOW() - INTERVAL 1 HOUR),
  (1, 1, 76, 125, 80, 97, 36.7, 3120, NOW());

INSERT INTO medication_schedules (user_id, medication_name, dosage, schedule_time, frequency, instructions, is_taken_today)
VALUES
  (1, 'Amlodipine 5mg', '1 viên', '08:00:00', 'Hàng ngày', 'Uống sau ăn sáng', 1),
  (1, 'Vitamin D3 + Canxi', '1 viên', '19:30:00', 'Hàng ngày', 'Uống sau bữa tối', 0);

INSERT INTO bookings (elderly_user_id, booked_by_user_id, caregiver_user_id, service_id, scheduled_at, duration_minutes, total_price, status, notes, address)
VALUES
  (1, 2, 3, 1, NOW() + INTERVAL 1 DAY, 60, 180000.00, 'confirmed', 'Chuẩn bị nước ấm trước 15 phút', '123 Nguyễn Trãi, Thanh Xuân, Hà Nội');

INSERT INTO emergency_alerts (user_id, triggered_by_user_id, alert_type, severity, location_address, status, resolved_by_user_id, resolved_at)
VALUES
  (1, 1, 'sos', 'high', '123 Nguyễn Trãi, Thanh Xuân, Hà Nội', 'resolved', 2, NOW() - INTERVAL 2 DAY);

INSERT INTO notifications (user_id, title, body, notification_type, reference_id, is_read)
VALUES
  (2, 'Cập nhật sức khỏe buổi sáng', 'Chỉ số huyết áp và nhịp tim của bác An ở mức ổn định.', 'health', 2, 0),
  (2, 'Lịch chăm sóc đã xác nhận', 'Điều dưỡng Trần Thị Hoa đã nhận lịch hẹn ngày mai.', 'booking', 1, 0);
