import { Navigate, Route, Routes } from 'react-router-dom';
import Layout from './components/Layout.jsx';
import Login from './pages/Login.jsx';
import ImportData from './pages/ImportData.jsx';
import { StaffAlerts, StaffFamilies } from './pages/Staff.jsx';
import CameraWall from './pages/CameraWall.jsx';
import { AlertDetail } from './pages/AlertDetail.jsx';
import { StaffBriefing } from './pages/StaffBriefing.jsx';
import { VoiceSupport } from './pages/VoiceSupport.jsx';
import { ManagerHome, Approvals, Assignments, ElderlyManagement, Profiles, CaregiverFeedback } from './pages/Manager.jsx';
import { ServiceCatalog } from './pages/ServiceCoordination.jsx';
import Devices from './pages/Devices.jsx';
import DeviceConditionManagement from './pages/DeviceConditionManagement.jsx';
import Thresholds from './pages/Thresholds.jsx';
import VitalsHistory from './pages/VitalsHistory.jsx';
import OperationalReports from './pages/OperationalReports.jsx';
import ManagerRevenue from './pages/ManagerRevenue.jsx';
import { StaffList, StaffProfile } from './pages/StaffManagement.jsx';
import { ShiftPlanner } from './pages/ShiftPlanner.jsx';
import { VerificationTemplates } from './pages/VerificationTemplates.jsx';
import { AdminHome, Accounts, RolesPermissions, ApiKeyManagement, SystemAuditLogs, Maintenance, AdminDeviceRequests, AiFeedback, Settings } from './pages/Admin.jsx';
import AdminServicePackages from './pages/AdminServicePackages.jsx';

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<Login />} />
      <Route path="/staff" element={<Layout role="staff" />}>
        <Route index element={<StaffAlerts />} />
        <Route path="briefing" element={<StaffBriefing />} />
        <Route path="voice-support" element={<VoiceSupport />} />
        <Route path="cameras" element={<CameraWall />} />
        <Route path="alerts/:id" element={<AlertDetail />} />
        <Route path="families" element={<StaffFamilies />} />
      </Route>
      <Route path="/manager" element={<Layout role="manager" />}>
        <Route index element={<ManagerHome />} />
        <Route path="elders" element={<ElderlyManagement />} />
        <Route path="staffs" element={<StaffList />} />
        <Route path="staffs/:id" element={<StaffProfile />} />
        <Route path="shifts" element={<ShiftPlanner />} />
        <Route path="templates" element={<VerificationTemplates />} />
        <Route path="approvals" element={<Approvals />} />
        <Route path="assignments" element={<Assignments />} />
        <Route path="service-catalog" element={<ServiceCatalog />} />
        <Route path="devices" element={<Devices />} />
        <Route path="device-condition" element={<DeviceConditionManagement />} />
        <Route path="device-inventory" element={<Navigate to="/manager/devices" replace />} />
        <Route path="thresholds" element={<Thresholds />} />
        <Route path="vitals" element={<VitalsHistory />} />
        <Route path="reports" element={<OperationalReports />} />
        <Route path="revenue" element={<ManagerRevenue />} />
        <Route path="profiles" element={<Profiles />} />
        <Route path="feedback" element={<CaregiverFeedback />} />
        <Route path="import" element={<ImportData key="manager" role="manager" />} />
      </Route>
      <Route path="/admin" element={<Layout role="admin" />}>
        <Route index element={<AdminHome />} />
        <Route path="accounts" element={<Accounts />} />
        <Route path="roles" element={<RolesPermissions />} />
        <Route path="packages" element={<AdminServicePackages />} />
        <Route path="devices" element={<Navigate to="/admin" replace />} />
        <Route path="api-keys" element={<ApiKeyManagement />} />
        <Route path="audit-logs" element={<SystemAuditLogs />} />
        <Route path="maintenance" element={<Maintenance />} />
        <Route path="device-requests" element={<AdminDeviceRequests />} />
        <Route path="feedback" element={<AiFeedback />} />
        <Route path="settings" element={<Settings />} />
        <Route path="import" element={<ImportData key="admin" role="admin" />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
