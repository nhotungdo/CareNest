import { apiRequest } from './apiClient.js';

/** Lấy trạng thái Check-in hiện tại và lịch sử vào/ra hôm nay của Staff đang đăng nhập. */
export async function getMyCurrentAttendance() {
  return apiRequest('/staff-attendance/me/current');
}

/** Staff bấm Check-in vào ca trực chủ động. */
export async function checkInShift({ shiftId = null, note = null } = {}) {
  return apiRequest('/staff-attendance/check-in', {
    method: 'POST',
    body: {
      shiftId: shiftId || null,
      note: note ? String(note).trim() : null,
    },
  });
}

/** Staff bấm Check-out kết thúc ca trực chủ động. */
export async function checkOutShift({ note = null } = {}) {
  return apiRequest('/staff-attendance/check-out', {
    method: 'POST',
    body: {
      note: note ? String(note).trim() : null,
    },
  });
}

/** Manager / Admin xem lịch sử giờ đăng nhập (Check-in) và đăng xuất (Check-out) của Staff. */
export async function listStaffAttendance({
  date = null,
  fromDate = null,
  toDate = null,
  staffId = null,
  status = null,
  page = 0,
  size = 100,
} = {}) {
  const params = new URLSearchParams();
  if (date) params.set('date', date);
  if (fromDate) params.set('fromDate', fromDate);
  if (toDate) params.set('toDate', toDate);
  if (staffId) params.set('staffId', staffId);
  if (status && status !== 'ALL') params.set('status', status);
  params.set('page', String(page));
  params.set('size', String(size));
  const res = await apiRequest(`/staff-attendance?${params.toString()}`);
  return Array.isArray(res?.items) ? res.items : [];
}

/** Định dạng giờ:phút (HH:mm:ss) từ chuỗi LocalDateTime ISO. */
export function formatAttendanceTime(isoStr) {
  if (!isoStr) return '—';
  const d = new Date(isoStr);
  if (Number.isNaN(d.getTime())) return String(isoStr).slice(11, 19) || '—';
  return d.toLocaleTimeString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
}

/** Định dạng ngày + giờ (HH:mm · dd/MM/yyyy) cho cột lịch sử. */
export function formatAttendanceDateTime(isoStr) {
  if (!isoStr) return '—';
  const d = new Date(isoStr);
  if (Number.isNaN(d.getTime())) return String(isoStr);
  const time = d.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
  const date = d.toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' });
  return `${time} · ${date}`;
}

/** Định dạng thời lượng trực (VD: 2g 15p hoặc 45 phút). */
export function formatDurationMinutes(minutes) {
  if (minutes === null || minutes === undefined || Number.isNaN(Number(minutes))) return '—';
  const total = Math.max(0, Math.round(Number(minutes)));
  const h = Math.floor(total / 60);
  const m = total % 60;
  if (h === 0) return `${m} phút`;
  return m === 0 ? `${h} giờ` : `${h}g ${m}p`;
}

export function sourceLabelVi(source) {
  if (source === 'LOGIN') return 'Đăng nhập Web';
  if (source === 'LOGOUT') return 'Đăng xuất Web';
  if (source === 'MANUAL') return 'Bấm thủ công';
  return source || '—';
}
