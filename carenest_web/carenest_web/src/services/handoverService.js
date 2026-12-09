import { ApiError, apiRequest } from './apiClient.js';

export const DEFAULT_HANDOVER_CHECKLIST = [
  { label: 'Đã rà soát toàn bộ cảnh báo SOS / Camera AI còn mở', checked: false },
  { label: 'Đã bàn giao các ca đã điều phối 115 và liên hệ Người giám hộ', checked: false },
  { label: 'Đã kiểm tra kết nối Camera AI và pin Đồng hồ các hộ trực', checked: false },
  { label: 'Đã ghi chú các hộ cần đo lại chỉ số hoặc theo dõi sát', checked: false },
  { label: 'Đã xác nhận nhân sự nhận ca kế tiếp sẵn sàng trực', checked: false },
];

/** Lấy toàn bộ dữ liệu tổng hợp họp ca thật từ MySQL (GET /api/v1/shift-handovers/briefing). */
export async function getShiftBriefing({ date = null, workShift = null } = {}) {
  const params = new URLSearchParams();
  if (date) params.set('date', date);
  if (workShift && workShift !== 'ALL') params.set('workShift', workShift);
  const qs = params.toString();
  return apiRequest(`/shift-handovers/briefing${qs ? `?${qs}` : ''}`);
}

/** Lấy danh sách lịch sử biên bản họp ca từ MySQL (GET /api/v1/shift-handovers). */
export async function listShiftHandovers({ date = null, workShift = null } = {}) {
  const params = new URLSearchParams();
  if (date) params.set('date', date);
  if (workShift && workShift !== 'ALL') params.set('workShift', workShift);
  const qs = params.toString();
  const rows = await apiRequest(`/shift-handovers${qs ? `?${qs}` : ''}`);
  return Array.isArray(rows) ? rows : [];
}

/** Nhân viên ca trước tạo & gửi biên bản bàn giao ca vào MySQL (POST /api/v1/shift-handovers). */
export async function createShiftHandover(payload) {
  if (!payload.summaryNote?.trim()) {
    throw new ApiError(400, 'Vui lòng nhập tóm tắt diễn biến ca trực trước khi gửi biên bản.');
  }
  return apiRequest('/shift-handovers', {
    method: 'POST',
    body: {
      shiftId: payload.shiftId || null,
      shiftDate: payload.shiftDate,
      workShift: payload.workShift,
      summaryNote: payload.summaryNote.trim(),
      urgentCasesNote: payload.urgentCasesNote?.trim() || null,
      deviceIssuesNote: payload.deviceIssuesNote?.trim() || null,
      checklist: Array.isArray(payload.checklist) ? payload.checklist : [],
    },
  });
}

/** Nhân viên ca sau xác nhận nhận bàn giao ca trong MySQL (PATCH /api/v1/shift-handovers/{id}/acknowledge). */
export async function acknowledgeShiftHandover(id, receiverNote = '') {
  return apiRequest(`/shift-handovers/${id}/acknowledge`, {
    method: 'PATCH',
    body: { receiverNote: receiverNote?.trim() || null },
  });
}
