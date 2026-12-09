import { ApiError, apiRequest } from './apiClient.js';
import { formatLocalDate } from '../data/constants.js';

function toMinutes(hhmm) {
  const [h, m] = String(hhmm || '00:00').split(':').map(Number);
  if (Number.isNaN(h) || Number.isNaN(m)) return null;
  return h * 60 + m;
}

function toRange(startStr, endStr) {
  const s = toMinutes(startStr);
  const e = toMinutes(endStr);
  if (s === null || e === null || s === e) return null;
  return [s, e > s ? e : e + 1440];
}

function hhmm(timeStr) {
  return String(timeStr || '00:00').slice(0, 5);
}

function calcAge(dob) {
  if (!dob) return null;
  const birth = new Date(dob);
  if (Number.isNaN(birth.getTime())) return null;
  const now = new Date();
  let age = now.getFullYear() - birth.getFullYear();
  const m = now.getMonth() - birth.getMonth();
  if (m < 0 || (m === 0 && now.getDate() < birth.getDate())) age -= 1;
  return age;
}

/** Ánh xạ ShiftResponse từ Spring Boot (MySQL) sang định dạng hiển thị của ShiftPlanner. */
export function mapBackendShift(dto) {
  return {
    id: dto.id,
    staffId: dto.staffId,
    shiftDate: dto.shiftDate,
    shiftType: dto.workShift || 'AFTERNOON',
    shiftStart: hhmm(dto.shiftStart),
    shiftEnd: hhmm(dto.shiftEnd),
    elderlyIds: Array.isArray(dto.elderIds) ? dto.elderIds : [],
    status: dto.shiftStatus || 'SCHEDULED',
    note: dto.note || '',
  };
}

/** Ánh xạ ElderResponse thật từ MySQL (elders + family_members + cameras + smartwatches + vital_records). */
export function mapBackendElder(dto, index = 0) {
  const tones = ['teal', 'blue', 'green', 'purple'];
  const fullName = dto.fullName || 'Người cao tuổi';
  const parts = fullName.trim().split(/\s+/);
  const letter = (parts[parts.length - 1] || fullName).charAt(0).toUpperCase();
  return {
    id: dto.id,
    letter,
    tone: tones[index % tones.length],
    name: fullName,
    age: calcAge(dto.dateOfBirth),
    address: dto.homeAddress || 'Chưa cập nhật địa chỉ',
    relative: dto.guardianName || 'Chưa liên kết người giám hộ',
    relation: dto.relationshipWithFamily || 'Người giám hộ',
    phone: dto.guardianPhone || dto.localEmergencyPhone || '115',
    localEmergencyPhone: dto.localEmergencyPhone || '115',
    cam: dto.cameraSerialNumber || 'Chưa gán Camera',
    room: dto.cameraRoomName || 'Chưa rõ phòng',
    bpm: dto.latestHeartRate ?? '--',
    spo2: dto.latestSpo2 ?? '--',
    watchBattery: dto.watchBatteryPercent ?? '--',
    watchOnline: dto.watchConnected ?? false,
    medicalHistory: dto.medicalHistoryNotes || 'Chưa có ghi chú tiền sử y tế.',
    status: dto.profileStatus === 'ACTIVE' ? 'Đang theo dõi' : 'Ổn định',
  };
}

/**
 * Kiểm tra hai khung giờ ca trực có giao nhau hay không (hỗ trợ cả ca đêm vắt qua 00:00 như 23:00–07:00).
 */
export function intervalsOverlap(startA, endA, startB, endB) {
  const rA = toRange(startA, endA);
  const rB = toRange(startB, endB);
  if (!rA || !rB) return false;
  return rA[0] < rB[1] && rB[0] < rA[1];
}

/**
 * Kiểm tra dữ liệu ca trực và phát hiện xung đột trước khi gọi Backend (409 Conflict).
 */
