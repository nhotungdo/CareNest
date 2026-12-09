import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { getStoredSession, saveStoredSession } from './data/api.js';
import * as mock from './data/mock.js';
import { USE_MOCK, clearAuthSession, getAuthSession, getAuthToken } from './services/apiClient.js';
import * as staffService from './services/staffService.js';
import * as shiftService from './services/shiftService.js';
import * as alertService from './services/alertService.js';

const SEED_ELDERS = [
  { id: 'e0000000-0000-0000-0000-000000000001', fullName: 'Nguyễn Văn An', gender: 'MALE', profileStatus: 'ACTIVE' },
  { id: 'e0000000-0000-0000-0000-000000000002', fullName: 'Bác Nguyễn Thị Lan', gender: 'FEMALE', profileStatus: 'ACTIVE' },
];

const SEED_CAMERAS = [
  { id: 'f0000000-0000-0000-0000-000000000001', elderId: 'e0000000-0000-0000-0000-000000000001', serialNumber: 'CAM-AI-HN-001', roomName: 'Phòng khách', sendToMobileEnabled: true, sendToWebEnabled: true, status: 'ONLINE', installedAt: '2026-12-07T08:00:00' },
  { id: 'f0000000-0000-0000-0000-000000000002', elderId: 'e0000000-0000-0000-0000-000000000002', serialNumber: 'CAM-012', roomName: 'Phòng khách', sendToMobileEnabled: true, sendToWebEnabled: true, status: 'ONLINE', installedAt: '2026-12-07T08:30:00' },
];

const SEED_WATCHES = [
  { id: '10000000-0000-0000-0000-000000000001', elderId: 'e0000000-0000-0000-0000-000000000001', serialNumber: 'WATCH-AI-HN-001', batteryPercent: 100, isConnected: true, minHeartRateSetup: 55, maxHeartRateSetup: 110, minSpo2Setup: 94, lastSyncAt: '2026-12-07T19:40:00' },
  { id: '10000000-0000-0000-0000-000000000002', elderId: 'e0000000-0000-0000-0000-000000000002', serialNumber: 'WATCH-AI-HN-002', batteryPercent: 100, isConnected: true, minHeartRateSetup: 50, maxHeartRateSetup: 110, minSpo2Setup: 94, lastSyncAt: '2026-12-07T19:42:00' },
];

const SEED_VITALS = [
  { id: 'v1', elderId: 'e0000000-0000-0000-0000-000000000001', heartRate: 76, spo2: 97, isViolated: false, measuredAt: '2026-12-07T19:40:00' },
  { id: 'v2', elderId: 'e0000000-0000-0000-0000-000000000002', heartRate: 76, spo2: 98, isViolated: false, measuredAt: '2026-12-07T19:42:00' },
];

const Store = createContext(null);
// eslint-disable-next-line react-refresh/only-export-components
export const useStore = () => useContext(Store);

function loadMockState(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    if (raw) return JSON.parse(raw);
  } catch {
    // bỏ qua lỗi đọc storage
  }
  return fallback;
}

function saveMockState(key, value) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    // bỏ qua lỗi ghi storage
  }
}

