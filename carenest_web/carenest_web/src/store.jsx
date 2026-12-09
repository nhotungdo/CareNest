import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import {
  checkWebSessionTimeout,
  clearSession,
  getSession,
  logoutWeb,
  saveSession,
  touchSessionActivity,
} from './api.js';
import * as mock from './data/mock.js';

const Store = createContext(null);
export const useStore = () => useContext(Store);

const ACTIVITY_EVENTS = ['mousemove', 'mousedown', 'keydown', 'scroll', 'touchstart', 'click'];
const ACTIVITY_THROTTLE_MS = 5000;
const SESSION_CHECK_INTERVAL_MS = 5000;

export function StoreProvider({ children }) {
  const [session, setSessionState] = useState(() => getSession());
  const [alerts, setAlerts] = useState(mock.alerts);
  const [applications, setApplications] = useState(mock.applications);
  const [careFb, setCareFb] = useState(mock.caregiverFeedback);
  const [aiFb, setAiFb] = useState(mock.aiFeedback);
  const [accounts, setAccounts] = useState(mock.accounts);
  const [search, setSearch] = useState('');
  const [toast, setToast] = useState('');
  const [modal, setModal] = useState(null);

  const notify = useCallback((msg) => {
    setToast(msg);
    clearTimeout(window.__toast);
    window.__toast = setTimeout(() => setToast(''), 3400);
  }, []);

  const setSession = useCallback((next, rememberMe = false) => {
    saveSession(next, next?.rememberMe ?? rememberMe);
    setSessionState(next ? getSession() : null);
  }, []);

  const signOut = useCallback(async () => {
    await logoutWeb();
    setSessionState(null);
    setModal(null);
    notify('Đã đăng xuất khỏi hệ thống CareNest.');
  }, [notify]);

  // Quản lý phiên đăng nhập Web:
  // - Idle Timeout = 10 phút không thao tác
  // - Absolute Timeout = 30 phút kể từ lúc đăng nhập
  // - Nếu session.rememberMe === true ("Ghi nhớ đăng nhập"): bỏ qua giới hạn timeout của session
  useEffect(() => {
    if (!session || session.rememberMe === true) {
      return undefined;
    }

    let lastRecordedActivity = 0;

    const evaluateTimeout = () => {
      const result = checkWebSessionTimeout();
      if (!result.expired) return false;

      clearSession();
      setSessionState(null);
      setModal(null);
      if (result.reason === 'ABSOLUTE') {
        notify('Phiên làm việc 30 phút đã kết thúc (Absolute Timeout). Vui lòng đăng nhập lại.');
      } else {
        notify('Phiên đăng nhập đã hết hạn sau 10 phút không thao tác (Idle Timeout).');
      }
      return true;
    };

    const handleUserActivity = () => {
      const now = Date.now();
      if (now - lastRecordedActivity < ACTIVITY_THROTTLE_MS) return;
      lastRecordedActivity = now;
      if (!evaluateTimeout()) {
        touchSessionActivity();
      }
    };

    const handleVisibilityOrFocus = () => {
      evaluateTimeout();
    };

    ACTIVITY_EVENTS.forEach((evt) =>
      window.addEventListener(evt, handleUserActivity, { passive: true })
    );
    document.addEventListener('visibilitychange', handleVisibilityOrFocus);
    window.addEventListener('focus', handleVisibilityOrFocus);

    const intervalId = window.setInterval(evaluateTimeout, SESSION_CHECK_INTERVAL_MS);

    return () => {
      ACTIVITY_EVENTS.forEach((evt) => window.removeEventListener(evt, handleUserActivity));
      document.removeEventListener('visibilitychange', handleVisibilityOrFocus);
      window.removeEventListener('focus', handleVisibilityOrFocus);
      window.clearInterval(intervalId);
    };
  }, [session, notify]);

  const match = (...fields) =>
    fields
      .filter(Boolean)
      .join(' ')
      .toLowerCase()
      .includes(search.trim().toLowerCase());

  return (
    <Store.Provider
      value={{
        session,
        setSession,
        signOut,
        alerts,
        setAlerts,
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
      }}
    >
      {children}
    </Store.Provider>
  );
}
