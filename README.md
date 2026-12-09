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
```

## Yêu cầu môi trường

- JDK 21
- Maven (hoặc Maven Wrapper có trong backend)
- MySQL 8 trở lên
- Node.js 20.19 trở lên
- Flutter SDK tương thích với Dart 3.11+ cho mobile và Dart 3.13+ cho watch
- Android Studio hoặc thiết bị/emulator để chạy ứng dụng mobile/watch

## Thiết lập cơ sở dữ liệu

Database schema mặc định là `elder_care_db`.

```sql
CREATE DATABASE elder_care_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

Sau đó import schema:

```bash
mysql -u root -p elder_care_db < database/schema_mysql.sql
```

Các file migration bổ sung nằm trong `database/migrations/` và các file `migration_*.sql` ở thư mục gốc của `database/`.

> Không chạy các script seed hoặc migration trên dữ liệu production nếu chưa kiểm tra kỹ nội dung.

## Chạy backend

```bash
cd carenest_backend
cp .env.example .env
```

Cập nhật kết nối MySQL, JWT secret và các biến môi trường cần thiết trong `.env`, sau đó khởi động:

**Linux/macOS**

```bash
export SPRING_CONFIG_IMPORT='file:./.env[.properties]'
export SPRING_PROFILES_ACTIVE='dev'
./mvnw spring-boot:run
```

**Windows PowerShell**

```powershell
$env:SPRING_CONFIG_IMPORT = 'file:./.env[.properties]'
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\mvnw.cmd spring-boot:run
```

Backend mặc định chạy tại `http://localhost:8080`.

Các endpoint phát triển:

- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

Lưu ý: JWT secret phải dùng Base64 của ít nhất 32 byte ngẫu nhiên và không được commit secret thật lên Git.

## Chạy ứng dụng web

```bash
cd carenest_web/carenest_web
npm install
npm run dev
```

Web mặc định chạy tại `http://localhost:5173`.

Các lệnh khác:

```bash
npm run build
npm run lint
npm run preview
```

Vite proxy `/api` sang backend tại `http://localhost:8080`.

## Chạy ứng dụng mobile

```bash
cd carenest_mobile
flutter pub get
flutter run
```

Ứng dụng khai thác camera/microphone cần cấp quyền tương ứng trên thiết bị hoặc emulator.

## Chạy ứng dụng đồng hồ

```bash
cd carenest_watch
flutter pub get
flutter run
```

## Kiểm thử

```bash
cd carenest_backend
./mvnw test
```

Trên Windows dùng:

```powershell
cd carenest_backend
.\mvnw.cmd test
```

Có thể chạy test của từng dự án Flutter bằng:

```bash
cd carenest_mobile
flutter test

cd ../carenest_watch
flutter test
```

## Tài liệu liên quan

- [Backend README](carenest_backend/README.md)
- [Backend API permissions](carenest_backend/API-PERMISSIONS.md)
- [Mobile README](carenest_mobile/README.md)
- [Watch README](carenest_watch/README.md)
- [Web README](carenest_web/carenest_web/README.md)
- [Database schema](database/schema_mysql.sql)

## Đóng góp

1. Tạo branch từ `main`.
2. Thực hiện thay đổi và bổ sung test khi phù hợp.
3. Chạy test, lint/build liên quan trước khi tạo Pull Request.
4. Không commit credential, JWT secret, API key hoặc dữ liệu cá nhân.

## Bản quyền

Chưa cấu hình license cho repository này.