export function validateShiftPayload(payload, existingShifts = [], staffs = [], families = [], editingId = null) {
  const { staffId, shiftDate, shiftType, shiftStart, shiftEnd, elderlyIds = [], note = '', status = 'SCHEDULED' } = payload;

  if (!staffId) throw new ApiError(400, 'Vui lòng chọn nhân viên trực ca.');
  const staff = staffs.find((s) => s.id === staffId);
  if (!staff) throw new ApiError(404, 'Nhân viên được chọn không tồn tại.');
  if (staff.accountStatus === 'LOCKED') {
    throw new ApiError(409, `Nhân viên ${staff.fullName} (${staff.staffCode}) đang bị khóa tài khoản, không thể phân ca.`);
  }
  if (!shiftDate) throw new ApiError(400, 'Vui lòng chọn ngày trực.');
  const todayStr = formatLocalDate();
  if (!editingId && shiftDate < todayStr) {
    throw new ApiError(400, 'Không thể đặt lịch ca trực mới cho ngày đã qua. Vui lòng chọn hôm nay hoặc ngày trong tương lai.');
  }
  if (!toRange(shiftStart, shiftEnd)) {
    throw new ApiError(400, 'Giờ bắt đầu và giờ kết thúc ca trực không hợp lệ.');
  }
  if (!Array.isArray(elderlyIds) || elderlyIds.length === 0) {
    throw new ApiError(400, 'Vui lòng chọn ít nhất 1 người cao tuổi cho ca trực này.');
  }
  if (staff.maxConcurrentElders && elderlyIds.length > staff.maxConcurrentElders) {
    throw new ApiError(
      409,
      `Vượt ngưỡng giám sát an toàn: ${staff.fullName} chỉ nhận tối đa ${staff.maxConcurrentElders} người cao tuổi/ca (đang chọn ${elderlyIds.length}).`
    );
  }

  const sameDayOthers = existingShifts.filter(
    (s) => s.id !== editingId && s.shiftDate === shiftDate && s.status !== 'CANCELLED'
  );

  const staffConflict = sameDayOthers.find(
    (s) => s.staffId === staffId && intervalsOverlap(shiftStart, shiftEnd, s.shiftStart, s.shiftEnd)
  );
  if (staffConflict) {
    throw new ApiError(
      409,
      `Trùng lịch nhân viên: ${staff.fullName} (${staff.staffCode}) đã có ca trực ${staffConflict.shiftStart}–${staffConflict.shiftEnd} ngày ${shiftDate}.`
    );
  }

  for (const existing of sameDayOthers) {
    if (!intervalsOverlap(shiftStart, shiftEnd, existing.shiftStart, existing.shiftEnd)) continue;
    const overlapElderlyId = elderlyIds.find((eid) => existing.elderlyIds.includes(eid));
    if (overlapElderlyId) {
      const elder = families.find((f) => f.id === overlapElderlyId);
      const otherStaff = staffs.find((s) => s.id === existing.staffId);
      throw new ApiError(
        409,
        `Trùng phân công người cao tuổi: ${elder?.name || overlapElderlyId} đã được gán cho ${otherStaff?.fullName || existing.staffId} (${existing.shiftStart}–${existing.shiftEnd}).`
      );
    }
  }

  return {
    staffId,
    shiftDate,
    shiftType: shiftType || 'AFTERNOON',
    shiftStart,
    shiftEnd,
    elderlyIds: [...new Set(elderlyIds)],
    status,
    note: String(note || '').trim(),
  };
}

/** Lấy danh sách ca trực giám sát trực tiếp từ MySQL (GET /api/v1/shifts, hỗ trợ lọc theo ngày cụ thể). */
export async function listShifts(date = null) {
  const query = date ? `?date=${encodeURIComponent(date)}&page=0&size=100` : '?page=0&size=100';
  const page = await apiRequest(`/shifts${query}`);
  return (page?.items || []).map(mapBackendShift);
}

