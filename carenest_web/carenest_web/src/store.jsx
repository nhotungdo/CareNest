import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { getStoredSession, saveStoredSession } from './data/api.js';
import { apiRequest, clearAuthSession, getAuthSession, getAuthToken } from './services/apiClient.js';
import * as staffService from './services/staffService.js';
import * as shiftService from './services/shiftService.js';
import * as alertService from './services/alertService.js';
import * as attendanceService from './services/attendanceService.js';
import * as voiceSupportService from './services/voiceSupportService.js';

const Store = createContext(null);
// eslint-disable-next-line react-refresh/only-export-components
export const useStore = () => useContext(Store);

export function StoreProvider({ children }) {
  // Core domain state (100% live from MySQL via Spring Boot REST API)
  const [families, setFamilies] = useState([]);
  const [elders, setElders] = useState([]);
  const [staffs, setStaffs] = useState([]);
  const [shifts, setShifts] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [caregivers, setCaregivers] = useState([]);
  const [serviceRequests, setServiceRequests] = useState([]);
  const [feedbacks, setFeedbacks] = useState([]);
  const [deviceRequests, setDeviceRequests] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [rolePermissions, setRolePermissions] = useState([]);
  const [myPermissions, setMyPermissions] = useState(null);
  const [maintenances, setMaintenances] = useState([]);

  const [currentStaffId, setCurrentStaffId] = useState('');
  const [myAttendance, setMyAttendance] = useState(null);
  const activeShiftElderIdsRef = useRef(new Set());
  useEffect(() => {
    activeShiftElderIdsRef.current = new Set(myAttendance?.activeShiftElderIds || []);
  }, [myAttendance]);
  const [attendanceBusy, setAttendanceBusy] = useState(false);
  const [liveConnected, setLiveConnected] = useState(false);
  const [lastAlertEvent, setLastAlertEvent] = useState(null);
  const [voiceSessions, setVoiceSessions] = useState([]);
  const [lastVoiceEvent, setLastVoiceEvent] = useState(null);
  const [lastVitalEvent, setLastVitalEvent] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [authSession, setAuthSessionState] = useState(() => getAuthSession());
  const [lastSyncedAt, setLastSyncedAt] = useState(null);

  // Device/Thresholds state (Hiep UC-08/UC-13)
  const [selectedElderId, setSelectedElderId] = useState('');
  const [mockWatches, setMockWatches] = useState([]);
  const [mockVitals, setMockVitals] = useState([]);
  const [mockVitalAlerts, setMockVitalAlerts] = useState([]);
  const [session, setSessionState] = useState(getStoredSession);

  const [search, setSearch] = useState('');
  const [toast, setToast] = useState('');
  const [modal, setModal] = useState(null);

  const setSession = useCallback((next) => {
    setSessionState(next);
    saveStoredSession(next);
  }, []);

  const notify = useCallback((msg) => {
    setToast(msg);
    clearTimeout(window.__toast);
    window.__toast = setTimeout(() => setToast(''), 3200);
  }, []);

  // Đồng bộ toàn bộ dữ liệu thật từ Spring Boot + MySQL (khi khởi động, nhấn F5 và sau khi đăng nhập)
  const refreshFromApi = useCallback(async (roleOverride = null) => {
    const token = getAuthToken();
    const currentSession = getAuthSession();
    setAuthSessionState(currentSession);

    if (!token) {
      setLoading(false);
      return;
    }

    const activeRole = String(roleOverride || currentSession?.role || '').toLowerCase();
    setLoading(true);
    setError('');

    try {
      const tasks = [];
      if (activeRole === 'manager' || activeRole === 'admin' || !activeRole) {
        tasks.push(
          staffService.listStaffs().then((data) => ({ key: 'staffs', data })),
          shiftService.listShifts().then((data) => ({ key: 'shifts', data })),
          apiRequest('/feedbacks?page=0&size=50').then((page) => ({ key: 'feedbacks', data: page?.items || [] }))
        );
      }
      if (activeRole === 'manager' || !activeRole) {
        tasks.push(
          apiRequest('/caregivers?page=0&size=50').then((page) => ({ key: 'caregivers', data: page?.items || [] })),
          apiRequest('/service-requests?page=0&size=50').then((page) => ({ key: 'serviceRequests', data: page?.items || [] }))
        );
      }
      if (activeRole === 'admin') {
        tasks.push(
          apiRequest('/admins/accounts?page=0&size=100').then((page) => ({ key: 'accounts', data: page?.items || [] })),
          apiRequest('/admins/roles-permissions').then((data) => ({ key: 'rolePermissions', data: Array.isArray(data) ? data : [] })),
          apiRequest('/server-maintenances?page=0&size=50').then((page) => ({ key: 'maintenances', data: page?.items || [] })),
          apiRequest('/device-requests?page=0&size=50').then((page) => ({ key: 'deviceRequests', data: page?.items || [] }))
        );
      }
      if (activeRole === 'staff' || activeRole === 'manager') {
        tasks.push(
          apiRequest('/auth/permissions').then((data) => ({ key: 'myPermissions', data }))
        );
      }
      if (activeRole === 'staff' && currentSession?.userId) {
        tasks.push(
          staffService.getStaffById(currentSession.userId).then((me) => ({ key: 'staffs', data: [me] })),
          shiftService.listMyAssignedShifts(currentSession.userId).then((data) => ({ key: 'shifts', data })),
          attendanceService.getMyCurrentAttendance().then((data) => ({ key: 'myAttendance', data }))
        );
      }
      if (activeRole === 'manager' || activeRole === 'staff' || !activeRole) {
        tasks.push(
          shiftService.listElders().then((data) => ({ key: 'families', data })),
          apiRequest('/elders?page=0&size=50').then((page) => ({ key: 'elders', data: page?.items || [] })),
          alertService.listAlerts().then((data) => ({ key: 'alerts', data })),
          voiceSupportService.listVoiceSupportSessions().then((data) => ({ key: 'voiceSessions', data }))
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
          } else if (key === 'elders') {
            const list = Array.isArray(data) ? data : [];
            setElders(list);
            setSelectedElderId((prev) => (list.some((e) => e.id === prev) ? prev : list[0]?.id || ''));
          } else if (key === 'alerts') {
            setAlerts(data);
          } else if (key === 'caregivers') {
            setCaregivers(data);
          } else if (key === 'serviceRequests') {
            setServiceRequests(data);
          } else if (key === 'feedbacks') {
            setFeedbacks(data);
          } else if (key === 'deviceRequests') {
            setDeviceRequests(data);
          } else if (key === 'accounts') {
            setAccounts(data);
          } else if (key === 'rolePermissions') {
            setRolePermissions(data);
          } else if (key === 'myPermissions') {
            setMyPermissions(data);
          } else if (key === 'maintenances') {
            setMaintenances(data);
          } else if (key === 'voiceSessions') {
            setVoiceSessions(data);
          } else if (key === 'myAttendance') {
            setMyAttendance(data);
          }
        } else if (item.reason?.status === 401) {
          unauthorized = true;
        }
      }

      if (unauthorized) {
        clearAuthSession();
        setAuthSessionState(null);
      } else {
        setLastSyncedAt(new Date());
      }
    } catch (err) {
      setError(err?.message || 'Không thể tải dữ liệu từ backend.');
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

  const logout = useCallback(async () => {
    const token = getAuthToken();
    if (token) {
      try {
        await apiRequest('/auth/logout', { method: 'POST' });
      } catch {
        // Không chặn thao tác đăng xuất phía client nếu backend tạm mất kết nối
      }
    }
    clearAuthSession();
    setAuthSessionState(null);
    setSession(null);
    setLiveConnected(false);
    setFamilies([]);
    setElders([]);
    setStaffs([]);
    setShifts([]);
    setAlerts([]);
    setCaregivers([]);
    setServiceRequests([]);
    setFeedbacks([]);
    setAccounts([]);
    setRolePermissions([]);
    setMyPermissions(null);
    setMaintenances([]);
    setVoiceSessions([]);
    setLastVoiceEvent(null);
    setMyAttendance(null);
    setCurrentStaffId('');
    setError('');
  }, [setSession]);

  const checkInMyShift = useCallback(
    async ({ shiftId = null, note = null } = {}) => {
      setAttendanceBusy(true);
      try {
        await attendanceService.checkInShift({ shiftId, note });
        const latest = await attendanceService.getMyCurrentAttendance();
        setMyAttendance(latest);
        setStaffs((prev) =>
          prev.map((s) => (s.id === latest?.staffId ? { ...s, dutyStatus: 'ONLINE' } : s))
        );
        notify('Đã Check-in vào ca trực thành công.');
        return latest;
      } catch (err) {
        notify(err?.message || 'Không thể Check-in vào ca trực.');
        throw err;
      } finally {
        setAttendanceBusy(false);
      }
    },
    [notify]
  );

  const checkOutMyShift = useCallback(
    async ({ note = null } = {}) => {
      setAttendanceBusy(true);
      try {
        await attendanceService.checkOutShift({ note });
        const latest = await attendanceService.getMyCurrentAttendance();
        setMyAttendance(latest);
        setStaffs((prev) =>
          prev.map((s) => (s.id === latest?.staffId ? { ...s, dutyStatus: 'OFFLINE' } : s))
        );
        notify('Đã Check-out kết thúc ca trực.');
        return latest;
      } catch (err) {
        notify(err?.message || 'Không thể Check-out ca trực.');
        throw err;
      } finally {
        setAttendanceBusy(false);
      }
    },
    [notify]
  );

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
        if (evt?.type === 'vital.synced' && evt?.payload?.elderId) {
          const v = evt.payload;
          setFamilies((prev) =>
            prev.map((f) =>
              f.id === v.elderId
                ? {
                    ...f,
                    bpm: v.heartRate ?? f.bpm,
                    spo2: v.spo2 ?? f.spo2,
                    watchBattery: v.batteryPercent ?? f.watchBattery,
                    watchOnline: true,
                    lastVitalAt: v.measuredAt || v.lastSyncAt || f.lastVitalAt,
                  }
                : f
            )
          );
          setElders((prev) =>
            prev.map((e) =>
              e.id === v.elderId
                ? {
                    ...e,
                    bpm: v.heartRate ?? e.bpm,
                    spo2: v.spo2 ?? e.spo2,
                    watchBattery: v.batteryPercent ?? e.watchBattery,
                    watchOnline: true,
                    lastVitalAt: v.measuredAt || v.lastSyncAt || e.lastVitalAt,
                  }
                : e
            )
          );
          setLastVitalEvent({ payload: v, at: Date.now() });
          return;
        }
        if (evt?.type?.startsWith('voice.') && evt?.payload) {
          const sessionItem = evt.payload;
          if (streamRole === 'staff') {
            if (sessionItem.handledByStaffId && sessionItem.handledByStaffId !== authSession?.userId) {
              return;
            }
            if (!sessionItem.handledByStaffId && !activeShiftElderIdsRef.current.has(sessionItem.elderId)) {
              return;
            }
          }
          setVoiceSessions((prev) => {
            const exists = prev.some((s) => s.id === sessionItem.id);
            return exists
              ? prev.map((s) => (s.id === sessionItem.id ? { ...s, ...sessionItem } : s))
              : [sessionItem, ...prev];
          });
          setLastVoiceEvent({
            type: evt.type,
            sessionId: sessionItem.id,
            payload: sessionItem,
            at: Date.now(),
          });
          if (evt.type === 'voice.requested') {
            notify(`Yêu cầu hỗ trợ giọng nói mới từ ${sessionItem.elderFullName || 'Người cao tuổi'}!`);
          } else if (evt.type === 'voice.message') {
            const msgs = sessionItem.messages || [];
            const last = msgs[msgs.length - 1];
            if (last?.senderRole === 'ELDER') {
              notify(`${sessionItem.elderFullName}: "${last.messageText}"`);
            }
          }
          return;
        }
        if (!evt?.alert) return;
        if (streamRole === 'staff' && !activeShiftElderIdsRef.current.has(evt.alert.elderlyId)) {
          return;
        }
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
  }, [canStreamAlerts, streamRole, authSession?.userId, notify]);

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

  const assignStaffElders = async (staffId, elderIds, note = null) => {
    const updated = await staffService.assignStaffElders(staffId, elderIds, note, staffs);
    setStaffs((prev) => prev.map((s) => (s.id === staffId ? updated : s)));
    try {
      const freshFamilies = await shiftService.listElders();
      setFamilies(Array.isArray(freshFamilies) ? freshFamilies : []);
    } catch {
      // Không chặn thao tác nếu tải lại danh sách phụ thất bại
    }
    notify(`Đã cập nhật ${updated.assignedElderIds.length} hộ giám sát cho ${updated.fullName}.`);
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

  const resolveAlert = async (id, nextStatus = 'RESOLVED', note = '', options = {}) => {
    const updated = await alertService.resolveAlert(id, nextStatus, note, options);
    setAlerts((prev) =>
      alertService.sortAlertsByPriority(prev.map((a) => (a.id === id ? updated : a)))
    );
    notify(
      nextStatus === 'FALSE_ALARM'
        ? `Đã đánh dấu ${id} là Báo động giả.`
        : nextStatus === 'DANGEROUS_RESOLVED'
          ? `Đã đóng sự cố ${id} (Trường hợp nguy hiểm).`
          : `Đã đóng sự cố ${id} (Xác nhận an toàn).`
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

  // --- Quản trị Admin & Manager live-DB actions (Hung) ---
  const decideCaregiver = useCallback(
    async (caregiverId, status, label) => {
      const updated = await apiRequest(`/caregivers/${caregiverId}/recruitment`, {
        method: 'PATCH',
        body: { status },
      });
      setCaregivers((prev) => prev.map((c) => (c.id === caregiverId ? updated : c)));
      notify(`${status === 'APPROVED' ? 'Đã phê duyệt' : 'Đã từ chối'} hồ sơ ${label}.`);
      return updated;
    },
    [notify]
  );

  const toggleAccountStatus = useCallback(
    async (acc) => {
      const roleKey = acc.role || acc.accountType;
      const isCurrentlyLocked = acc.locked || acc.status === 'LOCKED' || acc.status === 'INACTIVE';
      const nextLocked = !isCurrentlyLocked;
      const updated = await apiRequest(`/admins/accounts/${roleKey}/${acc.id}/status`, {
        method: 'PATCH',
        body: { locked: nextLocked, status: nextLocked ? 'LOCKED' : 'ACTIVE' },
      });
      setAccounts((prev) =>
        prev.map((item) => (item.id === acc.id && (item.role || item.accountType) === roleKey ? updated : item))
      );
      notify(`${nextLocked ? 'Đã tạm khóa' : 'Đã mở khóa'} tài khoản ${acc.fullName || acc.identifier}.`);
      return updated;
    },
    [notify]
  );

  const createAdminAccount = useCallback(
    async (payload) => {
      const created = await apiRequest('/admins/accounts', {
        method: 'POST',
        body: payload,
      });
      setAccounts((prev) => [created, ...prev]);
      if (created.accountType === 'STAFF') {
        staffService.listStaffs().then(setStaffs).catch(() => {});
      }
      notify(`Đã tạo tài khoản ${created.fullName} (${created.accountType}).`);
      return created;
    },
    [notify]
  );

  const updateAdminAccount = useCallback(
    async (currentRole, id, payload) => {
      const updated = await apiRequest(`/admins/accounts/${currentRole}/${id}`, {
        method: 'PUT',
        body: payload,
      });
      setAccounts((prev) =>
        prev.map((item) =>
          item.id === id && (item.role || item.accountType) === currentRole ? updated : item
        )
      );
      if (currentRole === 'STAFF' || updated.accountType === 'STAFF') {
        staffService.listStaffs().then(setStaffs).catch(() => {});
      }
      const switched = payload?.newRole && payload.newRole !== currentRole;
      notify(
        switched
          ? `Đã cập nhật và chuyển vai trò ${updated.fullName} sang ${updated.accountType}.`
          : `Đã cập nhật tài khoản ${updated.fullName}.`
      );
      return updated;
    },
    [notify]
  );

  const updateRolePermissionMatrix = useCallback(
    async (roleCode, payload) => {
      const updated = await apiRequest(`/admins/roles-permissions/${roleCode}`, {
        method: 'PUT',
        body: payload,
      });
      setRolePermissions((prev) => {
        const exists = prev.some((r) => r.role === roleCode);
        return exists ? prev.map((r) => (r.role === roleCode ? updated : r)) : [...prev, updated];
      });
      notify(`Đã lưu cấu hình quyền hạn cho vai trò ${updated.displayName}.`);
      return updated;
    },
    [notify]
  );

  // --- UC-05: Manager quản lý Hồ sơ & Tài khoản Người cao tuổi + Liên hệ khẩn cấp ---
  const createElderProfile = useCallback(
    async (payload) => {
      const created = await apiRequest('/elders', {
        method: 'POST',
        body: payload,
      });
      setElders((prev) => [created, ...prev]);
      shiftService.listElders().then((rows) => setFamilies(Array.isArray(rows) ? rows : [])).catch(() => {});
      notify(`Đã tạo hồ sơ ${created.fullName} thành công.`);
      return created;
    },
    [notify]
  );

  const updateElderProfile = useCallback(
    async (id, payload) => {
      const updated = await apiRequest(`/elders/${id}`, {
        method: 'PUT',
        body: payload,
      });
      setElders((prev) => prev.map((e) => (e.id === id ? updated : e)));
      shiftService.listElders().then((rows) => setFamilies(Array.isArray(rows) ? rows : [])).catch(() => {});
      notify(`Đã cập nhật hồ sơ & liên hệ khẩn cấp của ${updated.fullName}.`);
      return updated;
    },
    [notify]
  );

  const patchElderManagement = useCallback(
    async (id, payload) => {
      const updated = await apiRequest(`/elders/${id}/management`, {
        method: 'PATCH',
        body: payload,
      });
      setElders((prev) => prev.map((e) => (e.id === id ? updated : e)));
      shiftService.listElders().then((rows) => setFamilies(Array.isArray(rows) ? rows : [])).catch(() => {});
      notify(`Đã cập nhật thông tin quản lý của ${updated.fullName}.`);
      return updated;
    },
    [notify]
  );

  const addElderGuardian = useCallback(
    async (elderId, payload) => {
      const updated = await apiRequest(`/elders/${elderId}/guardians`, {
        method: 'POST',
        body: payload,
      });
      setElders((prev) => prev.map((e) => (e.id === elderId ? updated : e)));
      shiftService.listElders().then((rows) => setFamilies(Array.isArray(rows) ? rows : [])).catch(() => {});
      notify(`Đã liên kết thêm Người giám hộ cho ${updated.fullName}.`);
      return updated;
    },
    [notify]
  );

  const removeElderGuardian = useCallback(
    async (elderId, guardianId) => {
      const updated = await apiRequest(`/elders/${elderId}/guardians/${guardianId}`, {
        method: 'DELETE',
      });
      setElders((prev) => prev.map((e) => (e.id === elderId ? updated : e)));
      shiftService.listElders().then((rows) => setFamilies(Array.isArray(rows) ? rows : [])).catch(() => {});
      notify(`Đã gỡ liên kết Người giám hộ khỏi ${updated.fullName}.`);
      return updated;
    },
    [notify]
  );

  const acknowledgeFb = useCallback(
    async (feedbackId, payload = null) => {
      const updated = await apiRequest(`/feedbacks/${feedbackId}/acknowledge`, {
        method: 'PATCH',
        body: payload || undefined,
      });
      setFeedbacks((prev) => prev.map((item) => (item.id === feedbackId ? updated : item)));
      notify('Đã cập nhật xử lý phản hồi trên hệ thống.');
      return updated;
    },
    [notify]
  );

  const resolveAndDeleteFb = useCallback(
    async (feedbackId) => {
      await apiRequest(`/feedbacks/${feedbackId}`, { method: 'DELETE' });
      setFeedbacks((prev) => prev.filter((item) => item.id !== feedbackId));
      notify('Đã lưu feedback vào sheet trên Docker và xóa khỏi database.');
    },
    [notify]
  );

  const downloadFeedbackArchiveSheet = useCallback(async () => {
    const token = getAuthToken();
    const res = await fetch('/api/v1/feedbacks/archive-sheet', {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
    if (!res.ok) {
      let msg = `Không thể tải sheet lưu trữ feedback (HTTP ${res.status}).`;
      try {
        const body = await res.json();
        if (body?.message) msg = body.message;
      } catch {
        // ignore JSON parse errors
      }
      throw new Error(msg);
    }
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'feedback_archive.xlsx';
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
    notify('Đã tải file feedback_archive.xlsx từ Docker.');
  }, [notify]);

  const resolveAndDeleteDeviceRequest = useCallback(
    async (requestId) => {
      await apiRequest(`/device-requests/${requestId}`, { method: 'DELETE' });
      setDeviceRequests((prev) => prev.filter((item) => item.id !== requestId));
      notify('Đã xử lý xong và xóa yêu cầu thiết bị khỏi hệ thống.');
    },
    [notify]
  );

  const runMaintenance = useCallback(
    async ({ serverModule, actionTitle, status = 'COMPLETED', technicalLog }) => {
      const created = await apiRequest('/server-maintenances', {
        method: 'POST',
        body: { serverModule, actionTitle, status, technicalLog },
      });
      setMaintenances((prev) => [created, ...prev]);
      notify(`Đã ghi nhận: ${actionTitle}.`);
      return created;
    },
    [notify]
  );

  const refreshMyPermissions = useCallback(async () => {
    if (!getAuthToken()) return;
    const role = String(getAuthSession()?.role || '').toLowerCase();
    if (role !== 'staff' && role !== 'manager') return;
    try {
      const data = await apiRequest('/auth/permissions');
      setMyPermissions(data);
    } catch {
      // giữ nguyên trạng thái hiện tại nếu lỗi mạng tạm thời
    }
  }, []);

  const value = {
    families,
    elders,
    setElders,
    staffs,
    shifts,
    alerts,
    setAlerts,
    caregivers,
    serviceRequests,
    feedbacks,
    deviceRequests,
    accounts,
    setAccounts,
    rolePermissions,
    setRolePermissions,
    myPermissions,
    refreshMyPermissions,
    maintenances,
    currentStaffId,
    setCurrentStaffId,
    currentStaff,
    myAttendance,
    attendanceBusy,
    checkInMyShift,
    checkOutMyShift,
    liveConnected: canStreamAlerts && liveConnected,
    lastAlertEvent,
    voiceSessions,
    setVoiceSessions,
    lastVoiceEvent,
    lastVitalEvent,
    loading,
    error,
    lastSyncedAt,
    authSession,
    refreshFromApi,
    refreshDashboard: refreshFromApi,
    logout,
    createStaff,
    updateStaff,
    toggleStaffDuty,
    toggleStaffAccount,
    assignStaffElders,
    loadShiftsForDate,
    createShift,
    updateShift,
    deleteShift,
    acknowledgeAlert,
    resolveAlert,
    triggerEmergencyEvent,
    decideCaregiver,
    toggleAccountStatus,
    createAdminAccount,
    updateAdminAccount,
    updateRolePermissionMatrix,
    createElderProfile,
    updateElderProfile,
    patchElderManagement,
    addElderGuardian,
    removeElderGuardian,
    acknowledgeFb,
    resolveAndDeleteFb,
    downloadFeedbackArchiveSheet,
    resolveAndDeleteDeviceRequest,
    runMaintenance,
    selectedElderId,
    setSelectedElderId,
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
