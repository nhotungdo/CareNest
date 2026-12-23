import { getAuthToken } from '../services/apiClient.js';

const TOKEN_KEY = 'carenest.jwt';
const SESSION_KEY = 'carenest.session';

export function getStoredSession() {
  try {
    const raw = localStorage.getItem(SESSION_KEY);
    return raw ? JSON.parse(raw) : { mode: 'mock', token: '' };
  } catch {
    return { mode: 'mock', token: '' };
  }
}

export function saveStoredSession(session) {
  try {
    localStorage.setItem(SESSION_KEY, JSON.stringify(session));
    if (session?.token) {
      localStorage.setItem(TOKEN_KEY, session.token);
    } else {
      localStorage.removeItem(TOKEN_KEY);
    }
  } catch {
    // Ignore storage quota errors in restricted browser environments.
  }
}

export class ApiError extends Error {
  constructor(message, status, fieldErrors = null) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

async function request(path, { method = 'GET', body, token } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  const authToken = token || getAuthToken() || getStoredSession()?.token;
  if (authToken) {
    headers.Authorization = `Bearer ${authToken}`;
  }

  const res = await fetch(`/api/v1${path}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  let payload;
  try {
    payload = await res.json();
  } catch {
    payload = null;
  }

  if (!res.ok || payload?.success === false) {
    const fieldErrors = payload?.data?.fieldErrors || null;
    const fieldDetail = fieldErrors
      ? Object.entries(fieldErrors).map(([k, v]) => `${k}: ${v}`).join('; ')
      : '';
    const msg = fieldDetail || payload?.message || `HTTP ${res.status}`;
    throw new ApiError(msg, res.status, fieldErrors);
  }
  return payload?.data;
}

export const carenestApi = {
  login: (identifier, password, accountType) =>
    request('/auth/login', {
      method: 'POST',
      body: { identifier, password, accountType },
    }),

  listElders: (page = 0, size = 50) =>
    request(`/elders?page=${page}&size=${size}`),

  listSmartwatches: (elderId, page = 0, size = 50) =>
    request(`/smartwatches?elderId=${encodeURIComponent(elderId)}&page=${page}&size=${size}`),

  linkSmartwatch: (payload) =>
    request('/smartwatches', { method: 'POST', body: payload }),

  updateSmartwatchStatus: (id, payload) =>
    request(`/smartwatches/${encodeURIComponent(id)}/status`, { method: 'PATCH', body: payload }),

  updateSmartwatchThresholds: (id, payload) =>
    request(`/smartwatches/${encodeURIComponent(id)}/thresholds`, { method: 'PATCH', body: payload }),

  unlinkSmartwatch: (id) =>
    request(`/smartwatches/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  listVitalRecords: (elderId, page = 0, size = 20, { from, to } = {}) => {
    const params = new URLSearchParams({
      elderId,
      page: String(page),
      size: String(size),
    });
    if (from) params.set('from', from);
    if (to) params.set('to', to);
    return request(`/vital-records?${params.toString()}`);
  },

  getOperationalReport: (days = 30) =>
    request(`/reports/operational?days=${encodeURIComponent(days)}`),

  syncVitalSigns: (payload) =>
    request('/vital-records/sync', { method: 'POST', body: payload }),

  listEmergencyAlerts: (elderId, page = 0, size = 20) =>
    request(`/emergency-alerts?elderId=${encodeURIComponent(elderId)}&page=${page}&size=${size}`),

  getDeviceInventory: () =>
    request('/device-inventory'),

  createDeviceInventoryItem: (payload) =>
    request('/device-inventory', { method: 'POST', body: payload }),

  updateDeviceInventoryItem: (id, payload) =>
    request(`/device-inventory/${encodeURIComponent(id)}`, { method: 'PUT', body: payload }),

  deleteDeviceInventoryItem: (id) =>
    request(`/device-inventory/${encodeURIComponent(id)}`, { method: 'DELETE' }),

  importDeviceInventory: (payload) =>
    request('/device-inventory/import', { method: 'POST', body: payload }),

  exportDeviceInventoryExcel: async ({ deviceType, status, serials } = {}) => {
    const authToken = getAuthToken() || getStoredSession()?.token;
    const headers = authToken ? { Authorization: `Bearer ${authToken}` } : {};
    const params = new URLSearchParams();
    if (deviceType && deviceType !== 'ALL') params.set('deviceType', deviceType);
    if (status && status !== 'ALL') params.set('status', status);
    if (Array.isArray(serials)) {
      serials.forEach((s) => {
        if (s) params.append('serials', s);
      });
    }
    const qs = params.toString();
    const res = await fetch(`/api/v1/device-inventory/export${qs ? `?${qs}` : ''}`, {
      method: 'GET',
      headers,
    });
    if (!res.ok) {
      let msg = `Không thể xuất Excel (HTTP ${res.status})`;
      try {
        const json = await res.json();
        if (json?.message) msg = json.message;
      } catch {
        // ignore non-json error body
      }
      throw new ApiError(msg, res.status);
    }
    return res.blob();
  },

  getPackagePolicy: () =>
    request('/device-packages/policy'),

  updatePackagePolicy: (payload) =>
    request('/device-packages/policy', { method: 'PUT', body: payload }),

  previewPackageDepreciation: (payload) =>
    request('/device-packages/depreciation-preview', { method: 'POST', body: payload }),

  getManagerRevenue: () =>
    request('/manager/revenue'),

  getCaregiverWalletPolicy: () =>
    request('/manager/revenue/caregiver-policy'),

  updateCaregiverWalletPolicy: (payload) =>
    request('/manager/revenue/caregiver-policy', { method: 'PUT', body: payload }),

  getManagerCaregiverRevenue: () =>
    request('/manager/revenue/caregivers'),

  createManagerTransaction: (payload) =>
    request('/manager/revenue/transactions', { method: 'POST', body: payload }),

  updateTransactionStatus: (id, payload) =>
    request(`/manager/revenue/transactions/${encodeURIComponent(id)}/status`, { method: 'PATCH', body: payload }),

  purchaseDevicePackage: (payload) =>
    request('/device-packages/purchase', { method: 'POST', body: payload }),

  cancelDevicePackage: (elderId) =>
    request(`/device-packages/${encodeURIComponent(elderId)}`, { method: 'DELETE' }),

  listDeviceReturns: () =>
    request('/device-returns'),

  createDeviceReturn: (payload) =>
    request('/device-returns', { method: 'POST', body: payload }),

  inspectDeviceReturn: (id, payload) =>
    request(`/device-returns/${encodeURIComponent(id)}/inspect`, { method: 'PUT', body: payload }),

  refundDeviceReturn: (id) =>
    request(`/device-returns/${encodeURIComponent(id)}/refund`, { method: 'POST' }),

  listPackageCancelRequests: () =>
    request('/package-cancel-requests'),

  resolvePackageCancelRequest: (id, payload) =>
    request(`/package-cancel-requests/${encodeURIComponent(id)}/resolve`, { method: 'POST', body: payload }),

  triggerSosAlert: (payload) =>
    request('/emergency-alerts/sos', { method: 'POST', body: payload }),

  getLatestMedicalSheetMetrics: (elderId) =>
    request(`/elders/${encodeURIComponent(elderId)}/medical-records/latest-sheet-metrics`),

  listHospitalConfigs: () =>
    request('/monitoring-config/hospitals'),

  getHospitalConfig: (hospitalCode) =>
    request(`/monitoring-config/hospitals/${encodeURIComponent(hospitalCode)}`),

  upsertHospitalConfig: (hospitalCode, payload) =>
    request(`/monitoring-config/hospitals/${encodeURIComponent(hospitalCode)}`, { method: 'PUT', body: payload }),

  getElderMonitoringConfig: (elderId) =>
    request(`/monitoring-config/elders/${encodeURIComponent(elderId)}`),

  updateElderMonitoringConfig: (elderId, payload) =>
    request(`/monitoring-config/elders/${encodeURIComponent(elderId)}`, { method: 'PUT', body: payload }),

  getVitalDigest: (elderId) =>
    request(`/vital-records/digest?elderId=${encodeURIComponent(elderId)}`),
};
