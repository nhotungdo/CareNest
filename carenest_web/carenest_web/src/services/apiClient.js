// Tầng kết nối REST API chung cho CareNest Web.
// Mặc định chạy chế độ Mock (VITE_USE_MOCK !== 'false') để chạy độc lập khi chưa bật Spring Boot.
// Khi nối Backend Spring Boot: đặt VITE_USE_MOCK=false trong file .env.

const env = import.meta.env || {};
export const API_BASE_URL = env.VITE_API_BASE_URL || '/api/v1';
export const USE_MOCK = env.VITE_USE_MOCK !== 'false';

export class ApiError extends Error {
  constructor(status, message, details = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.details = details;
  }
}

/** Lấy JWT Bearer token đã lưu trên localStorage (nếu có). */
export function getAuthToken() {
  try {
    return localStorage.getItem('carenest_token') || '';
  } catch {
    return '';
  }
}

/**
 * Gửi yêu cầu HTTP JSON tới REST API Spring Boot, tự động đính kèm JWT token và chuẩn hóa lỗi ApiError.
 */
export async function apiRequest(path, { method = 'GET', body, headers = {}, signal } = {}) {
  const token = getAuthToken();
  const res = await fetch(`${API_BASE_URL}${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
    signal,
  });

  const isJson = (res.headers.get('content-type') || '').includes('application/json');
  const payload = isJson ? await res.json().catch(() => null) : await res.text().catch(() => '');

  if (!res.ok) {
    const message = (payload && typeof payload === 'object' && (payload.message || payload.error))
      || (res.status === 401 ? 'Phiên đăng nhập đã hết hạn.'
        : res.status === 403 ? 'Bạn không có quyền thực hiện thao tác này.'
          : res.status === 409 ? 'Xung đột dữ liệu, vui lòng kiểm tra lại.'
            : `Lỗi máy chủ (${res.status}).`);
    throw new ApiError(res.status, message, payload);
  }

  return payload;
}
