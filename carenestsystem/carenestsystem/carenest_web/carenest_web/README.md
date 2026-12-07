# carenest_web

Website CareNest (React + Vite): Đăng nhập, Staff trực camera, Manager, Admin.

## Chạy
Cần Node.js 20.19 trở lên.

    npm install
    npm run dev

Mở http://localhost:5173. Chọn vai trò ở màn hình đăng nhập (chưa kiểm tra mật khẩu).

## Cấu trúc
- src/pages      : các màn hình (Login, Staff, Manager, Admin)
- src/components : Layout (sidebar, thanh trên) và thành phần dùng chung
- src/data/mock.js : dữ liệu mẫu
- src/store.jsx  : trạng thái dùng chung
- src/styles.css : màu và giao diện

## Nối backend Spring Boot (chưa làm)
- vite.config.js đã chuyển `/api` tới http://localhost:8080
- Thay dữ liệu trong mock.js / store.jsx bằng fetch('/api/...')
- Thêm đăng nhập thật và chặn route theo vai trò (hiện ai cũng vào được mọi URL)
- Một số số liệu thống kê đang ghi cố định theo thiết kế

## Ảnh tạm
logo.png, camera.jpg, lan.png trong src/assets được cắt từ ảnh thiết kế; thay bằng file gốc.