export function StoreProvider({ children }) {
  const [families, setFamilies] = useState(() => (USE_MOCK ? mock.families : []));
  const [staffs, setStaffs] = useState(() =>
    USE_MOCK ? loadMockState('carenest_mock_staffs', mock.staffs) : []
  );
  const [shifts, setShifts] = useState(() =>
    USE_MOCK ? loadMockState('carenest_mock_shifts', mock.shifts) : []
  );
  const [alerts, setAlerts] = useState(() =>
    USE_MOCK
      ? alertService.sortAlertsByPriority(loadMockState('carenest_mock_alerts', mock.alerts))
      : []
  );
  const [currentStaffId, setCurrentStaffId] = useState(() =>
    USE_MOCK ? loadMockState('carenest_mock_staffs', mock.staffs)[0]?.id || '' : ''
  );
  const [liveConnected, setLiveConnected] = useState(USE_MOCK);
  const [loading, setLoading] = useState(!USE_MOCK);
  const [authSession, setAuthSessionState] = useState(() => getAuthSession());
  const [authError, setAuthError] = useState('');

  const [applications, setApplications] = useState(() =>
    loadMockState('carenest_mock_applications', mock.applications)
  );
  const [careFb, setCareFb] = useState(mock.caregiverFeedback);
  const [aiFb, setAiFb] = useState(mock.aiFeedback);
  const [accounts, setAccounts] = useState(() =>
    loadMockState('carenest_mock_accounts', mock.accounts)
  );
  const [elders, setElders] = useState(SEED_ELDERS);
  const [selectedElderId, setSelectedElderId] = useState(SEED_ELDERS[0].id);
  const [mockCameras, setMockCameras] = useState(SEED_CAMERAS);
  const [mockWatches, setMockWatches] = useState(SEED_WATCHES);
  const [mockVitals, setMockVitals] = useState(SEED_VITALS);
  const [mockVitalAlerts, setMockVitalAlerts] = useState([]);
  const [session, setSessionState] = useState(getStoredSession);
  const [search, setSearch] = useState('');
  const [toast, setToast] = useState('');
  const [modal, setModal] = useState(null);

  const setSession = (next) => {
    setSessionState(next);
    saveStoredSession(next);
  };

  const notify = (msg) => {
    setToast(msg);
    clearTimeout(window.__toast);
    window.__toast = setTimeout(() => setToast(''), 3200);
  };

  // Khi chạy chế độ Mock, tự động lưu vào localStorage để bấm F5 không bị mất dữ liệu vừa thêm
  useEffect(() => {
    if (USE_MOCK) saveMockState('carenest_mock_staffs', staffs);
  }, [staffs]);

  useEffect(() => {
    if (USE_MOCK) saveMockState('carenest_mock_shifts', shifts);
  }, [shifts]);

  useEffect(() => {
    if (USE_MOCK) saveMockState('carenest_mock_alerts', alerts);
  }, [alerts]);

  useEffect(() => {
    saveMockState('carenest_mock_applications', applications);
  }, [applications]);

  useEffect(() => {
    saveMockState('carenest_mock_accounts', accounts);
  }, [accounts]);

  // Đồng bộ toàn bộ dữ liệu thật từ Spring Boot + MySQL (chạy khi khởi động / reload trang và sau khi đăng nhập)
  const refreshFromApi = useCallback(async (roleOverride = null) => {
    if (USE_MOCK) return;
    const token = getAuthToken();
    const currentSession = getAuthSession();
    setAuthSessionState(currentSession);

    if (!token) {
      setLoading(false);
      setAuthError('Bạn chưa đăng nhập phiên làm việc. Vui lòng đăng nhập lại bằng SĐT.');
      return;
    }

    const activeRole = String(roleOverride || currentSession?.role || '').toLowerCase();
    setLoading(true);
    setAuthError('');

    try {
      const tasks = [];
      if (activeRole === 'manager' || activeRole === 'admin' || !activeRole) {
        tasks.push(
          staffService.listStaffs().then((data) => ({ key: 'staffs', data })),
          shiftService.listShifts().then((data) => ({ key: 'shifts', data }))
        );
      }
      if (activeRole === 'staff' && currentSession?.userId) {
        tasks.push(
          staffService.getStaffById(currentSession.userId).then((me) => ({ key: 'staffs', data: [me] })),
          shiftService.listMyAssignedShifts(currentSession.userId).then((data) => ({ key: 'shifts', data }))
        );
      }
      if (activeRole === 'manager' || activeRole === 'staff' || !activeRole) {
        tasks.push(
          shiftService.listElders().then((data) => ({ key: 'families', data })),
          alertService.listAlerts().then((data) => ({ key: 'alerts', data }))
        );
      }

      const settled = await Promise.allSettled(tasks);
      let unauthorized = false;

      for (const item of settled) {
        if (item.status === 'fulfilled') {
          const { key, data } = item.value;
          if (key === 'staffs') {
            setStaffs(data);
            setCurrentStaffId((prev) => (data.some((s) => s.id === prev) ? prev : data[0]?.id || ''));
          } else if (key === 'shifts') {
            setShifts(data);
          } else if (key === 'families') {
            setFamilies(Array.isArray(data) ? data : []);
          } else if (key === 'alerts') {
            setAlerts(data);
          }
        } else if (item.reason?.status === 401) {
          unauthorized = true;
        }
      }

      if (unauthorized) {
        clearAuthSession();
        setAuthSessionState(null);
        setAuthError('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.');
      }
    } finally {
      setLoading(false);
    }
  }, []);

  // Tự động tải lại dữ liệu thật từ MySQL mỗi khi mở trang hoặc nhấn F5
  useEffect(() => {
    if (USE_MOCK) return undefined;
    const timer = setTimeout(() => {
      refreshFromApi();
    }, 0);
    return () => clearTimeout(timer);
  }, [refreshFromApi]);

  const logout = () => {
    clearAuthSession();
    setAuthSessionState(null);
    if (!USE_MOCK) {
      setLiveConnected(false);
      setFamilies([]);
      setStaffs([]);
      setShifts([]);
      setAlerts([]);
      setCurrentStaffId('');
    }
  };

  const match = (...fields) =>
    fields
      .filter((v) => v !== null && v !== undefined)
      .join(' ')
      .toLowerCase()
      .includes(search.trim().toLowerCase());

  const currentStaff = useMemo(
    () => staffs.find((s) => s.id === currentStaffId) || staffs[0] || null,
    [staffs, currentStaffId]
  );

  // Đăng ký kênh sự kiện live (SSE có Bearer JWT khi nối Backend cho Staff/Manager, Event Bus khi chạy Mock)
  const streamRole = String(authSession?.role || '').toLowerCase();
  const canStreamAlerts = USE_MOCK || streamRole === 'staff' || streamRole === 'manager';

  useEffect(() => {
    if (!canStreamAlerts) return undefined;
    const unsub = alertService.subscribeLiveAlerts(
      (evt) => {
        if (!evt?.alert) return;
        setAlerts((prev) => {
          const exists = prev.some((a) => a.id === evt.alert.id);
          const next = exists
            ? prev.map((a) => (a.id === evt.alert.id ? { ...a, ...evt.alert } : a))
            : [evt.alert, ...prev];
          return alertService.sortAlertsByPriority(next);
        });
        if (evt.type === 'alert.created') {
          notify(`Cảnh báo khẩn cấp mới (${evt.alert.sourceType})${evt.alert.elderFullName ? ` — ${evt.alert.elderFullName}` : ''}!`);
        } else if (evt.type === 'alert.deduplicated') {
          notify(`Gộp cảnh báo lặp lại (×${evt.alert.occurrenceCount})${evt.alert.elderFullName ? ` — ${evt.alert.elderFullName}` : ''}.`);
        }
      },
      (connected) => setLiveConnected(connected)
    );
    return unsub;
  }, [canStreamAlerts, authSession?.userId]);

  // --- UC-37: Quản lý Staff ---
  const createStaff = async (payload) => {
    const created = await staffService.createStaff(payload, staffs);
    setStaffs((prev) => [created, ...prev]);
    notify(`Đã tạo hồ sơ nhân viên ${created.fullName} (${created.staffCode}).`);
    return created;
  };

  const updateStaff = async (id, payload) => {
    const updated = await staffService.updateStaff(id, payload, staffs);
    setStaffs((prev) => prev.map((s) => (s.id === id ? updated : s)));
    notify(`Đã cập nhật hồ sơ ${updated.fullName}.`);
    return updated;
  };

  const toggleStaffDuty = async (id) => {
    const updated = await staffService.toggleDutyStatus(id, staffs);
    setStaffs((prev) => prev.map((s) => (s.id === id ? updated : s)));
    notify(
      `${updated.fullName}: chuyển trạng thái sang ${updated.dutyStatus === 'ONLINE' ? 'Đang trực (Online)' : 'Nghỉ ca (Offline)'}.`
    );
    return updated;
  };

  const toggleStaffAccount = async (id) => {
    const updated = await staffService.toggleAccountStatus(id, staffs);
    setStaffs((prev) => prev.map((s) => (s.id === id ? updated : s)));
    notify(
      `${updated.fullName}: ${updated.accountStatus === 'ACTIVE' ? 'đã mở khóa tài khoản' : 'đã khóa tài khoản'}.`
    );
    return updated;
  };

  // --- UC-37: Quản lý Ca trực (Shift Planner) ---
  const createShift = async (payload) => {
    const created = await shiftService.createShift(payload, shifts, staffs, families);
    setShifts((prev) => [created, ...prev]);
    notify('Đã tạo ca trực mới thành công.');
    return created;
  };

  const updateShift = async (id, payload) => {
    const updated = await shiftService.updateShift(id, payload, shifts, staffs, families);
    setShifts((prev) => prev.map((s) => (s.id === id ? updated : s)));
    notify('Đã cập nhật ca trực thành công.');
    return updated;
  };

  const deleteShift = async (id) => {
    await shiftService.deleteShift(id, shifts);
    setShifts((prev) => prev.filter((s) => s.id !== id));
    notify('Đã xóa ca trực.');
  };

  // --- UC-16 & UC-15: Cảnh báo thời gian thực & Bộ giả lập ---
  const acknowledgeAlert = async (id) => {
    const updated = await alertService.acknowledgeAlert(id, currentStaff, alerts);
    setAlerts((prev) =>
      alertService.sortAlertsByPriority(prev.map((a) => (a.id === id ? updated : a)))
    );
    notify(`Đã tiếp nhận xử lý cảnh báo ${id}.`);
    return updated;
  };

  const resolveAlert = async (id, nextStatus, note = '') => {
    const updated = await alertService.resolveAlert(id, nextStatus, note, currentStaff, alerts);
    setAlerts((prev) =>
      alertService.sortAlertsByPriority(prev.map((a) => (a.id === id ? updated : a)))
    );
    notify(
      nextStatus === 'FALSE_ALARM'
        ? `Đã đánh dấu ${id} là Báo động giả.`
        : `Đã đóng sự cố ${id} (An toàn).`
    );
    return updated;
  };

  const appendAlertNote = async (id, actionText) => {
    const updated = await alertService.appendAlertNote(id, actionText, currentStaff, alerts);
    setAlerts((prev) => prev.map((a) => (a.id === id ? updated : a)));
    return updated;
  };

  const triggerEmergencyEvent = async (payload) => {
    const result = await alertService.triggerEmergencyEvent(payload, {
      alerts,
      shifts,
      staffs,
      families,
    });
    setAlerts((prev) => {
      const exists = prev.some((a) => a.id === result.alert.id);
      const next = exists
        ? prev.map((a) => (a.id === result.alert.id ? result.alert : a))
        : [result.alert, ...prev];
      return alertService.sortAlertsByPriority(next);
    });
    if (result.deduplicated) {
      notify(
        `Chống trùng lặp (120s): Đã gộp vào ${result.alert.id} (×${result.alert.occurrenceCount} lần).`
      );
    } else {
      const assigned = staffs.find((s) => s.id === result.alert.assignedStaffId);
      notify(
        `Cảnh báo mới ${result.alert.id} (${result.alert.sourceType})${assigned ? ` → giao cho ${assigned.fullName}` : ''}.`
      );
    }
    return result;
  };

  const value = {
    families,
    staffs,
    shifts,
    alerts,
    setAlerts,
    currentStaffId,
    setCurrentStaffId,
    currentStaff,
    liveConnected: canStreamAlerts && liveConnected,
    loading,
    authSession,
    authError,
    refreshFromApi,
    logout,
    createStaff,
    updateStaff,
    toggleStaffDuty,
    toggleStaffAccount,
    createShift,
    updateShift,
    deleteShift,
    acknowledgeAlert,
    resolveAlert,
    appendAlertNote,
    triggerEmergencyEvent,
    applications,
    setApplications,
    careFb,
    setCareFb,
    aiFb,
    setAiFb,
    accounts,
    setAccounts,
    elders,
    setElders,
    selectedElderId,
    setSelectedElderId,
    mockCameras,
    setMockCameras,
    mockWatches,
    setMockWatches,
    mockVitals,
    setMockVitals,
    mockVitalAlerts,
    setMockVitalAlerts,
    session,
    setSession,
    search,
    setSearch,
    match,
    toast,
    notify,
    modal,
    setModal,
  };

  return <Store.Provider value={value}>{children}</Store.Provider>;
}
