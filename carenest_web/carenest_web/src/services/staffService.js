import { ApiError, USE_MOCK, apiRequest } from './apiClient.js';

const VALID_SHIFTS = ['MORNING', 'AFTERNOON', 'NIGHT'];
const TONES = ['teal', 'blue', 'purple', 'green'];

function normalizePhone(p) {
  return String(p || '').replace(/\s+/g, '');
}

/** Ánh xạ trực tiếp StaffResponse từ MySQL (qua Spring Boot) sang định dạng hiển thị của Web. */
export function mapBackendStaff(dto, index = 0) {
  const fullName = dto.fullName || 'Nhân viên trực';
  const parts = fullName.trim().split(/\s+/);
  const letter = (parts[parts.length - 1] || fullName).charAt(0).toUpperCase();
  const shortCode = String(dto.id || '').replace(/-/g, '').slice(0, 4).toUpperCase() || String(index + 1).padStart(2, '0');
  return {
    id: dto.id,
    staffCode: dto.staffCode || `STF-${shortCode}`,
    fullName,
    letter,
    tone: TONES[index % TONES.length],
    phone: dto.phone || '',
    backupPhone: dto.backupPhone || '',
    shiftPreference: dto.workShift || 'AFTERNOON',
    dutyStatus: dto.isOnlineOnDuty ? 'ONLINE' : 'OFFLINE',
    accountStatus: dto.accountStatus || 'ACTIVE',
    clusterName: dto.monitoringZone || 'Cụm Camera AI Trung tâm',
    skills: dto.emergencySkills || 'Giám sát Camera AI, Xử lý SOS, Điều phối 115',
    maxConcurrentElders: Number(dto.maxConcurrentElders) || 10,
    notes: dto.dispatchNotes || '',
    joinedAt: dto.createdAt ? String(dto.createdAt).slice(0, 10) : new Date().toISOString().slice(0, 10),
  };
}

/**
 * Kiểm tra dữ liệu đầu vào khi tạo/sửa Monitoring Staff (chỉ dùng SĐT + trường nghiệp vụ giám sát & ứng biến):
 * bắt buộc họ tên, SĐT ≥ 9 chữ số, SĐT dự phòng hợp lệ (nếu nhập), hạn mức hộ giám sát 1–50 và không trùng lặp.
 */
export function validateStaffPayload(payload, existingStaffs = [], editingId = null) {
  const fullName = String(payload.fullName || '').trim();
  const rawCode = String(payload.staffCode || '').trim().toUpperCase();
  const staffCode = rawCode || (USE_MOCK ? `STF-${String(existingStaffs.length + 1).padStart(2, '0')}` : '');
  const phone = normalizePhone(payload.phone);
  const backupPhone = normalizePhone(payload.backupPhone);
  const shiftPreference = payload.shiftPreference || 'AFTERNOON';
  const clusterName = String(payload.clusterName || '').trim();
  const skills = String(payload.skills || '').trim();
  const maxConcurrentElders =
    payload.maxConcurrentElders === '' || payload.maxConcurrentElders === null || payload.maxConcurrentElders === undefined
      ? 10
      : Number(payload.maxConcurrentElders);

  if (!fullName) throw new ApiError(400, 'Vui lòng nhập họ và tên nhân viên.');
  if (!phone || phone.length < 9) {
    throw new ApiError(400, 'Số điện thoại đăng nhập phải có ít nhất 9 chữ số.');
  }
  if (backupPhone && backupPhone.length < 9) {
    throw new ApiError(400, 'Số điện thoại dự phòng (nếu nhập) phải có ít nhất 9 chữ số.');
  }
  if (backupPhone && backupPhone === phone) {
    throw new ApiError(400, 'Số điện thoại dự phòng phải khác số điện thoại đăng nhập chính.');
  }
  if (!VALID_SHIFTS.includes(shiftPreference)) {
    throw new ApiError(400, 'Ca trực mặc định không hợp lệ.');
  }
  if (!Number.isInteger(maxConcurrentElders) || maxConcurrentElders < 1 || maxConcurrentElders > 50) {
    throw new ApiError(400, 'Hạn mức hộ giám sát tối đa phải là số nguyên từ 1 đến 50.');
  }

  const others = existingStaffs.filter((s) => s.id !== editingId);
  if (staffCode && others.some((s) => (s.staffCode || '').toUpperCase() === staffCode)) {
    throw new ApiError(409, `Mã nhân viên ${staffCode} đã tồn tại.`);
  }
  if (others.some((s) => normalizePhone(s.phone) === phone)) {
    throw new ApiError(409, `Số điện thoại ${phone} đã được đăng ký.`);
  }

  const parts = fullName.split(/\s+/);
  const letter = (parts[parts.length - 1] || fullName).charAt(0).toUpperCase();

  return {
    fullName,
    staffCode,
    phone,
    backupPhone,
    letter,
    password: payload.password ? String(payload.password).trim() : '',
    shiftPreference,
    clusterName: clusterName || 'Cụm Camera AI Trung tâm',
    skills: skills || 'Giám sát Camera AI, Xử lý SOS, Điều phối 115',
    maxConcurrentElders,
    notes: String(payload.notes || '').trim(),
    dutyStatus: payload.dutyStatus === 'ONLINE' ? 'ONLINE' : 'OFFLINE',
    accountStatus: payload.accountStatus === 'LOCKED' ? 'LOCKED' : 'ACTIVE',
    tone: payload.tone || TONES[existingStaffs.length % TONES.length],
  };
}

