# CareNest

CareNest là hệ sinh thái chăm sóc người cao tuổi, kết nối người thân, nhân viên giám sát, quản lý, quản trị viên, nhân viên chăm sóc, ứng dụng di động và thiết bị đeo thông minh.

Dự án gồm backend Spring Boot, ứng dụng web dành cho quản lý vận hành, ứng dụng Flutter dành cho người dùng di động và ứng dụng Flutter dành cho đồng hồ thông minh.

## Thành phần của hệ thống

- `carenest_backend/` — REST API, xác thực JWT, phân quyền Spring Security và truy cập MySQL bằng JPA/Hibernate.
- `carenest_mobile/` — ứng dụng Flutter cho Android, iOS và các nền tảng Flutter được hỗ trợ.
- `carenest_watch/` — ứng dụng Flutter dành cho đồng hồ thông minh Android.
- `carenest_web/` — giao diện quản trị React + Vite cho Staff, Manager và Admin.
- `database/` — schema MySQL, migration và dữ liệu mẫu.
- `samples/` và `templates/` — dữ liệu Excel và file mẫu.

## Công nghệ

| Thành phần | Công nghệ |
| --- | --- |
| Backend | Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA, Maven |
| Cơ sở dữ liệu | MySQL |
| Web | React 19, Vite 8, React Router, JavaScript |
| Mobile/watch | Flutter, Dart |
| Tài liệu API | Springdoc/OpenAPI + Swagger UI |

## Tính năng chính

- Quản lý hồ sơ người cao tuổi và thông tin sức khỏe.
- Quản lý thành viên gia đình, nhân viên giám sát, quản lý, quản trị viên và caregiver.
- Theo dõi hồ sơ, ghi nhận sinh hiệu và xem cảnh báo khẩn cấp.
- Quản lý lời nhắc, yêu cầu dịch vụ và các vấn đề chăm sóc.
- Hỗ trợ nhập/xem dữ liệu bằng giao diện web.
- Hỗ trợ giọng nói và API tích hợp trên ứng dụng di động.
- Giao diện đồng hồ cho các thao tác giám sát nhanh.

Một số màn hình web hiện sử dụng dữ liệu mẫu trong bộ nhớ trình duyệt. Các chức năng chưa có backend tương ứng được ghi chú trong tài liệu của từng thành phần.

## Cấu trúc thư mục

```text
CareNest/
├── carenest_backend/     # Spring Boot REST API
├── carenest_mobile/      # Flutter mobile application
├── carenest_watch/       # Flutter smartwatch application
├── carenest_web/         # React + Vite administration website
├── database/             # MySQL schema and migrations
├── samples/              # Sample Excel data
└── templates/            # Excel templates
