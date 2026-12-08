const SESSION_KEY = 'carenest.web.session.v1';

export const ROLE_TO_ACCOUNT_TYPE = {
  staff: 'STAFF',
  manager: 'MANAGER',
  admin: 'ADMIN',
};

export const ACCOUNT_TYPE_TO_ROLE = {
  STAFF: 'staff',
  MANAGER: 'manager',
  ADMIN: 'admin',
};

export function loadSession() {
  try {
    const raw = window.sessionStorage.getItem(SESSION_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!parsed?.token || !parsed?.role || !parsed?.user?.id) return null;
    const payload = decodeJwtPayload(parsed.token);
    if (payload?.exp && payload.exp * 1000 <= Date.now()) {
      window.sessionStorage.removeItem(SESSION_KEY);
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

export function saveSession(session) {
  try {
    if (!session) {
      window.sessionStorage.removeItem(SESSION_KEY);
    } else {
      window.sessionStorage.setItem(SESSION_KEY, JSON.stringify(session));
    }
  } catch {
    // Ignore storage quota / privacy mode failures
  }
}

export function decodeJwtPayload(token) {
  try {
    const part = token.split('.')[1];
    if (!part) return null;
    const normalized = part.replace(/-/g, '+').replace(/_/g, '/');
    const pad = normalized.length % 4 === 0 ? '' : '='.repeat(4 - (normalized.length % 4));
    return JSON.parse(atob(normalized + pad));
  } catch {
    return null;
  }
}

export async function apiRequest(path, { method = 'GET', body, token } = {}) {
  const headers = {};
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  const response = await fetch(`/api/v1${path}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  let payload = null;
  try {
    payload = await response.json();
  } catch {
    payload = null;
  }

  if (!response.ok || payload?.success === false) {
    const err = new Error(payload?.message || `Yêu cầu thất bại (HTTP ${response.status})`);
    err.status = response.status;
    err.code = payload?.code;
    throw err;
  }
  return payload && Object.prototype.hasOwnProperty.call(payload, 'data') ? payload.data : payload;
}

function profileEndpoint(accountType, id) {
  switch (accountType) {
    case 'STAFF':
      return `/staffs/${id}`;
    case 'MANAGER':
      return `/managers/${id}`;
    case 'ADMIN':
      return `/admins/${id}`;
    default:
      throw new Error('Vai trò này chỉ hỗ trợ trên ứng dụng di động.');
  }
}

export async function loginAccount({ identifier, password, role }) {
  const accountType = ROLE_TO_ACCOUNT_TYPE[role];
  if (!accountType) {
    throw new Error('Vai trò không hợp lệ.');
  }
  const auth = await apiRequest('/auth/login', {
    method: 'POST',
    body: {
      identifier: identifier.trim(),
      password,
      accountType,
    },
  });
  const claims = decodeJwtPayload(auth.accessToken);
  if (!claims?.sub) {
    throw new Error('Token đăng nhập không hợp lệ.');
  }
  const user = await apiRequest(profileEndpoint(accountType, claims.sub), {
    token: auth.accessToken,
  });
  return {
    token: auth.accessToken,
    expiresInMs: auth.expiresInMs,
    role,
    accountType,
    user,
  };
}

export async function refreshProfile(session) {
  return apiRequest(profileEndpoint(session.accountType, session.user.id), {
    token: session.token,
  });
}

export async function fetchStaffDashboard(token) {
  const elderPage = await apiRequest('/elders?page=0&size=50', { token });
  const elders = elderPage?.items || [];
  const perElder = await Promise.all(
    elders.map(async (elder) => {
      const [alertPage, vitalPage] = await Promise.all([
        apiRequest(`/emergency-alerts?elderId=${elder.id}&page=0&size=20`, { token }),
        apiRequest(`/vital-records?elderId=${elder.id}&page=0&size=5`, { token }),
      ]);
      const elderAlerts = (alertPage?.items || []).map((a) => ({
        ...a,
        elderName: elder.fullName,
        elderAddress: elder.homeAddress,
        familyMemberName: elder.familyMemberName,
        familyMemberPhone: elder.familyMemberPhone || elder.localEmergencyPhone,
        cameraSerial: elder.cameraSerial,
        cameraRoom: elder.cameraRoom,
        smartwatchSerial: elder.smartwatchSerial,
      }));
      const vitals = vitalPage?.items || [];
      return {
        elder: {
          ...elder,
          latestVital: vitals[0] || null,
          activeAlerts: elderAlerts.filter((a) => a.alertStatus !== 'RESOLVED'),
        },
        alerts: elderAlerts,
      };
    }),
  );

  const enrichedElders = perElder.map((entry) => entry.elder);
  const alerts = perElder
    .flatMap((entry) => entry.alerts)
    .sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0));

  return { elders: enrichedElders, alerts };
}

export async function resolveEmergencyAlert(token, alertId) {
  return apiRequest(`/emergency-alerts/${alertId}/resolve`, {
    method: 'PATCH',
    token,
  });
}

export async function fetchManagerDashboard(token) {
  const [eldersPage, staffsPage, caregiversPage, requestsPage, feedbacksPage] = await Promise.all([
    apiRequest('/elders?page=0&size=50', { token }),
    apiRequest('/staffs?page=0&size=50', { token }),
    apiRequest('/caregivers?page=0&size=50', { token }),
    apiRequest('/service-requests?page=0&size=50', { token }),
    apiRequest('/feedbacks?page=0&size=50', { token }),
  ]);
  return {
    elders: eldersPage?.items || [],
    staffs: staffsPage?.items || [],
    caregivers: caregiversPage?.items || [],
    serviceRequests: requestsPage?.items || [],
    feedbacks: feedbacksPage?.items || [],
  };
}

export async function updateCaregiverRecruitment(token, caregiverId, status) {
  return apiRequest(`/caregivers/${caregiverId}/recruitment`, {
    method: 'PATCH',
    body: { status },
    token,
  });
}

export async function fetchAdminDashboard(token) {
  const [accountsPage, feedbacksPage, maintenancesPage] = await Promise.all([
    apiRequest('/admins/accounts?page=0&size=100', { token }),
    apiRequest('/feedbacks?page=0&size=50', { token }),
    apiRequest('/server-maintenances?page=0&size=50', { token }),
  ]);
  return {
    accounts: accountsPage?.items || [],
    feedbacks: feedbacksPage?.items || [],
    maintenances: maintenancesPage?.items || [],
  };
}

export async function updateAccountStatus(token, accountType, id, status) {
  return apiRequest(`/admins/accounts/${accountType}/${id}/status`, {
    method: 'PATCH',
    body: { status },
    token,
  });
}

export async function acknowledgeFeedback(token, feedbackId) {
  return apiRequest(`/feedbacks/${feedbackId}/acknowledge`, {
    method: 'PATCH',
    token,
  });
}

export async function createServerMaintenance(token, payload) {
  return apiRequest('/server-maintenances', {
    method: 'POST',
    body: payload,
    token,
  });
}
