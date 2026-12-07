import { ApiError, USE_MOCK, apiRequest } from './apiClient.js';

function toMinutes(hhmm) {
  const [h, m] = String(hhmm || '00:00').split(':').map(Number);
  if (Number.isNaN(h) || Number.isNaN(m)) return null;
  return h * 60 + m;
}

function toRange(startStr, endStr) {
  const s = toMinutes(startStr);
  const e = toMinutes(endStr);
  if (s === null || e === null || s === e) return null;
  // Hỗ trợ ca đêm qua nửa đêm (VD: 22:00 -> 06:00 thành 1320 -> 1800)
  return [s, e > s ? e : e + 1440];
}

/**
 * Kiểm tra hai khung giờ ca trực có giao nhau hay không (hỗ trợ cả ca đêm vắt qua 00:00 như 22:00–06:00).
 */
export function intervalsOverlap(startA, endA, startB, endB) {
  const rA = toRange(startA, endA);
  const rB = toRange(startB, endB);
  if (!rA || !rB) return false;
  return rA[0] < rB[1] && rB[0] < rA[1];
}

/**
 * Kiểm tra dữ liệu ca trực và phát hiện xung đột (409 Conflict):
 * chặn tài khoản bị khóa, chặn trùng lịch cùng Staff và chặn gán cùng Người cao tuổi cho 2 Staff giao giờ.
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
  if (!toRange(shiftStart, shiftEnd)) {
    throw new ApiError(400, 'Giờ bắt đầu và giờ kết thúc ca trực không hợp lệ.');
  }
  if (!Array.isArray(elderlyIds) || elderlyIds.length === 0) {
    throw new ApiError(400, 'Vui lòng chọn ít nhất 1 người cao tuổi cho ca trực này.');
  }

  const sameDayOthers = existingShifts.filter(
    (s) => s.id !== editingId && s.shiftDate === shiftDate && s.status !== 'CANCELLED'
  );

  // 1. Kiểm tra trùng ca của cùng 1 Staff
  const staffConflict = sameDayOthers.find(
    (s) => s.staffId === staffId && intervalsOverlap(shiftStart, shiftEnd, s.shiftStart, s.shiftEnd)
  );
  if (staffConflict) {
    throw new ApiError(
      409,
      `Trùng lịch nhân viên: ${staff.fullName} (${staff.staffCode}) đã có ca trực ${staffConflict.shiftStart}–${staffConflict.shiftEnd} ngày ${shiftDate}.`
    );
  }

  // 2. Kiểm tra trùng người cao tuổi bị gán cho 2 Staff trong cùng khung giờ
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

/** Lấy danh sách ca trực giám sát (gọi GET /api/v1/shifts khi nối Backend). */
export async function listShifts(currentShifts) {
  if (!USE_MOCK) return apiRequest('/shifts');
  return currentShifts;
}

/** Tạo ca trực mới sau khi vượt qua kiểm tra xung đột lịch. */
export async function createShift(payload, currentShifts, staffs, families) {
  const clean = validateShiftPayload(payload, currentShifts, staffs, families);
  if (!USE_MOCK) {
    return apiRequest('/shifts', {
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
  }
  return {
    id: `shf-${Date.now()}`,
    ...clean,
  };
}

/** Cập nhật thông tin ca trực và danh sách người cao tuổi phụ trách. */
export async function updateShift(id, payload, currentShifts, staffs, families) {
  const existing = currentShifts.find((s) => s.id === id);
  if (!existing) throw new ApiError(404, 'Không tìm thấy ca trực.');
  const clean = validateShiftPayload({ ...existing, ...payload }, currentShifts, staffs, families, id);
  if (!USE_MOCK) {
    return apiRequest(`/shifts/${id}`, {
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
  }
  return { ...existing, ...clean };
}

/** Xóa ca trực theo ID. */
export async function deleteShift(id, currentShifts) {
  if (!currentShifts.some((s) => s.id === id)) {
    throw new ApiError(404, 'Không tìm thấy ca trực cần xóa.');
  }
  if (!USE_MOCK) {
    return apiRequest(`/shifts/${id}`, { method: 'DELETE' });
  }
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

/** Tìm Staff chịu trách nhiệm giám sát người cao tuổi (ưu tiên ca ACTIVE → SCHEDULED → Staff ONLINE). */
export function findResponsibleStaffForElderly(elderlyId, shifts = [], staffs = []) {
  // Ưu tiên ca ACTIVE, sau đó SCHEDULED, sau đó bất kỳ nhân viên ONLINE nào
  const activeShift = shifts.find((s) => s.status === 'ACTIVE' && s.elderlyIds.includes(elderlyId));
  if (activeShift) {
    const found = staffs.find((st) => st.id === activeShift.staffId);
    if (found) return found;
  }
  const scheduledShift = shifts.find((s) => s.status === 'SCHEDULED' && s.elderlyIds.includes(elderlyId));
  if (scheduledShift) {
    const found = staffs.find((st) => st.id === scheduledShift.staffId);
    if (found) return found;
  }
  return staffs.find((st) => st.dutyStatus === 'ONLINE' && st.accountStatus === 'ACTIVE') || staffs[0] || null;
}