/** Lấy danh sách người cao tuổi thật trực tiếp từ MySQL (GET /api/v1/elders). */
export async function listElders() {
  const page = await apiRequest('/elders?page=0&size=100');
  const items = page?.items || [];
  return items.map((dto, idx) => mapBackendElder(dto, idx));
}

/** Lấy danh sách ca trực và người cao tuổi được phân công cho Staff hiện tại từ MySQL (GET /api/v1/staffs/me/elders). */
export async function listMyAssignedShifts(staffId) {
  const rows = (await apiRequest('/staffs/me/elders')) || [];
  const byShift = new Map();
  for (const row of rows) {
    if (!byShift.has(row.shiftId)) {
      byShift.set(row.shiftId, {
        id: row.shiftId,
        staffId,
        shiftDate: row.shiftDate,
        shiftType: row.workShift || 'AFTERNOON',
        shiftStart: hhmm(row.shiftStart),
        shiftEnd: hhmm(row.shiftEnd),
        elderlyIds: [],
        status: row.shiftStatus || 'SCHEDULED',
        note: '',
      });
    }
    const sh = byShift.get(row.shiftId);
    if (row.elderId && !sh.elderlyIds.includes(row.elderId)) {
      sh.elderlyIds.push(row.elderId);
    }
  }
  return Array.from(byShift.values());
}

/** Tạo ca trực mới trực tiếp trong MySQL (POST /api/v1/shifts). */
export async function createShift(payload, currentShifts, staffs, families) {
  const clean = validateShiftPayload(payload, currentShifts, staffs, families);
  const dto = await apiRequest('/shifts', {
    method: 'POST',
    body: {
      staffId: clean.staffId,
      shiftDate: clean.shiftDate,
      workShift: clean.shiftType,
      shiftStart: clean.shiftStart,
      shiftEnd: clean.shiftEnd,
      elderIds: clean.elderlyIds,
      shiftStatus: clean.status,
      note: clean.note,
    },
  });
  return mapBackendShift(dto);
}

/** Cập nhật thông tin ca trực trực tiếp trong MySQL (PUT /api/v1/shifts/{id}). */
export async function updateShift(id, payload, currentShifts, staffs, families) {
  const existing = currentShifts.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy ca trực.');
  const clean = validateShiftPayload({ ...existing, ...payload }, currentShifts, staffs, families, id);
  const dto = await apiRequest(`/shifts/${id}`, {
    method: 'PUT',
    body: {
      staffId: clean.staffId,
      shiftDate: clean.shiftDate,
      workShift: clean.shiftType,
      shiftStart: clean.shiftStart,
      shiftEnd: clean.shiftEnd,
      elderIds: clean.elderlyIds,
      shiftStatus: clean.status,
      note: clean.note,
    },
  });
  return mapBackendShift(dto);
}

/** Xóa ca trực trực tiếp trong MySQL (DELETE /api/v1/shifts/{id}). */
export async function deleteShift(id, currentShifts) {
  if (!currentShifts.some((s) => s.id === id)) {
    throw new ApiError(404, 'Không tìm thấy ca trực cần xóa.');
  }
  await apiRequest(`/shifts/${id}`, { method: 'DELETE' });
  return { deletedId: id };
}

/** Lấy danh sách người cao tuổi duy nhất đang được gán cho một Staff trong các ca ACTIVE/SCHEDULED. */
export function getAssignedElderlyForStaff(staffId, shifts = [], families = []) {
  const myShifts = shifts.filter(
    (s) => s.staffId === staffId && (s.status === 'ACTIVE' || s.status === 'SCHEDULED')
  );
  const elderlyMap = new Map();
  for (const sh of myShifts) {
    for (const eid of sh.elderlyIds) {
      if (!elderlyMap.has(eid)) {
        const elder = families.find((f) => f.id === eid);
        if (elder) {
          elderlyMap.set(eid, { ...elder, activeShift: sh });
        }
      }
    }
  }
  return Array.from(elderlyMap.values());
}
