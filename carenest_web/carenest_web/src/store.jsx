import { createContext, useContext, useState } from 'react';
import * as mock from './data/mock.js';

const Store = createContext(null);
export const useStore = () => useContext(Store);

export function StoreProvider({ children }) {
  const [alerts, setAlerts] = useState(mock.alerts);
  const [applications, setApplications] = useState(mock.applications);
  const [careFb, setCareFb] = useState(mock.caregiverFeedback);
  const [aiFb, setAiFb] = useState(mock.aiFeedback);
  const [accounts, setAccounts] = useState(mock.accounts);
  const [search, setSearch] = useState('');
  const [toast, setToast] = useState('');
  const [modal, setModal] = useState(null); // { title, rows: [[nhãn, giá trị]] } hoặc { title, content }

  const notify = (msg) => {
    setToast(msg);
    clearTimeout(window.__toast);
    window.__toast = setTimeout(() => setToast(''), 2600);
  };
  // Tìm kiếm trên thanh trên cùng
  const match = (...fields) => fields.join(' ').toLowerCase().includes(search.trim().toLowerCase());

  return (
    <Store.Provider value={{ alerts, setAlerts, applications, setApplications, careFb, setCareFb, aiFb, setAiFb, accounts, setAccounts, search, setSearch, match, toast, notify, modal, setModal }}>
      {children}
    </Store.Provider>
  );
}
