import { createContext, useContext, useState } from 'react';
import { getStoredSession, saveStoredSession } from './data/api.js';
import * as mock from './data/mock.js';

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
export const useStore = () => useContext(Store);

export function StoreProvider({ children }) {
  const [alerts, setAlerts] = useState(mock.alerts);
  const [applications, setApplications] = useState(mock.applications);
  const [careFb, setCareFb] = useState(mock.caregiverFeedback);
  const [aiFb, setAiFb] = useState(mock.aiFeedback);
  const [accounts, setAccounts] = useState(mock.accounts);
  const [elders, setElders] = useState(SEED_ELDERS);
  const [selectedElderId, setSelectedElderId] = useState(SEED_ELDERS[0].id);
  const [mockCameras, setMockCameras] = useState(SEED_CAMERAS);
  const [mockWatches, setMockWatches] = useState(SEED_WATCHES);
  const [mockVitals, setMockVitals] = useState(SEED_VITALS);
  const [mockVitalAlerts, setMockVitalAlerts] = useState([]);
  const [session, setSessionState] = useState(getStoredSession);
  const [search, setSearch] = useState('');
  const [toast, setToast] = useState('');
  const [modal, setModal] = useState(null); // { title, rows: [[nhãn, giá trị]] } hoặc { title, content }

  const setSession = (next) => {
    setSessionState(next);
    saveStoredSession(next);
  };

  const notify = (msg) => {
    setToast(msg);
    clearTimeout(window.__toast);
    window.__toast = setTimeout(() => setToast(''), 2600);
  };
  // Tìm kiếm trên thanh trên cùng
  const match = (...fields) => fields.join(' ').toLowerCase().includes(search.trim().toLowerCase());

  return (
    <Store.Provider value={{
      alerts, setAlerts, applications, setApplications, careFb, setCareFb, aiFb, setAiFb,
      accounts, setAccounts, elders, setElders, selectedElderId, setSelectedElderId,
      mockCameras, setMockCameras, mockWatches, setMockWatches, mockVitals, setMockVitals,
      mockVitalAlerts, setMockVitalAlerts, session, setSession, search, setSearch, match,
      toast, notify, modal, setModal,
    }}>
      {children}
    </Store.Provider>
  );
}
