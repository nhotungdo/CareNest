# AGENTS.md — CareNest Backend

## 1. Phạm vi và tài liệu tham chiếu

- Hướng dẫn này áp dụng cho toàn bộ `carenest_backend/`. Với nhiệm vụ chỉ liên quan đến backend, giới hạn thay đổi trong thư mục này. Việc sửa `carenest_web/`, `carenest_mobile/` hoặc `database/` cần nằm trong phạm vi người dùng yêu cầu.
- Backend dùng Java 21, Spring Boot 3.5, Maven Wrapper, Spring Data JPA, Hibernate và MySQL. Package gốc là `com.carenest.backend`.
- Dùng [README.md](README.md) để tra cách chạy và cấu hình, [API-PERMISSIONS.md](API-PERMISSIONS.md) để tra quyền truy cập và [schema_mysql.sql](../database/schema_mysql.sql) để đối chiếu ánh xạ dữ liệu. Kiểm tra mã và test hiện có trước khi sửa hành vi.

## 2. Tên file, thư mục và phạm vi thay đổi

- **Giữ nguyên tên và đường dẫn của file, thư mục và package hiện có.** Chỉ đổi tên, di chuyển hoặc xóa khi người dùng yêu cầu rõ ràng hoặc xác nhận thay đổi cụ thể. Một yêu cầu refactor chung không mặc nhiên cho phép đổi tên, di chuyển hoặc xóa.
- Khi được phép thay đổi đường dẫn, rà soát và cập nhật đồng bộ khai báo package, import, tên lớp public, cấu hình, test, script và liên kết tài liệu liên quan. Ghi rõ đường dẫn cũ và mới khi bàn giao.
- File Java chứa lớp public phải trùng tên lớp, kể cả chữ hoa và chữ thường. Dùng `PascalCase` cho lớp, record và enum, `camelCase` cho phương thức và biến, chữ thường cho package. Giữ nguyên cách viết các giá trị enum đã được dùng trong API hoặc MySQL.
- Dùng hậu tố theo vai trò như `*Controller`, `*Service`, `*ServiceImpl`, `*Repository`, `*Request`, `*Response` và `*Test`. Đặt file mới đúng package hiện có.
- Giữ thay đổi trong phạm vi nhiệm vụ. Bảo toàn chỉnh sửa đang có của người dùng và tránh định dạng lại hàng loạt, thêm phụ thuộc hoặc tạo file sinh tự động ngoài nhu cầu triển khai.

## 3. Kiến trúc phân lớp

| Package | Trách nhiệm |
| --- | --- |
| `controller` | Khai báo route, nhận và kiểm tra request, gọi service interface và trả response DTO. |
| `service` | Khai báo interface cho từng service nghiệp vụ. |
| `service.impl` | Triển khai nghiệp vụ, kiểm tra quyền theo dữ liệu, quản lý transaction và ánh xạ DTO đơn giản. |
| `repository` | Khai báo truy vấn Spring Data JPA và điều kiện giới hạn phạm vi dữ liệu. |
| `entity`, `enums` | Ánh xạ mô hình và giá trị lưu trữ của MySQL. |
| `dto.request`, `dto.response` | Định nghĩa dữ liệu vào và dữ liệu trả về qua API. |
| `config`, `security`, `exception` | Cấu hình ứng dụng, xác thực và phân quyền, xử lý lỗi tập trung. |

- Duy trì một interface trong `service` và lớp triển khai tương ứng trong `service.impl` cho mỗi service nghiệp vụ. Controller inject interface qua constructor. Service implementation dùng `@Service` và constructor injection với `@RequiredArgsConstructor`.
- Đặt transaction tại service implementation. Dùng `@Transactional(readOnly = true)` khi thao tác đọc cần transaction và `@Transactional` cho thao tác ghi. Hoàn tất việc đọc quan hệ lazy và ánh xạ DTO trong phạm vi transaction phù hợp.
- Dùng phương thức private trong service implementation cho ánh xạ đơn giản. Chỉ tách mapper khi logic đủ phức tạp hoặc thực sự được dùng ở nhiều nơi. Tận dụng hàm phân trang và các truy vấn hiện có.
- Ưu tiên cấu trúc hiện tại. Tránh `BaseController`, `BaseService`, `BaseServiceImpl`, package chung chung và các lớp trừu tượng chưa có nhu cầu thực tế.

## 4. Hợp đồng API và xử lý lỗi

