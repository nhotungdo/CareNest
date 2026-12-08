import { useEffect } from 'react';
import { Navigate, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Button, Icon } from './ui.jsx';
import { useStore } from '../store.jsx';

const shiftLabel = {
  MORNING: 'Ca sáng · 06:00 – 14:00',
  AFTERNOON: 'Ca chiều · 14:00 – 22:00',
  NIGHT: 'Ca đêm · 22:00 – 06:00',
};

const config = {
  staff: {
    logo: 'videocam',
    subtitle: 'Trạm trực Camera Staff',
    section: 'TRỰC CA & CẢNH BÁO',
    roleLabel: 'Staff · Trực Camera AI',
    nav: (s) => [
      ['/staff', 'notifications_active', 'Thông báo AI', s.alerts.filter((a) => a.alertStatus !== 'RESOLVED').length, 'red'],
      ['/staff/families', 'family_restroom', 'Hồ sơ gia đình', s.elders.length, 'teal'],
    ],
    search: { '': 'Tìm tên người cao tuổi, mã Camera, SĐT người thân...' },
  },
  manager: {
    logo: 'shield_with_heart',
    subtitle: 'Cổng điều phối Manager',
    section: 'QUẢN LÝ & ĐIỀU PHỐI',
    roleLabel: 'Manager · Duyệt & Phân công',
    nav: (s) => [
      ['/manager', 'dashboard', 'Trang chính Manager'],
      ['/manager/approvals', 'how_to_reg', 'Phê duyệt hồ sơ', s.caregivers.filter((c) => c.recruitmentStatus === 'PENDING').length, 'orange'],
      ['/manager/assignments', 'assignment_ind', 'Phân công công việc', s.serviceRequests.length, 'teal'],
      ['/manager/profiles', 'folder_shared', 'Hồ sơ chung', s.elders.length + s.staffs.length + s.caregivers.length, 'teal'],
      ['/manager/feedback', 'reviews', 'Feedback Caregiver', s.feedbacks.filter((f) => f.status === 'NEW').length, 'orange'],
    ],
    search: {
      '': 'Tìm thống kê hồ sơ, ca trực, phản hồi...',
      approvals: 'Tìm ứng viên Caregiver theo tên, SĐT hoặc email...',
      assignments: 'Tìm Staff trực camera hoặc dịch vụ Caregiver...',
      profiles: 'Tìm hồ sơ Gia đình, Staff hoặc Caregiver...',
      feedback: 'Tìm phản hồi dịch vụ Caregiver...',
    },
  },
  admin: {
    logo: 'shield_with_heart',
    subtitle: 'Quản trị hệ thống Admin',
    section: 'HỆ THỐNG & BẢO TRÌ',
    roleLabel: 'Admin · Quản trị Web & Server',
    nav: (s) => [
      ['/admin', 'admin_panel_settings', 'Trang chính Admin'],
      ['/admin/accounts', 'manage_accounts', 'Quản lý tài khoản', s.accounts.length, 'teal'],
      ['/admin/maintenance', 'dns', 'Bảo trì Server & API', s.maintenances.length, 'green'],
      ['/admin/feedback', 'reviews', 'Feedback về AI', s.feedbacks.filter((f) => f.status === 'NEW').length, 'orange'],
      ['/admin/settings', 'settings', 'Cài đặt Web'],
    ],
    search: {
      '': 'Tìm thống kê tài khoản, API, phản hồi AI...',
      accounts: 'Tìm email, username hoặc vai trò phân quyền...',
      maintenance: 'Tìm dịch vụ Server, module AI, nhật ký bảo trì...',
      feedback: 'Tìm phản hồi về AI, hệ thống...',
      settings: 'Tìm cài đặt Web, ngưỡng AI, bảo mật...',
    },
  },
};

export default function Layout({ role }) {
  const store = useStore();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const c = config[role];
  const page = pathname.split('/')[2] || '';

  useEffect(() => {
    store.setSearch('');
    store.setModal(null);
  }, [pathname]);

  if (!store.session) {
    return <Navigate to="/" replace />;
  }
  if (store.session.role !== role) {
    return <Navigate to={`/${store.session.role}`} replace />;
  }

  const user = store.session.user || {};
  const displayName = user.fullName || user.username || user.email || 'Tài khoản CareNest';
  const avatarLetter = displayName.trim().charAt(0).toUpperCase() || role.charAt(0).toUpperCase();
  const subtitle = `${c.roleLabel}${user.email ? ` · ${user.email}` : ''}`;

  const handleLogout = () => {
    store.logout();
    navigate('/', { replace: true });
  };

  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-icon"><Icon name={c.logo} size={22} /></span>
          <div><strong>CareNest</strong><small>{c.subtitle}</small></div>
        </div>
        <div className="section">{c.section}</div>
        <nav>
          {c.nav(store).map(([to, icon, label, count, tone]) => (
            <NavLink key={to} to={to} end className="nav-item">
              <Icon name={icon} size={19} />
              <span className="nav-label">{label}</span>
              {count > 0 && <span className={`count ${tone}`}>{count}</span>}
            </NavLink>
          ))}
        </nav>
        <div className="side-foot">
          {role === 'staff' && (
            <div className="shift">
              <b>{shiftLabel[user.workShift] || 'Ca trực theo phân công'}</b>
              <span>{store.elders.length} hộ gia đình được gán</span>
            </div>
          )}
          <button type="button" className="nav-item" onClick={handleLogout} style={{ background: 'none', border: 'none', width: '100%', cursor: 'pointer', textAlign: 'left' }}>
            <Icon name="logout" size={19} />Đăng xuất
          </button>
        </div>
      </aside>

      <div className="main">
        <header className="topbar">
          <label className="search">
            <Icon name="search" />
            <input value={store.search} onChange={(e) => store.setSearch(e.target.value)} placeholder={c.search[page] || c.search['']} />
          </label>
          <div className="top-right">
            {role === 'staff' && <span className="live"><Icon name="sensors" size={15} />Đồng bộ trực tiếp CSDL</span>}
            <Button variant="outline" icon="refresh" onClick={() => store.refreshDashboard()} disabled={store.loading}>
              {store.loading ? 'Đang tải...' : 'Làm mới'}
            </Button>
            <div className="user">
              <span className="avatar teal">{avatarLetter}</span>
              <div><b>{displayName}</b><small>{subtitle}</small></div>
            </div>
          </div>
        </header>
        <main className="content">
          {store.error && (
            <div className="form-msg" role="alert" style={{ marginBottom: 16 }}>
              Lỗi kết nối Backend: {store.error}
            </div>
          )}
          <Outlet />
        </main>
      </div>

      {store.modal && (
        <div className="overlay" onClick={() => store.setModal(null)}>
          <div className="modal" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <h3>{store.modal.title}</h3>
            {store.modal.rows?.map(([k, v]) => <div className="kv" key={k}><span>{k}</span><b>{v || '—'}</b></div>)}
            {store.modal.content}
            <Button variant="outline" className="block" onClick={() => store.setModal(null)}>Đóng</Button>
          </div>
        </div>
      )}
      {store.toast && <div className="toast" role="status">{store.toast}</div>}
    </div>
  );
}
