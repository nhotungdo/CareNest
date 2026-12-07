import { createContext, useContext, useEffect, useMemo, useState } from 'react';
import * as mock from './data/mock.js';
import * as staffService from './services/staffService.js';
import * as shiftService from './services/shiftService.js';
import * as alertService from './services/alertService.js';

const Store = createContext(null);
export const useStore = () => useContext(Store);

export function StoreProvider({ children }) {
  const [families] = useState(mock.families);
  const [staffs, setStaffs] = useState(mock.staffs);
  const [shifts, setShifts] = useState(mock.shifts);
  const [alerts, setAlerts] = useState(() => alertService.sortAlertsByPriority(mock.alerts));
  const [currentStaffId, setCurrentStaffId] = useState(mock.staffs[0].id);
  const [liveConnected, setLiveConnected] = useState(true);

  const [applications, setApplications] = useState(mock.applications);
  const [careFb, setCareFb] = useState(mock.caregiverFeedback);
  const [aiFb, setAiFb] = useState(mock.aiFeedback);
  const [accounts, setAccounts] = useState(mock.accounts);
  const [search, setSearch] = useState('');
  const [toast, setToast] = useState('');
  const [modal, setModal] = useState(null);

  const notify = (msg) => {
    setToast(msg);
    clearTimeout(window.__toast);
    window.__toast = setTimeout(() => setToast(''), 3200);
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

  // Đăng ký kênh sự kiện live (SSE khi có Backend, Event Bus khi chạy Mock)
  useEffect(() => {
    setLiveConnected(true);
    const unsub = alertService.subscribeLiveAlerts((evt) => {
      if (!evt?.alert) return;
      setAlerts((prev) => {
        const exists = prev.some((a) => a.id === evt.alert.id);
        const next = exists
          ? prev.map((a) => (a.id === evt.alert.id ? evt.alert : a))
          : [evt.alert, ...prev];
        return alertService.sortAlertsByPriority(next);
      });
    });
    return unsub;
  }, []);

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
    liveConnected,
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
