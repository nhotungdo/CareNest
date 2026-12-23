import { ApiError, apiRequest } from './apiClient.js';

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
    clusterName: dto.monitoringZone || 'Chưa gán địa bàn',
    skills: dto.emergencySkills || '',
    maxConcurrentElders: Number(dto.maxConcurrentElders) || 10,
    notes: dto.dispatchNotes || '',
    joinedAt: dto.createdAt ? String(dto.createdAt).slice(0, 10) : '',
    lastCheckInAt: dto.lastCheckInAt || null,
    lastCheckOutAt: dto.lastCheckOutAt || null,
    assignedElderIds: Array.isArray(dto.assignedElderIds) ? dto.assignedElderIds : [],
  };
}

/**
 * Kiểm tra dữ liệu đầu vào khi tạo/sửa Monitoring Staff (chỉ dùng SĐT + trường nghiệp vụ giám sát & ứng biến).
 */
export function validateStaffPayload(payload, existingStaffs = [], editingId = null) {
  const fullName = String(payload.fullName || '').trim();
  const staffCode = String(payload.staffCode || '').trim().toUpperCase();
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
  if (fullName.length > 20 || !/^\p{L}[\p{L}\p{M} .'-]*$/u.test(fullName)) {
    throw new ApiError(400, 'Họ tên chỉ được chứa chữ cái, khoảng trắng, dấu chấm, nháy hoặc gạch nối (tối đa 20 ký tự).');
  }
  if (!/^0\d{9}$/.test(phone)) {
    throw new ApiError(400, 'Số điện thoại đăng nhập phải gồm đúng 10 chữ số và bắt đầu bằng 0.');
  }
  if (backupPhone && !/^0\d{9}$/.test(backupPhone)) {
    throw new ApiError(400, 'Số điện thoại dự phòng phải gồm đúng 10 chữ số và bắt đầu bằng 0.');
  }
  if (backupPhone && backupPhone === phone) {
    throw new ApiError(400, 'Số điện thoại dự phòng phải khác số điện thoại đăng nhập chính.');
  }
  if (!VALID_SHIFTS.includes(shiftPreference)) {
    throw new ApiError(400, 'Ca trực mặc định không hợp lệ.');
  }
  if (!staffCode || staffCode.length > 8 || !/^[A-Z0-9][A-Z0-9_-]*$/.test(staffCode)) {
    throw new ApiError(400, 'Mã Staff là bắt buộc, chỉ gồm chữ, số, gạch ngang hoặc gạch dưới (tối đa 8 ký tự).');
  }
  if (!clusterName || clusterName.length > 120) {
    throw new ApiError(400, 'Vui lòng nhập khu vực/địa bàn phụ trách (tối đa 120 ký tự).');
  }
  if (!skills || skills.length > 255) {
    throw new ApiError(400, 'Vui lòng nhập kỹ năng (tối đa 255 ký tự).');
  }
  const password = payload.password ? String(payload.password).trim() : '';
  if (password && password.length !== 8) {
    throw new ApiError(400, 'Mật khẩu phải gồm đúng 8 ký tự.');
  }
  if (!Number.isInteger(maxConcurrentElders) || maxConcurrentElders < 1 || maxConcurrentElders > 10) {
    throw new ApiError(400, 'Hạn mức hộ giám sát tối đa phải là số nguyên từ 1 đến 10.');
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
    password,
    shiftPreference,
    clusterName: clusterName || 'Trung tâm Giám sát Smartwatch AI',
    skills: skills || 'Giám sát Smartwatch AI, Xử lý SOS, Điều phối 115',
    maxConcurrentElders,
    notes: String(payload.notes || '').trim(),
    dutyStatus: payload.dutyStatus === 'ONLINE' ? 'ONLINE' : 'OFFLINE',
    accountStatus: payload.accountStatus === 'LOCKED' ? 'LOCKED' : 'ACTIVE',
    tone: payload.tone || TONES[existingStaffs.length % TONES.length],
  };
}

/** Lấy danh sách toàn bộ Monitoring Staff trực tiếp từ MySQL (GET /api/v1/staffs). */
export async function listStaffs() {
  const page = await apiRequest('/staffs?page=0&size=100');
  const items = page?.items || [];
  return items.map((dto, idx) => mapBackendStaff(dto, idx));
}

/** Lấy chi tiết hồ sơ một Monitoring Staff theo ID từ MySQL (GET /api/v1/staffs/{id}). */
export async function getStaffById(id) {
  const dto = await apiRequest(`/staffs/${id}`);
  return mapBackendStaff(dto, 0);
}

/** Tạo mới hồ sơ Monitoring Staff lưu trực tiếp MySQL (POST /api/v1/staffs). */
export async function createStaff(payload, currentStaffs = []) {
  const clean = validateStaffPayload(payload, currentStaffs);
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

/** Cập nhật hồ sơ Monitoring Staff trực tiếp trong MySQL (PUT /api/v1/staffs/{id}). */
export async function updateStaff(id, payload, currentStaffs = []) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy hồ sơ nhân viên.');
  const clean = validateStaffPayload({ ...existing, ...payload }, currentStaffs, id);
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

/** Bước 1: Phân công danh sách hộ người cao tuổi cần giám sát cho Staff (PUT /api/v1/staffs/{id}/assigned-elders). */
export async function assignStaffElders(staffId, elderIds = [], note = null, currentStaffs = []) {
  const existing = currentStaffs.find((s) => s.id === staffId);
  if (existing && existing.accountStatus === 'LOCKED') {
    throw new ApiError(409, `Tài khoản ${existing.fullName} đang bị khóa, không thể phân công hộ.`);
  }
  const uniqueIds = [...new Set((elderIds || []).filter(Boolean))];
  if (existing?.maxConcurrentElders && uniqueIds.length > existing.maxConcurrentElders) {
    throw new ApiError(
      409,
      `Vượt hạn mức giám sát của ${existing.fullName}: tối đa ${existing.maxConcurrentElders} hộ (đang chọn ${uniqueIds.length}).`
    );
  }
  const dto = await apiRequest(`/staffs/${staffId}/assigned-elders`, {
    method: 'PUT',
    body: {
      elderIds: uniqueIds,
      note: note ? String(note).trim() : null,
    },
  });
  return mapBackendStaff(dto, Math.max(0, currentStaffs.findIndex((s) => s.id === staffId)));
}

/** Bật/tắt trạng thái đang trực (ONLINE/OFFLINE) trong MySQL (PATCH /api/v1/staffs/{id}/duty-status). */
export async function toggleDutyStatus(id, currentStaffs = []) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy nhân viên.');
  if (existing.accountStatus === 'LOCKED') {
    throw new ApiError(409, 'Không thể bật trạng thái đang trực khi tài khoản đang bị khóa.');
  }
  const nextStatus = existing.dutyStatus === 'ONLINE' ? 'OFFLINE' : 'ONLINE';
  const dto = await apiRequest(`/staffs/${id}/duty-status`, {
    method: 'PATCH',
    body: { isOnlineOnDuty: nextStatus === 'ONLINE' },
  });
  return mapBackendStaff(dto, currentStaffs.findIndex((s) => s.id === id));
}

/** Khóa hoặc mở khóa tài khoản Staff trong MySQL (PATCH /api/v1/staffs/{id}/account-status). */
export async function toggleAccountStatus(id, currentStaffs = []) {
  const existing = currentStaffs.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy nhân viên.');
  const dto = await apiRequest(`/staffs/${id}/account-status`, {
    method: 'PATCH',
  });
  return mapBackendStaff(dto, currentStaffs.findIndex((s) => s.id === id));
}
