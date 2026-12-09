// Tầng kết nối REST API trực tiếp tới Spring Boot + MySQL (/api/v1/...).

const env = import.meta.env || {};
export const API_BASE_URL = env.VITE_API_BASE_URL || '/api/v1';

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
      role: saved?.role || String(claims?.account_type || claims?.role || '').toLowerCase(),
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
 * Gửi yêu cầu HTTP JSON trực tiếp tới REST API Spring Boot, tự động đính kèm JWT token,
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
    if (path.includes('/acknowledge') || path.includes('/verify-voice') || path.includes('/dispatch') || path === '/shift-handovers') {
      forbiddenHint = `Thao tác trực ca này chỉ dành cho vai trò STAFF (403). Phiên hiện tại: ${currentRoleLabel} — vui lòng đăng nhập tài khoản Staff (0902000222 / 12345678).`;
    } else if (path.startsWith('/staffs') || path.startsWith('/shifts') || path.startsWith('/verification-templates')) {
      forbiddenHint = `Thao tác quản trị này chỉ dành cho vai trò MANAGER hoặc ADMIN (403). Phiên hiện tại: ${currentRoleLabel} — vui lòng đăng nhập tài khoản Manager (0903000333 / 12345678).`;
    }
    const isLoginPath = path.startsWith('/auth/login');
    const message =
      fieldMsg ||
      (res.status === 403
        ? forbiddenHint
        : res.status === 401
          ? isLoginPath
            ? 'Sai số điện thoại, mật khẩu hoặc chọn sai vai trò đăng nhập.'
            : 'Phiên đăng nhập chưa hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại.'
          : res.status === 429
            ? 'Bạn đã nhập sai quá 5 lần. Tài khoản tạm khóa đăng nhập trong 15 phút.'
            : isLoginPath && res.status === 400
              ? 'Số điện thoại phải gồm đúng 10 chữ số và bắt đầu bằng số 0 (VD: 0903000333).'
              : rawMsg ||
                (res.status === 409
                  ? 'Xung đột dữ liệu, vui lòng kiểm tra lại.'
                  : `Lỗi máy chủ (${res.status}).`));
    throw new ApiError(res.status, message, payload);
  }

  if (payload && typeof payload === 'object' && 'success' in payload && 'data' in payload) {
    return payload.data;
  }
  return payload;
}
