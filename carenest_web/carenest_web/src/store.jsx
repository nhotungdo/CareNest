import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { clearAuthSession, getAuthSession, getAuthToken } from './services/apiClient.js';
import * as staffService from './services/staffService.js';
import * as shiftService from './services/shiftService.js';
import * as alertService from './services/alertService.js';

const Store = createContext(null);
// eslint-disable-next-line react-refresh/only-export-components
export const useStore = () => useContext(Store);

export function StoreProvider({ children }) {
  const [families, setFamilies] = useState([]);
  const [staffs, setStaffs] = useState([]);
  const [shifts, setShifts] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [currentStaffId, setCurrentStaffId] = useState('');
  const [liveConnected, setLiveConnected] = useState(false);
  const [lastAlertEvent, setLastAlertEvent] = useState(null);
  const [loading, setLoading] = useState(true);
  const [authSession, setAuthSessionState] = useState(() => getAuthSession());
  const [authError, setAuthError] = useState('');

  // Các danh sách khác khởi tạo rỗng (không dùng mock data)
  const [applications, setApplications] = useState([]);
  const [careFb, setCareFb] = useState([]);
  const [aiFb, setAiFb] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [search, setSearch] = useState('');
  const [toast, setToast] = useState('');
  const [modal, setModal] = useState(null);

  const notify = useCallback((msg) => {
    setToast(msg);
    clearTimeout(window.__toast);
    window.__toast = setTimeout(() => setToast(''), 3200);
  }, []);

  // Đồng bộ toàn bộ dữ liệu thật từ Spring Boot + MySQL (khi khởi động, nhấn F5 và sau khi đăng nhập)
  const refreshFromApi = useCallback(async (roleOverride = null) => {
    const token = getAuthToken();
    const session = getAuthSession();
    setAuthSessionState(session);

    if (!token) {
      setLoading(false);
      setAuthError('Bạn chưa đăng nhập phiên làm việc. Vui lòng đăng nhập lại bằng SĐT.');
      return;
    }

    const activeRole = String(roleOverride || session?.role || '').toLowerCase();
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
      if (activeRole === 'staff' && session?.userId) {
        tasks.push(
          staffService.getStaffById(session.userId).then((me) => ({ key: 'staffs', data: [me] })),
          shiftService.listMyAssignedShifts(session.userId).then((data) => ({ key: 'shifts', data }))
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

  // Tự động tải dữ liệu thật từ MySQL mỗi khi mở trang hoặc nhấn F5
  useEffect(() => {
    const timer = setTimeout(() => {
      refreshFromApi();
    }, 0);
    return () => clearTimeout(timer);
  }, [refreshFromApi]);

  const logout = () => {
    clearAuthSession();
    setAuthSessionState(null);
    setLiveConnected(false);
    setFamilies([]);
    setStaffs([]);
    setShifts([]);
    setAlerts([]);
    setCurrentStaffId('');
  };

  const match = useCallback(
    (...fields) =>
      fields
        .filter((v) => v !== null && v !== undefined)
        .join(' ')
        .toLowerCase()
        .includes(search.trim().toLowerCase()),
    [search]
  );

  const currentStaff = useMemo(
    () => staffs.find((s) => s.id === currentStaffId) || staffs[0] || null,
    [staffs, currentStaffId]
  );

  // Đăng ký kênh sự kiện realtime SSE tới Spring Boot cho Staff/Manager
  const streamRole = String(authSession?.role || '').toLowerCase();
  const canStreamAlerts = streamRole === 'staff' || streamRole === 'manager';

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
        setLastAlertEvent({
          type: evt.type,
          alertId: evt.alert.id,
          detail: evt.detail || null,
          at: Date.now(),
        });
        if (evt.type === 'alert.created') {
          notify(`Cảnh báo khẩn cấp mới (${evt.alert.sourceType})${evt.alert.elderFullName ? ` — ${evt.alert.elderFullName}` : ''}!`);
        } else if (evt.type === 'alert.deduplicated') {
          notify(`Gộp cảnh báo lặp lại (×${evt.alert.occurrenceCount})${evt.alert.elderFullName ? ` — ${evt.alert.elderFullName}` : ''}.`);
        } else if (evt.type === 'alert.verified') {
          const st = evt.detail?.verificationStatus;
          const label =
            st === 'REPLIED_NEED_HELP'
              ? 'CẦN GIÚP KHẨN CẤP!'
              : st === 'REPLIED_SAFE'
                ? 'TÔI ỔN'
                : 'Không phản hồi';
          notify(`Đồng hồ phản hồi (${evt.alert.elderFullName || 'Người cao tuổi'}): ${label}`);
        } else if (evt.type === 'alert.dispatched') {
          notify(`Đã ghi nhận điều phối cấp cứu ${evt.detail?.dispatchHotline || '115'}.`);
        }
      },
      (connected) => setLiveConnected(connected)
    );
    return unsub;
  }, [canStreamAlerts, authSession?.userId, notify]);

  // --- Quản lý Staff (MySQL) ---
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

  // --- Quản lý Ca trực (MySQL) ---
  const loadShiftsForDate = useCallback(async (dateStr) => {
    if (!dateStr) return [];
    const dayRows = await shiftService.listShifts(dateStr);
    setShifts((prev) => {
      const others = prev.filter((s) => s.shiftDate !== dateStr);
      return [...dayRows, ...others];
    });
    return dayRows;
  }, []);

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

  // --- Cảnh báo khẩn cấp (MySQL + SSE) ---
  const acknowledgeAlert = async (id) => {
    const updated = await alertService.acknowledgeAlert(id);
    setAlerts((prev) =>
      alertService.sortAlertsByPriority(prev.map((a) => (a.id === id ? updated : a)))
    );
    notify(`Đã tiếp nhận xử lý cảnh báo ${id}.`);
    return updated;
  };

  const resolveAlert = async (id, nextStatus, note = '', options = {}) => {
    const updated = await alertService.resolveAlert(id, nextStatus, note, options);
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

  const triggerEmergencyEvent = async (payload) => {
    const result = await alertService.triggerEmergencyEvent(payload);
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
    lastAlertEvent,
    loading,
    authSession,
    authError,
    refreshFromApi,
    logout,
    createStaff,
    updateStaff,
    toggleStaffDuty,
    toggleStaffAccount,
    loadShiftsForDate,
    createShift,
    updateShift,
    deleteShift,
    acknowledgeAlert,
    resolveAlert,
    triggerEmergencyEvent,
    applications,
    setApplications,
    careFb,
    setCareFb,
    aiFb,
    setAiFb,
    accounts,
    setAccounts,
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
