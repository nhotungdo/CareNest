// Dữ liệu mẫu theo thiết kế. Khi có API Spring Boot, thay các mảng này bằng fetch('/api/...').
import lan from '../assets/lan.png';

export const families = [
  { id: 'lan', avatar: lan, letter: 'L', tone: 'teal', name: 'Bà Nguyễn Thị Lan (68t)', address: '124 Nguyễn Trãi, Q.1', relative: 'Minh Anh', relation: 'Con gái', phone: '0912345678', cam: 'CAM-012', room: 'Phòng khách', bpm: 118, status: 'Khẩn cấp' },
  { id: 'hung', letter: 'H', tone: 'teal', name: 'Ông Lê Văn Hùng (74t)', address: '45 Lê Lợi, Q.1', relative: 'Quốc Bảo', relation: 'Con trai', phone: '0988112456', cam: 'CAM-045', room: 'Phòng ngủ', bpm: 104, status: 'Cần chú ý' },
  { id: 'mai', letter: 'M', tone: 'blue', name: 'Bà Phạm Thị Mai (79t)', address: '18 Võ Văn Tần, Q.3', relative: 'Bà Phạm Thị Mai', relation: 'Tự đăng ký độc lập', phone: '0905667890', cam: 'CAM-088', room: 'Phòng ngủ', bpm: 76, status: 'Đang theo dõi' },
  { id: 'binh', letter: 'B', tone: 'green', name: 'Ông Trần Văn Bình (71t)', address: '82 Nguyễn Đình Chiểu, Q.3', relative: 'Hoàng Nam', relation: 'Con trai', phone: '0938123999', cam: 'CAM-102', room: 'Phòng khách', bpm: 74, status: 'Ổn định' },
];

export const statusTone = { 'Khẩn cấp': 'red', 'Cần chú ý': 'orange', 'Đang theo dõi': 'blue', 'Ổn định': 'green' };

export const alerts = [
  { id: 'a1', family: 'lan', sos: true, source: ['camera', 'watch'] },
  { id: 'a2', family: 'hung', source: ['watch'], tag: 'Đồng hồ AI · 19:38', tone: 'orange', icon: 'watch', title: 'Ông Lê Văn Hùng (74t)', text: 'Nhịp tim tăng 104 bpm khi đi lại trong nhà, SpO2 96%. Chưa phát hiện té ngã.', primary: 'Gọi người thân', secondary: 'Đánh dấu ổn định' },
  { id: 'a3', family: 'mai', source: ['camera'], tag: 'Camera AI · 19:25', tone: 'blue', icon: 'videocam', title: 'Bà Phạm Thị Mai (79t)', text: 'CAM-088 ghi nhận rời khỏi phòng ngủ quá 15 phút chưa quay lại.', primary: 'Kiểm tra Camera', secondary: 'Bình thường' },
  { id: 'a4', family: 'binh', source: ['watch'], tag: 'Đồng hồ AI · 19:10', tone: 'green', icon: 'watch', title: 'Ông Trần Văn Bình (71t)', text: 'Đã xác nhận uống thuốc tối qua nhắc nhở AI · Nhịp tim ổn định 74 bpm.' },
];

export const applications = [
  { id: 1, group: 'Staff', name: 'Đỗ Hoàng Long', info: '0911 223 445 · Kinh nghiệm trực ca 2 năm', role: 'Staff trực camera', docs: 'CCCD, Bằng điều dưỡng' },
  { id: 2, group: 'Staff', name: 'Bùi Minh Khang', info: '0944 512 889 · Trực ca đêm & xử lý SOS', role: 'Staff trực camera', docs: 'CCCD, Chứng chỉ sơ cấp cứu' },
  { id: 3, group: 'Caregiver', name: 'Nguyễn Thị Hoa', info: '0908334556 · Tắm rửa & Dọn dẹp nhà cửa', role: 'Người chăm sóc', docs: 'Chứng chỉ, Lý lịch tư pháp, CV' },
  { id: 4, group: 'Caregiver', name: 'Vũ Thị Mai', info: '0932889441 · Chăm sóc cá nhân & Dọn dẹp', role: 'Người chăm sóc', docs: 'Lý lịch tư pháp, HĐLĐ mẫu' },
  { id: 5, group: 'Family', name: 'Gia đình Trần Văn An', info: '0987 654 321 · Liên kết Đồng hồ & Camera', role: 'Family', docs: 'Hồ sơ Elder + Địa chỉ lắp đặt' },
  { id: 6, group: 'Family', name: 'Gia đình Phạm Thu Trang', info: '0976 112 340 · Gói Camera phòng khách + Đồng hồ', role: 'Family', docs: 'Hồ sơ Elder + SĐT khẩn cấp' },
];

export const roleTone = { 'Staff trực camera': 'purple', Caregiver: 'teal', 'Người chăm sóc': 'teal', Family: 'green', 'Gia đình': 'green' };

