import { API_BASE_URL, apiRequest, getAuthToken } from './apiClient.js';

export const VOICE_STATUS_META = {
  REQUESTED: { label: 'Chờ kết nối', tone: 'orange', icon: 'ring_volume' },
  CONNECTED: { label: 'Đang trò chuyện', tone: 'green', icon: 'record_voice_over' },
  COMPLETED: { label: 'Đã hoàn tất', tone: 'teal', icon: 'check_circle' },
  CANCELLED: { label: 'Đã hủy', tone: 'purple', icon: 'cancel' },
  ESCALATED: { label: 'Đã chuyển SOS', tone: 'red', icon: 'emergency' },
};

export const QUICK_STAFF_REPLIES = [
  'Cháu nghe rõ rồi ạ, bác đang thấy trong người thế nào?',
  'Bác cứ ngồi yên hít thở đều nhé, cháu đang theo dõi chỉ số sức khỏe của bác.',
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

export async function requestVoiceSupportSession({ elderId, requestReason } = {}) {
  return apiRequest('/voice-support/request', {
    method: 'POST',
    body: {
      elderId,
      requestReason: requestReason || null,
    },
  });
}

export async function getActiveVoiceSupportForElder(elderId) {
  return apiRequest(`/voice-support/watch/active?elderId=${elderId}`);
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

/** Gửi bản ghi âm giọng nói thật (WAV) từ Website Staff truyền xuống Smartwatch. */
export async function sendVoiceSupportAudio(id, { audioBlob, messageText, audioDurationSec } = {}) {
  const token = getAuthToken();
  const form = new FormData();
  form.append('audio', audioBlob, `staff-voice-${Date.now()}.wav`);
  if (messageText && messageText.trim()) {
    form.append('messageText', messageText.trim());
  }
  if (audioDurationSec != null) {
    form.append('audioDurationSec', String(audioDurationSec));
  }

  const res = await fetch(`${API_BASE_URL}/voice-support/${id}/voice`, {
    method: 'POST',
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    body: form,
  });

  const json = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(json?.message || 'Không gửi được bản ghi âm giọng nói.');
  }
  return json?.data ?? json;
}

/** Tải tệp âm thanh có xác thực JWT để phát trên thẻ <audio> của Website. */
export async function fetchVoiceAudioBlobUrl(messageId) {
  const token = getAuthToken();
  const res = await fetch(`${API_BASE_URL}/voice-support/messages/${messageId}/audio`, {
    method: 'GET',
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!res.ok) {
    throw new Error('Không tải được âm thanh tin nhắn thoại.');
  }
  const blob = await res.blob();
  return URL.createObjectURL(blob);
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