/** Lấy danh sách toàn bộ Monitoring Staff từ Spring Boot (GET /api/v1/staffs) hoặc Mock. */
export async function listStaffs(currentStaffs = []) {
  if (!USE_MOCK) {
    const page = await apiRequest('/staffs?page=0&size=100');
    const items = page?.items || [];
    return items.map((dto, idx) => mapBackendStaff(dto, idx));
  }
  return currentStaffs;
}

/** Lấy chi tiết hồ sơ một Monitoring Staff theo ID. */
export async function getStaffById(id, currentStaffs = []) {
  if (!USE_MOCK) {
    const dto = await apiRequest(`/staffs/${id}`);
    return mapBackendStaff(dto, 0);
  }
  const found = currentStaffs.find((s) => s.id === id);
  if (!found) throw new ApiError(404, 'Không tìm thấy hồ sơ nhân viên.');
  return found;
}

/** Tạo mới hồ sơ Monitoring Staff kèm thông tin nghiệp vụ giám sát (lưu trực tiếp MySQL qua POST /api/v1/staffs). */
export async function createStaff(payload, currentStaffs = []) {
  const clean = validateStaffPayload(payload, currentStaffs);
  if (!USE_MOCK) {
    const dto = await apiRequest('/staffs', {
      method: 'POST',
      body: {
        staffCode: clean.staffCode || null,
        fullName: clean.fullName,
        phone: clean.phone,
        backupPhone: clean.backupPhone || null,
        password: clean.password || '12345678',
        workShift: clean.shiftPreference,
        monitoringZone: clean.clusterName,
        emergencySkills: clean.skills,
        maxConcurrentElders: clean.maxConcurrentElders,
        dispatchNotes: clean.notes || null,
      },
    });
    return mapBackendStaff(dto, currentStaffs.length);
  }
  return {
    id: `stf-${Date.now()}`,
    ...clean,
    joinedAt: new Date().toISOString().slice(0, 10),
  };
}

/** Cập nhật hồ sơ Monitoring Staff hiện có trực tiếp trong MySQL (PUT /api/v1/staffs/{id}). */
export async function updateStaff(id, payload, currentStaffs = []) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy hồ sơ nhân viên.');
  const clean = validateStaffPayload({ ...existing, ...payload }, currentStaffs, id);
  if (!USE_MOCK) {
    const dto = await apiRequest(`/staffs/${id}`, {
      method: 'PUT',
      body: {
        staffCode: clean.staffCode || null,
        fullName: clean.fullName,
        phone: clean.phone,
        backupPhone: clean.backupPhone || null,
        workShift: clean.shiftPreference,
        monitoringZone: clean.clusterName,
        emergencySkills: clean.skills,
        maxConcurrentElders: clean.maxConcurrentElders,
        dispatchNotes: clean.notes || null,
      },
    });
    return mapBackendStaff(dto, currentStaffs.findIndex((s) => s.id === id));
  }
  return { ...existing, ...clean };
}

/** Bật/tắt trạng thái đang trực (ONLINE/OFFLINE) qua PATCH /api/v1/staffs/{id}/duty-status. */
export async function toggleDutyStatus(id, currentStaffs = []) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy nhân viên.');
  if (existing.accountStatus === 'LOCKED') {
    throw new ApiError(409, 'Không thể bật trạng thái đang trực khi tài khoản đang bị khóa.');
  }
  const nextStatus = existing.dutyStatus === 'ONLINE' ? 'OFFLINE' : 'ONLINE';
  if (!USE_MOCK) {
    const dto = await apiRequest(`/staffs/${id}/duty-status`, {
      method: 'PATCH',
      body: { isOnlineOnDuty: nextStatus === 'ONLINE' },
    });
    return mapBackendStaff(dto, currentStaffs.findIndex((s) => s.id === id));
  }
  return { ...existing, dutyStatus: nextStatus };
}

/** Khóa hoặc mở khóa tài khoản Staff (ACTIVE/LOCKED) qua PATCH /api/v1/staffs/{id}/account-status. */
export async function toggleAccountStatus(id, currentStaffs = []) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy nhân viên.');
  const nextAccount = existing.accountStatus === 'ACTIVE' ? 'LOCKED' : 'ACTIVE';
  const nextDuty = nextAccount === 'LOCKED' ? 'OFFLINE' : existing.dutyStatus;
  if (!USE_MOCK) {
    const dto = await apiRequest(`/staffs/${id}/account-status`, {
      method: 'PATCH',
    });
    return mapBackendStaff(dto, currentStaffs.findIndex((s) => s.id === id));
  }
  return { ...existing, accountStatus: nextAccount, dutyStatus: nextDuty };
}
