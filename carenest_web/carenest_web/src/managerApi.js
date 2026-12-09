import { API_BASE_URL, getAuthToken } from './services/apiClient.js';

const sessionKey = 'carenest.manager.accessToken';

export async function managerRequest(path, { body, signal, download = false } = {}) {
  const token = getAuthToken() || sessionStorage.getItem(sessionKey);
  const response = await fetch(`${API_BASE_URL}${path}`, {
    method: body ? 'POST' : 'GET',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(body ? { 'Content-Type': 'application/json' } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
    signal,
  });
  if (download && response.ok) {
    return { blob: await response.blob(), disposition: response.headers.get('Content-Disposition') };
  }
  const result = await response.json().catch(() => null);
  if (!response.ok) {
    const message = response.status === 409
      ? 'Hồ sơ đã thay đổi. Hãy mở lại hồ sơ để kiểm tra.'
      : result?.message || 'Không thể kết nối máy chủ.';
    throw Object.assign(new Error(message), { status: response.status });
  }
  return result.data;
}

export async function loginManager(identifier, password) {
  clearManagerSession();
  const { accessToken } = await managerRequest('/auth/login', {
    body: { identifier, password, accountType: 'MANAGER' },
  });
  sessionStorage.setItem(sessionKey, accessToken);
}

export function clearManagerSession() {
  sessionStorage.removeItem(sessionKey);
}
