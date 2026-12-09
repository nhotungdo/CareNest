const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1').replace(/\/$/, '');
const SESSION_KEY = 'carenest.session';

// Cấu hình thời hạn phiên đăng nhập Web (áp dụng khi KHÔNG chọn "Ghi nhớ đăng nhập"):
// - Idle Timeout: 10 phút không thao tác sẽ tự động đăng xuất
// - Absolute Timeout: tối đa 30 phút kể từ thời điểm đăng nhập sẽ tự động đăng xuất
export const WEB_IDLE_TIMEOUT_MS = 10 * 60 * 1000;
export const WEB_ABSOLUTE_TIMEOUT_MS = 30 * 60 * 1000;

function readRawSession() {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY) || localStorage.getItem(SESSION_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function checkWebSessionTimeout(candidate) {
  const session = candidate === undefined ? readRawSession() : candidate;
  if (!session) {
    return { expired: false, reason: null };
  }
  // Nếu người dùng chọn "Ghi nhớ đăng nhập" (rememberMe === true) -> không bị đăng xuất theo mỗi session
  if (session.rememberMe === true) {
    return { expired: false, reason: null };
  }
  const now = Date.now();
  const loginAt = Number(session.loginAt || now);
  const lastActivityAt = Number(session.lastActivityAt || loginAt);

  if (now - loginAt >= WEB_ABSOLUTE_TIMEOUT_MS) {
    return { expired: true, reason: 'ABSOLUTE' };
  }
  if (now - lastActivityAt >= WEB_IDLE_TIMEOUT_MS) {
    return { expired: true, reason: 'IDLE' };
  }
  return { expired: false, reason: null };
}

export function getSession() {
  const parsed = readRawSession();
  if (!parsed) return null;
  const check = checkWebSessionTimeout(parsed);
  if (check.expired) {
    clearSession();
    return null;
  }
  return parsed;
}

export function saveSession(session, rememberMe = false) {
  try {
    if (!session) {
      sessionStorage.removeItem(SESSION_KEY);
      localStorage.removeItem(SESSION_KEY);
      return;
    }
    const isRemembered = Boolean(session.rememberMe ?? rememberMe);
    const now = Date.now();
    const normalized = {
      ...session,
      rememberMe: isRemembered,
      loginAt: session.loginAt || now,
      lastActivityAt: session.lastActivityAt || now,
    };
    const serialized = JSON.stringify(normalized);
    if (isRemembered) {
      localStorage.setItem(SESSION_KEY, serialized);
      sessionStorage.removeItem(SESSION_KEY);
    } else {
      sessionStorage.setItem(SESSION_KEY, serialized);
      localStorage.removeItem(SESSION_KEY);
    }
  } catch {
    // Ignore storage quota errors
  }
}

export function touchSessionActivity() {
  try {
    const current = readRawSession();
    if (!current || current.rememberMe === true) return;
    const check = checkWebSessionTimeout(current);
    if (check.expired) {
      clearSession();
      return;
    }
    const updated = { ...current, lastActivityAt: Date.now() };
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(updated));
  } catch {
    // Ignore storage errors
  }
}

export function clearSession() {
  saveSession(null);
}

export async function apiFetch(path, { method = 'GET', body, token } = {}) {
  const activeSession = getSession();
  if (token === undefined && activeSession && !activeSession.rememberMe) {
    touchSessionActivity();
  }
  const bearer = token ?? activeSession?.accessToken;
  const headers = { Accept: 'application/json' };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (bearer) {
    headers.Authorization = `Bearer ${bearer}`;
  }

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    const err = new Error('Không thể kết nối tới máy chủ Backend (http://localhost:8080). Vui lòng kiểm tra Spring Boot đã chạy.');
    err.network = true;
    throw err;
  }

  let payload = null;
  try {
    const text = await response.text();
    payload = text ? JSON.parse(text) : null;
  } catch {
    payload = null;
  }

  if (!response.ok || (payload && payload.success === false)) {
    let msg = payload?.message || 'Yêu cầu không thành công.';
    if (response.status === 401) {
      msg = 'Thông tin đăng nhập không chính xác hoặc phiên làm việc đã hết hạn.';
    } else if (response.status === 429) {
      msg = 'Tài khoản tạm khóa đăng nhập 15 phút do nhập sai quá 5 lần liên tiếp.';
    } else if (response.status === 403) {
      msg = 'Tài khoản của bạn không có quyền thực hiện thao tác này.';
    } else if (response.status === 404) {
      msg = 'Không tìm thấy dữ liệu yêu cầu.';
    } else if (response.status === 409) {
      msg = 'Địa chỉ Gmail / Email hoặc số điện thoại đã tồn tại.';
    } else if (response.status === 400) {
      const fields = payload?.data?.fieldErrors;
      if (fields && Object.keys(fields).length) {
        msg = `Dữ liệu chưa hợp lệ (${Object.keys(fields).join(', ')}).`;
      } else {
        msg = 'Dữ liệu hoặc mã OTP không hợp lệ, vui lòng kiểm tra lại.';
      }
    }
    const err = new Error(msg);
    err.status = response.status;
    throw err;
  }

  return payload?.data;
}