export const profiles = [
  { group: 'Gia đình', name: 'Gia đình Bác Nguyễn Thị Lan (68t)', info: 'Đại diện: Minh Anh · 0912 345 678', scope: 'CAM-012 (Phòng khách) · Đồng hồ AI', status: 'Đang theo dõi', tone: 'green' },
  { group: 'Gia đình', name: 'Gia đình Ông Lê Văn Hùng (74t)', info: 'Đại diện: Quốc Bảo · 0988 112 456', scope: 'CAM-045 (Phòng ngủ) · Đồng hồ AI', status: 'Đang theo dõi', tone: 'green' },
  { group: 'Staff trực camera', name: 'Nguyễn Minh Tuấn', info: 'STF-01 · 0903 445 112', scope: 'Cụm Camera A (40 gia đình) · Ca tối', status: 'Đang trực', tone: 'green' },
  { group: 'Staff trực camera', name: 'Trần Thu Hà', info: 'STF-02 · 0918 776 230', scope: 'Cụm Camera B (42 gia đình) · Ca tối', status: 'Đang trực', tone: 'green' },
  { group: 'Người chăm sóc', name: 'ĐD. Nguyễn Thị Hoa', info: 'CG-04 · 0908334556 · Đánh giá 5.0★', scope: 'Tắm rửa hỗ trợ · Dọn dẹp nhà cửa', status: 'Sẵn sàng nhận ca', tone: 'green' },
  { group: 'Người chăm sóc', name: 'Người chăm sóc Trần Mai', info: 'CG-09 · 0932889441 · Đánh giá 4.8★', scope: 'Dọn dẹp nhà cửa · Hỗ trợ sinh hoạt', status: 'Đang làm ca', tone: 'orange' },
];

export const caregiverFeedback = [
  { id: 1, title: 'Người chăm sóc Trần Mai · Dọn dẹp nhà cửa', stars: 4, text: 'Dọn dẹp nhà cửa sạch sẽ, mong có thêm khung giờ cuối tuần cho gia đình.', from: 'Từ: Quốc Bảo (Family) · Ca 09:00 hôm nay', done: false },
  { id: 2, title: 'Người chăm sóc Vũ Thị Mai · Tắm rửa hỗ trợ', stars: 4, text: 'Hỗ trợ chu đáo, nhưng đến trễ 10 phút do kẹt xe. Đề xuất nhắc lịch sớm hơn.', from: 'Từ: Thu Hà (Family) · Ca 15:00 hôm qua', done: false },
  { id: 3, title: 'ĐD. Nguyễn Thị Hoa · Tắm rửa hỗ trợ', stars: 5, text: 'Cô Hoa hỗ trợ tắm rửa cho bà rất nhẹ nhàng, chu đáo và đúng giờ.', from: 'Từ: Minh Anh (Family) · Ca 14:00 hôm nay', done: true },
  { id: 4, title: 'ĐD. Nguyễn Thị Hoa · Dọn dẹp nhà cửa', stars: 5, text: 'Sắp xếp thuốc và phòng ngủ cho ông rất gọn gàng, gia đình rất yên tâm.', from: 'Từ: Trần An (Family) · Hôm qua', done: true },
];

export const aiFeedback = [
  { id: 1, kind: 'Đồng hồ AI', title: 'Đồng hồ AI (Nhắc & Tâm sự) · 5★', text: 'Đồng hồ AI nhắc uống thuốc đúng giờ và trò chuyện với mẹ rất tự nhiên.', from: 'Người gửi: Minh Anh (Family) · Hôm nay', done: true },
  { id: 2, kind: 'Camera AI', title: 'Camera AI (Cảnh báo té ngã) · 5★', text: 'Cảnh báo gửi về điện thoại và tổng đài Staff rất nhanh khi bác bị choáng.', from: 'Người gửi: Trần An (Family) · Hôm nay', done: false, action: 'Ghi nhận' },
  { id: 3, kind: 'Giọng nói AI', title: 'Nhận diện giọng nói AI · 4★', text: 'Đôi lúc bác nói giọng địa phương hơi nhỏ, mong AI tối ưu thêm độ nhạy micro.', from: 'Người gửi: Quốc Bảo (Family) · Hôm qua', done: false, action: 'Ghi nhận & Chuyển kỹ thuật' },
  { id: 4, kind: 'Đồng hồ AI', title: 'Đồng hồ AI (Đo nhịp tim) · 5★', text: 'Cảnh báo nhịp tim cao gửi về điện thoại con cháu chính xác, không bị báo giả.', from: 'Người gửi: Thu Hà (Family) · Hôm qua', done: true },
];

export const accounts = [
  { email: 'admin.carenest@gmail.com', role: 'Admin', last: 'Hôm nay, 19:50', locked: false, fixed: true },
  { email: 'manager.hanoi@carenest.vn', role: 'Manager', last: 'Hôm nay, 19:15', locked: false },
  { email: 'tuan.staff@carenest.vn', role: 'Staff trực camera', last: 'Hôm nay, 18:00', locked: false },
  { email: 'hoa.caregiver@carenest.vn', role: 'Caregiver', last: 'Hôm nay, 13:45', locked: false },
  { email: 'minhanh.family@gmail.com', role: 'Family', last: 'Hôm nay, 19:40', locked: false },
];
