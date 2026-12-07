import { ApiError, USE_MOCK, apiRequest } from './apiClient.js';

const VALID_SHIFTS = ['MORNING', 'AFTERNOON', 'NIGHT'];

function normalizePhone(p) {
  return String(p || '').replace(/\s+/g, '');
}

/**
 * Kiểm tra dữ liệu đầu vào khi tạo/sửa Monitoring Staff:
 * bắt buộc họ tên, mã nhân viên, email hợp lệ, SĐT ≥ 9 số và không trùng lặp với nhân viên khác.
 */
export function validateStaffPayload(payload, existingStaffs = [], editingId = null) {
  const fullName = String(payload.fullName || '').trim();
  const staffCode = String(payload.staffCode || '').trim().toUpperCase();
  const email = String(payload.email || '').trim().toLowerCase();
  const phone = String(payload.phone || '').trim();
  const shiftPreference = payload.shiftPreference || 'AFTERNOON';

  if (!fullName) throw new ApiError(400, 'Vui lòng nhập họ và tên nhân viên.');
  if (!staffCode) throw new ApiError(400, 'Vui lòng nhập mã nhân viên (VD: STF-05).');
  if (!email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    throw new ApiError(400, 'Email không hợp lệ.');
  }
  if (!phone || normalizePhone(phone).length < 9) {
    throw new ApiError(400, 'Số điện thoại phải có ít nhất 9 chữ số.');
  }
  if (!VALID_SHIFTS.includes(shiftPreference)) {
    throw new ApiError(400, 'Ca trực mặc định không hợp lệ.');
  }

  const others = existingStaffs.filter((s) => s.id !== editingId);
  if (others.some((s) => s.staffCode.toUpperCase() === staffCode)) {
    throw new ApiError(409, `Mã nhân viên ${staffCode} đã tồn tại.`);
  }
  if (others.some((s) => s.email.toLowerCase() === email)) {
    throw new ApiError(409, `Email ${email} đã được sử dụng bởi nhân viên khác.`);
  }
  if (others.some((s) => normalizePhone(s.phone) === normalizePhone(phone))) {
    throw new ApiError(409, `Số điện thoại ${phone} đã được đăng ký.`);
  }

  const parts = fullName.split(/\s+/);
  const letter = (parts[parts.length - 1] || fullName).charAt(0).toUpperCase();

  return {
    fullName,
    staffCode,
    email,
    phone,
    letter,
    shiftPreference,
    clusterName: String(payload.clusterName || '').trim() || 'Chưa phân cụm',
    skills: String(payload.skills || '').trim() || 'Trực Camera AI & xử lý SOS',
    notes: String(payload.notes || '').trim(),
    dutyStatus: payload.dutyStatus === 'ONLINE' ? 'ONLINE' : 'OFFLINE',
    accountStatus: payload.accountStatus === 'LOCKED' ? 'LOCKED' : 'ACTIVE',
    tone: payload.tone || 'teal',
  };
}

/** Lấy danh sách toàn bộ Monitoring Staff (gọi GET /api/v1/staffs khi nối Backend). */
export async function listStaffs(currentStaffs) {
  if (!USE_MOCK) return apiRequest('/staffs');
  return currentStaffs;
}

/** Lấy chi tiết hồ sơ một Monitoring Staff theo ID. */
export async function getStaffById(id, currentStaffs) {
  if (!USE_MOCK) return apiRequest(`/staffs/${id}`);
  const found = currentStaffs.find((s) => s.id === id);
  if (!found) throw new ApiError(404, 'Không tìm thấy hồ sơ nhân viên.');
  return found;
}

/** Tạo mới hồ sơ Monitoring Staff sau khi kiểm tra hợp lệ và chống trùng lặp. */
export async function createStaff(payload, currentStaffs) {
  const clean = validateStaffPayload(payload, currentStaffs);
  if (!USE_MOCK) {
    return apiRequest('/staffs', {
      method: 'POST',
      body: { email: clean.email, fullName: clean.fullName, phone: clean.phone, workShift: clean.shiftPreference },
    });
  }
  const tones = ['teal', 'blue', 'purple', 'green'];
  const created = {
    id: `stf-${Date.now()}`,
    ...clean,
    tone: tones[currentStaffs.length % tones.length],
    joinedAt: new Date().toISOString().slice(0, 10),
  };
  return created;
}

/** Cập nhật hồ sơ Monitoring Staff hiện có và xác thực chống trùng mã/email/SĐT. */
export async function updateStaff(id, payload, currentStaffs) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy hồ sơ nhân viên.');
  const clean = validateStaffPayload({ ...existing, ...payload }, currentStaffs, id);
  if (!USE_MOCK) {
    return apiRequest(`/staffs/${id}`, {
      method: 'PUT',
      body: { email: clean.email, fullName: clean.fullName, phone: clean.phone, workShift: clean.shiftPreference },
    });
  }
  return { ...existing, ...clean };
}

/** Bật/tắt trạng thái đang trực (ONLINE/OFFLINE); chặn bật trực nếu tài khoản đang bị khóa. */
export async function toggleDutyStatus(id, currentStaffs) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy nhân viên.');
  if (existing.accountStatus === 'LOCKED') {
    throw new ApiError(409, 'Không thể bật trạng thái đang trực khi tài khoản đang bị khóa.');
  }
  const nextStatus = existing.dutyStatus === 'ONLINE' ? 'OFFLINE' : 'ONLINE';
  if (!USE_MOCK) {
    return apiRequest(`/staffs/${id}/duty-status`, {
      method: 'PATCH',
      body: { isOnlineOnDuty: nextStatus === 'ONLINE' },
    });
  }
  return { ...existing, dutyStatus: nextStatus };
}

/** Khóa hoặc mở khóa tài khoản Staff (ACTIVE/LOCKED); tự động tắt trạng thái trực khi khóa. */
export async function toggleAccountStatus(id, currentStaffs) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy nhân viên.');
  const nextAccount = existing.accountStatus === 'ACTIVE' ? 'LOCKED' : 'ACTIVE';
  const nextDuty = nextAccount === 'LOCKED' ? 'OFFLINE' : existing.dutyStatus;
  if (!USE_MOCK) {
    return apiRequest(`/staffs/${id}/account-status`, {
      method: 'PATCH',
    });
  }
  return { ...existing, accountStatus: nextAccount, dutyStatus: nextDuty };
}
