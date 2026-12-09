// Tầng kết nối REST API chung cho CareNest Web.
// Mặc định kết nối trực tiếp Spring Boot + MySQL (/api/v1/...). Chỉ bật Mock khi đặt VITE_USE_MOCK=true.

const env = import.meta.env || {};
export const API_BASE_URL = env.VITE_API_BASE_URL || '/api/v1';
export const USE_MOCK = env.VITE_USE_MOCK === 'true';

const TOKEN_KEY = 'carenest_token';
const SESSION_KEY = 'carenest_session';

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
    return localStorage.getItem(TOKEN_KEY) || '';
  } catch {
    return '';
  }
}

/** Giải mã payload JWT (sub = userId, role) không cần thư viện ngoài. */
export function decodeJwtPayload(token = getAuthToken()) {
  try {
    const part = String(token || '').split('.')[1];
    if (!part) return null;
    const base64 = part.replace(/-/g, '+').replace(/_/g, '/');
    return JSON.parse(atob(base64));
  } catch {
    return null;
  }
}

/** Lấy thông tin phiên đăng nhập hiện tại (role, phone, userId). */
export function getAuthSession() {
  try {
    const saved = JSON.parse(localStorage.getItem(SESSION_KEY) || 'null');
    const claims = decodeJwtPayload();
    if (!saved && !claims) return null;
    return {
      role: saved?.role || String(claims?.role || '').toLowerCase(),
      phone: saved?.phone || '',
      userId: claims?.sub || saved?.userId || '',
    };
  } catch {
    return null;
  }
}

/** Lưu JWT token và thông tin vai trò sau khi đăng nhập thành công. */
export function setAuthSession(token, role, phone) {
  try {
    if (token) localStorage.setItem(TOKEN_KEY, token);
    localStorage.setItem(SESSION_KEY, JSON.stringify({ role, phone }));
  } catch {
    // bỏ qua nếu trình duyệt chặn storage
  }
}

/** Xóa JWT token và phiên đăng nhập khi đăng xuất. */
export function clearAuthSession() {
  try {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(SESSION_KEY);
  } catch {
    // bỏ qua
  }
}

/**
 * Gửi yêu cầu HTTP JSON tới REST API Spring Boot, tự động đính kèm JWT token,
 * mở gói ApiResponse { success, data } và chuẩn hóa lỗi ApiError.
 */
export async function apiRequest(path, { method = 'GET', body, headers = {}, signal, auth = true } = {}) {
  const token = auth ? getAuthToken() : '';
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

  if (res.status === 204) return null;

  const isJson = (res.headers.get('content-type') || '').includes('application/json');
  const payload = isJson ? await res.json().catch(() => null) : await res.text().catch(() => '');

  if (!res.ok) {
    const fieldMsg =
      payload?.data?.fieldErrors && typeof payload.data.fieldErrors === 'object'
        ? Object.entries(payload.data.fieldErrors)
            .map(([k, v]) => `${k}: ${v}`)
            .join(', ')
        : '';
    const session = getAuthSession();
    const rawMsg = payload && typeof payload === 'object' ? (payload.message || payload.error) : '';
    const currentRoleLabel = String(session?.role || 'chưa đăng nhập').toUpperCase();
    let forbiddenHint = `Không có quyền thực hiện thao tác này (403). Phiên hiện tại: ${currentRoleLabel}.`;
    if (path.includes('/acknowledge')) {
      forbiddenHint = `Thao tác Tiếp nhận (Acknowledge) chỉ dành cho vai trò STAFF (403). Phiên hiện tại: ${currentRoleLabel} — vui lòng đăng nhập tài khoản Staff (0902000222 / 12345678).`;
    } else if (path.startsWith('/staffs') || path.startsWith('/shifts')) {
      forbiddenHint = `Thao tác quản lý Staff/Ca trực chỉ dành cho vai trò MANAGER hoặc ADMIN (403). Phiên hiện tại: ${currentRoleLabel} — vui lòng đăng nhập tài khoản Manager (0903000333 / 12345678).`;
    }
    const message =
      fieldMsg ||
      (res.status === 403
        ? forbiddenHint
        : res.status === 401
          ? 'Phiên đăng nhập chưa hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại.'
          : rawMsg ||
            (res.status === 409
              ? 'Xung đột dữ liệu, vui lòng kiểm tra lại.'
              : `Lỗi máy chủ (${res.status}).`));
    throw new ApiError(res.status, message, payload);
  }

  // Spring Boot trả về ApiResponse { success, message, data, timestamp } -> trả thẳng data
  if (payload && typeof payload === 'object' && 'success' in payload && 'data' in payload) {
    return payload.data;
  }
  return payload;
}
