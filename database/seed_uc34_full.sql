-- Chạy bằng MySQL CLI từ thư mục gốc carenestsystem sau khi schema có V15.
-- SOURCE dùng đường dẫn tương đối theo thư mục hiện tại của MySQL CLI.
-- Chỉ nạp dữ liệu demo, không khởi tạo lại schema.
-- Hai lời mời UC34 có sẵn trong 24 giờ. Để test tự phát lời mời sau khi trả
-- tiền UC31, khởi động backend với CARENEST_ASSIGNMENT_AUTO_START=true.
SOURCE database/seed_uc06_caregiver.sql
SOURCE database/seed_uc06_mobile_jobs.sql
SOURCE database/seed_uc07_manager.sql
SOURCE database/seed_uc30_family_draft_review.sql
SOURCE database/seed_iter2_chung.sql
