-- Migration: Đổi tên bảng family_members thành guardian
-- MySQL RENAME TABLE tự động cập nhật toàn bộ khóa ngoại (FOREIGN KEY) từ các bảng con trỏ sang guardian.
RENAME TABLE family_members TO guardian;
