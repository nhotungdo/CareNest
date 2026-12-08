import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import * as api from './api.js';

const Store = createContext(null);
export const useStore = () => useContext(Store);

export function StoreProvider({ children }) {
  const [session, setSession] = useState(() => api.loadSession());
  const [elders, setElders] = useState([]);
  const [alerts, setAlerts] = useState([]);
  const [staffs, setStaffs] = useState([]);
  const [caregivers, setCaregivers] = useState([]);
  const [serviceRequests, setServiceRequests] = useState([]);
  const [feedbacks, setFeedbacks] = useState([]);
  const [accounts, setAccounts] = useState([]);
  const [maintenances, setMaintenances] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [lastSyncedAt, setLastSyncedAt] = useState(null);
  const [search, setSearch] = useState('');
  const [toast, setToast] = useState('');
  const [modal, setModal] = useState(null);

  const notify = useCallback((msg) => {
    setToast(msg);
    clearTimeout(window.__toast);
    window.__toast = setTimeout(() => setToast(''), 2800);
  }, []);

  const match = useCallback(
    (...fields) => fields.filter(Boolean).join(' ').toLowerCase().includes(search.trim().toLowerCase()),
    [search],
  );

  const clearData = useCallback(() => {
    setElders([]);
    setAlerts([]);
    setStaffs([]);
    setCaregivers([]);
    setServiceRequests([]);
    setFeedbacks([]);
    setAccounts([]);
    setMaintenances([]);
    setError('');
    setLastSyncedAt(null);
  }, []);

  const logout = useCallback(() => {
    api.saveSession(null);
    setSession(null);
    clearData();
  }, [clearData]);

  const refreshDashboard = useCallback(
    async (targetSession = session) => {
      if (!targetSession?.token) return;
      setLoading(true);
      setError('');
      try {
        const [profile] = await Promise.all([api.refreshProfile(targetSession)]);
        const updatedSession = { ...targetSession, user: profile };
        api.saveSession(updatedSession);
        setSession(updatedSession);

        if (targetSession.role === 'staff') {
          const data = await api.fetchStaffDashboard(targetSession.token);
          setElders(data.elders);
          setAlerts(data.alerts);
        } else if (targetSession.role === 'manager') {
          const data = await api.fetchManagerDashboard(targetSession.token);
          setElders(data.elders);
          setStaffs(data.staffs);
          setCaregivers(data.caregivers);
          setServiceRequests(data.serviceRequests);
          setFeedbacks(data.feedbacks);
        } else if (targetSession.role === 'admin') {
          const data = await api.fetchAdminDashboard(targetSession.token);
          setAccounts(data.accounts);
          setFeedbacks(data.feedbacks);
          setMaintenances(data.maintenances);
        }
        setLastSyncedAt(new Date());
      } catch (err) {
        if (err.status === 401) {
          logout();
          notify('Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.');
        } else {
          setError(err.message || 'Không thể tải dữ liệu từ backend.');
        }
      } finally {
        setLoading(false);
      }
    },
    [session, logout, notify],
  );

  useEffect(() => {
    if (session?.token) {
      refreshDashboard(session);
    } else {
      clearData();
    }
    // Only re-fetch when token/role identity changes
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [session?.token, session?.role]);

  const login = useCallback(
    async ({ identifier, password, role }) => {
      const nextSession = await api.loginAccount({ identifier, password, role });
      api.saveSession(nextSession);
      setSession(nextSession);
      return nextSession;
    },
    [],
  );

  const resolveAlert = useCallback(
    async (alertId) => {
      if (!session?.token) return;
      const updated = await api.resolveEmergencyAlert(session.token, alertId);
      setAlerts((prev) =>
        prev.map((a) => (a.id === alertId ? { ...a, alertStatus: updated.alertStatus } : a)),
      );
      setElders((prev) =>
        prev.map((e) => ({
          ...e,
          activeAlerts: (e.activeAlerts || []).filter((a) => a.id !== alertId),
        })),
      );
      notify('Đã xác nhận xử lý cảnh báo và lưu vào cơ sở dữ liệu.');
    },
    [session?.token, notify],
  );

  const decideCaregiver = useCallback(
    async (caregiverId, status, label) => {
      if (!session?.token) return;
      const updated = await api.updateCaregiverRecruitment(session.token, caregiverId, status);
      setCaregivers((prev) => prev.map((c) => (c.id === caregiverId ? updated : c)));
      notify(`${status === 'APPROVED' ? 'Đã phê duyệt' : 'Đã từ chối'} hồ sơ ${label}.`);
    },
    [session?.token, notify],
  );

  const toggleAccountStatus = useCallback(
    async (acc) => {
      if (!session?.token) return;
      const nextStatus = acc.status === 'ACTIVE' ? 'LOCKED' : 'ACTIVE';
      const updated = await api.updateAccountStatus(session.token, acc.accountType, acc.id, nextStatus);
      setAccounts((prev) =>
        prev.map((item) => (item.id === acc.id && item.accountType === acc.accountType ? updated : item)),
      );
      notify(`${nextStatus === 'LOCKED' ? 'Đã tạm khóa' : 'Đã mở khóa'} tài khoản ${acc.identifier}.`);
    },
    [session?.token, notify],
  );

  const acknowledgeFb = useCallback(
    async (feedbackId) => {
      if (!session?.token) return;
      const updated = await api.acknowledgeFeedback(session.token, feedbackId);
      setFeedbacks((prev) => prev.map((item) => (item.id === feedbackId ? updated : item)));
      notify('Đã ghi nhận phản hồi trên hệ thống.');
    },
    [session?.token, notify],
  );

  const runMaintenance = useCallback(
    async ({ serverModule, actionTitle, status = 'COMPLETED', technicalLog }) => {
      if (!session?.token) return;
      const created = await api.createServerMaintenance(session.token, {
        serverModule,
        actionTitle,
        status,
        technicalLog,
      });
      setMaintenances((prev) => [created, ...prev]);
      notify(`Đã ghi nhận: ${actionTitle}.`);
      return created;
    },
    [session?.token, notify],
  );

  return (
    <Store.Provider
      value={{
        session,
        login,
        logout,
        refreshDashboard,
        loading,
        error,
        lastSyncedAt,
        elders,
        alerts,
        staffs,
        caregivers,
        serviceRequests,
        feedbacks,
        accounts,
        maintenances,
        resolveAlert,
        decideCaregiver,
        toggleAccountStatus,
        acknowledgeFb,
        runMaintenance,
        search,
        setSearch,
        match,
        toast,
        notify,
        modal,
        setModal,
      }}
    >
      {children}
    </Store.Provider>
  );
}
