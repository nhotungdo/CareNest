import { apiRequest } from './apiClient.js';

export const VOICE_STATUS_META = {
  REQUESTED: { label: 'Đang chờ kết nối', tone: 'warn', icon: 'ring_volume' },
  CONNECTED: { label: 'Đang trò chuyện', tone: 'ok', icon: 'record_voice_over' },
  COMPLETED: { label: 'Đã hoàn tất', tone: 'muted', icon: 'check_circle' },
  CANCELLED: { label: 'Đã hủy', tone: 'muted', icon: 'cancel' },
  ESCALATED: { label: 'Đã chuyển SOS', tone: 'danger', icon: 'emergency' },
};

export const QUICK_STAFF_REPLIES = [
  'Cháu nghe rõ rồi ạ, bác đang thấy trong người thế nào?',
  'Bác cứ ngồi yên hít thở đều nhé, cháu đang theo dõi qua camera.',
  'Bác đã uống thuốc theo lịch hôm nay chưa ạ?',
  'Cháu sẽ báo ngay cho người nhà của bác biết ạ.',
  'Nếu bác thấy chóng mặt hoặc khó thở, cháu sẽ điều phối cấp cứu 115 ngay.',
];

export async function listVoiceSupportSessions({ elderId, status } = {}) {
  const params = new URLSearchParams();
  if (elderId) params.set('elderId', elderId);
  if (status) params.set('status', status);
  const qs = params.toString();
  const data = await apiRequest(`/voice-support${qs ? `?${qs}` : ''}`);
  return Array.isArray(data) ? data : [];
}

export async function getVoiceSupportSession(id) {
  return apiRequest(`/voice-support/${id}`);
}

export async function acceptVoiceSupportSession(id) {
  return apiRequest(`/voice-support/${id}/accept`, { method: 'PATCH' });
}

export async function sendVoiceSupportMessage(id, { messageText, audioDurationSec } = {}) {
  return apiRequest(`/voice-support/${id}/messages`, {
    method: 'POST',
    body: {
      messageText,
      audioDurationSec: audioDurationSec ?? null,
    },
  });
}

export async function endVoiceSupportSession(id, { summaryNote, cancelled = false } = {}) {
  return apiRequest(`/voice-support/${id}/end`, {
    method: 'PATCH',
    body: {
      summaryNote: summaryNote || null,
      cancelled,
    },
  });
}

export async function escalateVoiceSupportSession(id, { summaryNote } = {}) {
  return apiRequest(`/voice-support/${id}/escalate`, {
    method: 'POST',
    body: {
      summaryNote: summaryNote || null,
    },
  });
}
