import { ApiError, apiRequest } from './apiClient.js';

export const TEMPLATE_TRIGGER_SOURCES = {
  WATCH_SOS: { label: 'Nút SOS Đồng hồ', short: 'Watch SOS', tone: 'red' },
  CAMERA_STROKE: { label: 'Camera AI (Ngã / Đột quỵ)', short: 'Camera AI', tone: 'purple' },
  WATCH_VITAL_VIOLATION: { label: 'Chỉ số Sinh tồn vượt ngưỡng', short: 'Sinh tồn AI', tone: 'orange' },
  NO_RESPONSE: { label: 'Không phản hồi trên đồng hồ', short: 'Không phản hồi', tone: 'teal' },
};

export function getTriggerSourceMeta(source) {
  const clean = String(source || '').trim();
  if (TEMPLATE_TRIGGER_SOURCES[clean]) {
    return TEMPLATE_TRIGGER_SOURCES[clean];
  }
  return {
    label: clean || 'Tình huống tùy chỉnh',
    short: clean || 'Tùy chỉnh',
    tone: 'blue',
  };
}

export function normalizeTriggerSourceForApi(source) {
  const clean = String(source || '').trim();
  if (!clean) return '';
  if (clean === 'WATCH_VITAL') return 'WATCH_VITAL_VIOLATION';
  return clean;
}

/** Lấy danh sách mẫu câu hỏi xác minh trực tiếp từ MySQL (GET /api/v1/verification-templates). */
export async function listTemplates({ triggerSource = null, activeOnly = false } = {}) {
  const params = new URLSearchParams();
  if (triggerSource) params.set('triggerSource', normalizeTriggerSourceForApi(triggerSource));
  if (activeOnly) params.set('activeOnly', 'true');
  const qs = params.toString();
  const data = await apiRequest(`/verification-templates${qs ? `?${qs}` : ''}`);
  return Array.isArray(data) ? data : [];
}

/** Tạo mẫu câu hỏi xác minh mới trong MySQL (POST /api/v1/verification-templates). */
export async function createTemplate(payload) {
  const triggerSource = normalizeTriggerSourceForApi(payload.triggerSource);
  const cleanQuestions = (payload.questions || []).map((q) => String(q || '').trim()).filter(Boolean);
  if (!triggerSource) throw new ApiError(400, 'Vui lòng nhập hoặc chọn loại tình huống cảnh báo.');
  if (!payload.title?.trim()) throw new ApiError(400, 'Vui lòng nhập tiêu đề mẫu câu hỏi.');
  if (!cleanQuestions.length) throw new ApiError(400, 'Cần có ít nhất 1 câu hỏi xác minh.');

  return apiRequest('/verification-templates', {
    method: 'POST',
    body: {
      triggerSource,
      title: payload.title.trim(),
      questions: cleanQuestions,
      sortOrder: payload.sortOrder ? Number(payload.sortOrder) : null,
      isActive: payload.isActive ?? true,
    },
  });
}

/** Cập nhật mẫu câu hỏi xác minh trong MySQL (PUT /api/v1/verification-templates/{id}). */
export async function updateTemplate(id, payload) {
  const triggerSource = normalizeTriggerSourceForApi(payload.triggerSource);
  const cleanQuestions = (payload.questions || []).map((q) => String(q || '').trim()).filter(Boolean);
  if (!triggerSource) throw new ApiError(400, 'Vui lòng nhập hoặc chọn loại tình huống cảnh báo.');
  if (!payload.title?.trim()) throw new ApiError(400, 'Vui lòng nhập tiêu đề mẫu câu hỏi.');
  if (!cleanQuestions.length) throw new ApiError(400, 'Cần có ít nhất 1 câu hỏi xác minh.');

  return apiRequest(`/verification-templates/${id}`, {
    method: 'PUT',
    body: {
      triggerSource,
      title: payload.title.trim(),
      questions: cleanQuestions,
      sortOrder: payload.sortOrder ? Number(payload.sortOrder) : null,
      isActive: payload.isActive ?? true,
    },
  });
}

/** Đổi thứ tự hiển thị (kéo-thả theo sortOrder hoặc UP/DOWN) trực tiếp trong MySQL (PATCH /api/v1/verification-templates/{id}/reorder). */
export async function reorderTemplate(id, target) {
  const body =
    typeof target === 'number'
      ? { sortOrder: target }
      : typeof target === 'object' && target !== null
        ? target
        : { direction: target };
  return apiRequest(`/verification-templates/${id}/reorder`, {
    method: 'PATCH',
    body,
  });
}

/** Bật/tắt kích hoạt mẫu câu hỏi trực tiếp trong MySQL (PATCH /api/v1/verification-templates/{id}/toggle). */
export async function toggleTemplate(id) {
  return apiRequest(`/verification-templates/${id}/toggle`, { method: 'PATCH' });
}

/** Xóa mẫu câu hỏi trực tiếp trong MySQL (DELETE /api/v1/verification-templates/{id}). */
export async function deleteTemplate(id) {
  await apiRequest(`/verification-templates/${id}`, { method: 'DELETE' });
}
