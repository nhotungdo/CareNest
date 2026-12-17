// Các hằng số hiển thị UI (không chứa dữ liệu giả lập; toàn bộ dữ liệu nghiệp vụ lấy trực tiếp từ MySQL qua API).

/** Trả về chuỗi ngày cục bộ YYYY-MM-DD (không bị lệch múi giờ UTC+7). */
export function formatLocalDate(d = new Date()) {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

/** Cộng/trừ số ngày từ chuỗi YYYY-MM-DD an toàn theo giờ địa phương. */
export function addDays(dateStr, delta) {
  const [y, m, d] = String(dateStr || formatLocalDate()).split('-').map(Number);
  const dt = new Date(y, (m || 1) - 1, (d || 1) + delta);
  return formatLocalDate(dt);
}

const WEEKDAYS_VI = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];

/** Định dạng hiển thị ngày thân thiện theo chuẩn Việt Nam (VD: T3, 08/12/2026). */
export function formatDateVi(dateStr) {
  if (!dateStr) return '';
  const [y, m, d] = String(dateStr).split('-').map(Number);
  if (!y || !m || !d) return dateStr;
  const dt = new Date(y, m - 1, d);
  return `${WEEKDAYS_VI[dt.getDay()]}, ${String(d).padStart(2, '0')}/${String(m).padStart(2, '0')}/${y}`;
}

export const TODAY = formatLocalDate();

export const SHIFT_TYPES = {
  MORNING: { code: 'MORNING', label: 'Ca sáng', start: '07:00', end: '15:00', tone: 'blue' },
  AFTERNOON: { code: 'AFTERNOON', label: 'Ca chiều', start: '15:00', end: '23:00', tone: 'teal' },
  NIGHT: { code: 'NIGHT', label: 'Ca đêm', start: '23:00', end: '07:00', tone: 'purple' },
};

export const ALERT_SOURCES = {
  CAMERA_STROKE: { code: 'CAMERA_STROKE', label: 'Camera · Đột quỵ / Té ngã', short: 'Camera · Té ngã', icon: 'videocam', tone: 'red' },
  WATCH_VITAL: { code: 'WATCH_VITAL', label: 'Đồng hồ · Sinh tồn bất thường', short: 'Sinh tồn bất thường', icon: 'monitor_heart', tone: 'orange' },
  WATCH_SOS: { code: 'WATCH_SOS', label: 'Đồng hồ · SOS Khẩn cấp', short: 'SOS Khẩn cấp', icon: 'sos', tone: 'red' },
  NO_RESPONSE: { code: 'NO_RESPONSE', label: 'Không phản hồi · Kiểm tra', short: 'Không phản hồi', icon: 'notifications_off', tone: 'purple' },
};

export const SEVERITY_META = {
  CRITICAL: { code: 'CRITICAL', label: 'Khẩn cấp', tone: 'red', rank: 4 },
  HIGH: { code: 'HIGH', label: 'Cao', tone: 'orange', rank: 3 },
  MEDIUM: { code: 'MEDIUM', label: 'Trung bình', tone: 'blue', rank: 2 },
  LOW: { code: 'LOW', label: 'Thấp', tone: 'green', rank: 1 },
};

export const ALERT_STATUS_META = {
  NEW: { code: 'NEW', label: 'Chờ tiếp nhận', tone: 'red' },
  ACKNOWLEDGED: { code: 'ACKNOWLEDGED', label: 'Đã tiếp nhận', tone: 'orange' },
  IN_PROGRESS: { code: 'IN_PROGRESS', label: 'Đang xử lý', tone: 'blue' },
  RESOLVED: { code: 'RESOLVED', label: 'Đã đóng · An toàn', tone: 'green' },
  DANGEROUS_RESOLVED: { code: 'DANGEROUS_RESOLVED', label: 'Đã đóng · Nguy hiểm', tone: 'red' },
  FALSE_ALARM: { code: 'FALSE_ALARM', label: 'Báo động giả', tone: 'teal' },
};

export const statusTone = {
  'Khẩn cấp': 'red',
  'Cần chú ý': 'orange',
  'Đang theo dõi': 'blue',
  'Ổn định': 'green',
};

export const roleTone = {
  'Staff trực camera': 'purple',
  Caregiver: 'teal',
  Family: 'green',
  'Gia đình': 'green',
};