export async function requestWebLoginOtp({ identifier, password, accountType = 'STAFF', loginMethod = 'PHONE' }) {
  const trimmedIdentifier = identifier.trim();
  return apiFetch('/auth/login/send-otp', {
    method: 'POST',
    token: '',
    body: {
      identifier: trimmedIdentifier,
      password,
      accountType: accountType === 'AUTO' ? null : accountType,
      loginMethod,
      channel: 'WEB',
    },
  });
}

export async function verifyWebLoginOtp({
  identifier,
  otpCode,
  accountType = 'STAFF',
  loginMethod = 'PHONE',
  rememberMe = false,
}) {
  const trimmedIdentifier = identifier.trim();
  const auth = await apiFetch('/auth/login/verify-otp', {
    method: 'POST',
    token: '',
    body: {
      identifier: trimmedIdentifier,
      otpCode: otpCode.trim(),
      accountType: accountType === 'AUTO' ? null : accountType,
      loginMethod,
      channel: 'WEB',
      rememberMe: Boolean(rememberMe),
    },
  });

  if (!['ADMIN', 'MANAGER', 'STAFF'].includes(auth.role)) {
    throw new Error('Tài khoản này thuộc ứng dụng Mobile, không truy cập cổng Web.');
  }

  let profile = null;
  try {
    profile = await apiFetch('/auth/me', { token: auth.accessToken });
  } catch {
    profile = null;
  }

  const now = Date.now();
  const session = {
    accessToken: auth.accessToken,
    accountId: profile?.id || auth.accountId,
    role: profile?.role || auth.role,
    fullName: profile?.fullName || auth.fullName || auth.identifier,
    email: profile?.email || (loginMethod === 'EMAIL' ? auth.identifier : ''),
    phone: profile?.phone || (loginMethod === 'PHONE' ? auth.identifier : ''),
    workShift: profile?.workShift || null,
    status: profile?.status || 'ACTIVE',
    rememberMe: Boolean(rememberMe),
    loginAt: now,
    lastActivityAt: now,
  };
  saveSession(session, rememberMe);
  return session;
}

export async function fetchCurrentAccount() {
  return apiFetch('/auth/me');
}

export async function logoutWeb() {
  try {
    await apiFetch('/auth/logout', { method: 'POST' });
  } catch {
    // Ignore logout transport errors on stateless JWT
  } finally {
    clearSession();
  }
}

// UC-43: Admin User & Role Management
export async function listAdminAccounts({ role = '', search = '', page = 0, size = 50 } = {}) {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (role && role !== 'all') params.set('role', role);
  if (search && search.trim()) params.set('search', search.trim());
  return apiFetch(`/admins/accounts?${params.toString()}`);
}

export async function createAdminAccount(payload) {
  return apiFetch('/admins/accounts', { method: 'POST', body: payload });
}

export async function updateAdminAccount(role, id, payload) {
  return apiFetch(`/admins/accounts/${role}/${id}`, { method: 'PUT', body: payload });
}

export async function updateAdminAccountStatus(role, id, locked) {
  return apiFetch(`/admins/accounts/${role}/${id}/status`, {
    method: 'PATCH',
    body: { locked },
  });
}

export async function fetchRolesPermissions() {
  return apiFetch('/admins/roles-permissions');
}

// UC-05: Elderly & Caregiver Profiles
export async function listElders({ page = 0, size = 50 } = {}) {
  return apiFetch(`/elders?page=${page}&size=${size}`);
}

export async function getElderById(id) {
  return apiFetch(`/elders/${id}`);
}

export async function updateElderManagement(id, payload) {
  return apiFetch(`/elders/${id}/management`, {
    method: 'PATCH',
    body: payload,
  });
}

export async function listCaregivers({ recruitmentStatus = '', page = 0, size = 50 } = {}) {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (recruitmentStatus) params.set('recruitmentStatus', recruitmentStatus);
  return apiFetch(`/caregivers?${params.toString()}`);
}

export async function updateCaregiverRecruitment(id, recruitmentStatus) {
  return apiFetch(`/caregivers/${id}/recruitment`, {
    method: 'PATCH',
    body: { recruitmentStatus },
  });
}

export async function listMonitoringStaff({ page = 0, size = 50 } = {}) {
  return apiFetch(`/staffs?page=${page}&size=${size}`);
}