- Giữ tiền tố `/api/v1`. Trong bản refactor, giữ tương thích đường dẫn, HTTP method, tham số, trường JSON, giá trị enum, mã trạng thái và cấu trúc phân trang. Đối chiếu các caller hiện có trước khi thay đổi hợp đồng.
- Kiểm tra request bằng Jakarta Bean Validation ở biên API. Kiểm tra điều kiện phụ thuộc dữ liệu hoặc nghiệp vụ trong service. Giữ giới hạn phân trang và thứ tự sắp xếp hiện có trừ khi nhiệm vụ yêu cầu thay đổi.
- Trả response DTO và sử dụng `ApiResponse`, `PageResponse` khi phù hợp với hợp đồng hiện có. Dùng exception phù hợp để `GlobalExceptionHandler` định dạng lỗi. Giữ hành vi từ chối truy cập hoặc báo chưa triển khai của các thao tác đang chờ nghiệp vụ.
- Khi hợp đồng hoặc quyền truy cập thay đổi, cập nhật tài liệu OpenAPI, [API-PERMISSIONS.md](API-PERMISSIONS.md) và các test hoặc request Postman chịu ảnh hưởng.

## 5. Xác thực, phân quyền và dữ liệu nhạy cảm

- Giữ xác thực JWT và chính sách từ chối mặc định trong `SecurityConfig`. Chỉ công khai endpoint thuộc danh sách cho phép. Dựa vào tài khoản đã xác thực và quyền hiện tại của tài khoản để xác định phạm vi truy cập.
- Với ID nhận từ client, kiểm tra quyền hoặc giới hạn truy vấn theo chủ sở hữu trước khi đọc hay ghi. Với người thân, xác minh quan hệ `elders.family_member_id`. Với nhân viên, quản lý và người chăm sóc, áp dụng phạm vi được giao theo tài liệu quyền. Vai trò quản trị không tự động cấp quyền truy cập mọi dữ liệu riêng tư.
- Giữ chính sách ngăn đăng ký công khai với quyền quản trị. Dùng BCrypt cho mật khẩu. Giữ mật khẩu, hash mật khẩu, hash PIN, JWT và bí mật JWT, URL luồng camera và thông tin xác thực thiết bị ngoài phản hồi nghiệp vụ và log. Chỉ trả access token qua phản hồi xác thực được thiết kế cho mục đích đó.
- Dùng dữ liệu giả lập trong test và ví dụ. Cung cấp bí mật qua biến môi trường hoặc cấu hình cục bộ đã được Git bỏ qua. `.env.example` chỉ chứa giá trị mẫu an toàn.

## 6. MySQL và cấu hình ứng dụng

- Đối chiếu entity với [schema_mysql.sql](../database/schema_mysql.sql). Giữ tên bảng, tên cột, kiểu dữ liệu, khóa, ràng buộc, quan hệ và giá trị enum tương thích với dữ liệu hiện có. Dùng UUID chuỗi cho `CHAR(36)` và lưu enum theo giá trị chuỗi trong `VARCHAR`.
- Duy trì `spring.jpa.hibernate.ddl-auto=validate`, `spring.sql.init.mode=never` và `spring.jpa.open-in-view=false`. Khi chỉ làm việc trong backend, đọc schema để đối chiếu và giữ nguyên các file SQL bên ngoài phạm vi.
- Dùng test độc lập với MySQL hiện có. Khi cần kiểm thử tích hợp, dùng cơ sở dữ liệu kiểm thử riêng được phép sử dụng. Giữ nguyên dữ liệu `elder_care_db`. File schema có lệnh DROP và INSERT mẫu, nên không chạy tự động hoặc dùng migration cũ của `nestcare_db`.
- Đặt cấu hình tại `src/main/resources/application.properties` và `application-jwt.properties`. Giữ phần import cấu hình JWT trong file chính. Đọc thông tin kết nối và bí mật JWT từ môi trường. Giữ Swagger chỉ bật khi `dev` hoạt động và `prod` không hoạt động.

## 7. Kiểm chứng và bàn giao

Chạy từ thư mục `carenest_backend` khi thay đổi mã Java, cấu hình hoặc build.

Windows PowerShell

```powershell
.\mvnw.cmd clean compile
.\mvnw.cmd test
```

macOS hoặc Linux

```sh
./mvnw clean compile
./mvnw test
```

- Chọn kiểm thử theo phần thay đổi. Dùng JUnit và Mockito cho logic service, MockMvc cho controller, validation và phân quyền HTTP. Với quyền truy cập, kiểm tra trường hợp được phép, thiếu xác thực, sai quyền và truy cập dữ liệu của tài khoản khác.
- Giữ test hiện có và bổ sung test khi cần bảo vệ hành vi mới hoặc ngăn lỗi tái diễn. Với thay đổi chỉ sửa tài liệu, kiểm tra nội dung, liên kết và phạm vi file thay đổi.
- Trước khi bàn giao, rà soát file thêm, sửa, đổi tên, di chuyển và xóa. Báo kết quả kiểm chứng thực tế, quyết định cần người dùng lưu ý và những phần còn thiếu kiểm chứng. Chỉ xác nhận tích hợp MySQL khi đã kiểm thử trên kết nối được phép.
