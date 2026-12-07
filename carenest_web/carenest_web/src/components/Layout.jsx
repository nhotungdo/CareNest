import { useEffect } from 'react';
import { Link, NavLink, Outlet, useLocation } from 'react-router-dom';
import { Button, Icon } from './ui.jsx';
import { useStore } from '../store.jsx';

const config = {
  staff: {
    logo: 'videocam', subtitle: 'Trạm trực Camera Staff', section: 'TRỰC CA & CẢNH BÁO',
    user: ['S', 'Nguyễn Minh Tuấn', 'Staff · Trực Camera AI'],
    nav: (s) => [
      ['/staff', 'notifications_active', 'Thông báo AI', s.alerts.filter((a) => a.primary || a.sos).length, 'red'],
      ['/staff/families', 'family_restroom', 'Hồ sơ gia đình', 4, 'teal'],
    ],
    search: { '': 'Tìm tên người cao tuổi, mã Camera, SĐT người thân...' },
  },
  manager: {
    logo: 'shield_with_heart', subtitle: 'Cổng điều phối Manager', section: 'QUẢN LÝ & ĐIỀU PHỐI',
    user: ['M', 'Lê Thị Hương', 'Manager · Duyệt & Phân công'],
    nav: (s) => [
      ['/manager', 'dashboard', 'Trang chính Manager'],
      ['/manager/approvals', 'how_to_reg', 'Phê duyệt hồ sơ', s.applications.length, 'orange'],
      ['/manager/assignments', 'assignment_ind', 'Phân công công việc'],
      ['/manager/devices', 'devices', 'Quản lý thiết bị'],
      ['/manager/thresholds', 'monitor_heart', 'Ngưỡng sức khỏe'],
      ['/manager/watch-sync', 'watch', 'Đồng bộ Smartwatch'],
      ['/manager/profiles', 'folder_shared', 'Hồ sơ chung', 146, 'teal'],
      ['/manager/feedback', 'reviews', 'Feedback Caregiver', s.careFb.filter((f) => !f.done).length, 'orange'],
    ],
    search: {
      '': 'Tìm thống kê hồ sơ, ca trực, phản hồi...',
      approvals: 'Tìm ứng viên Staff, Caregiver hoặc Gia đình...',
      assignments: 'Tìm ca trực Camera, Staff, Caregiver...',
      devices: 'Tìm mã Serial Camera, phòng lắp đặt, trạng thái...',
      thresholds: 'Tìm hồ sơ người cao tuổi, ngưỡng nhịp tim, SpO2...',
      'watch-sync': 'Tìm bản ghi nhịp tim, SpO2, cảnh báo...',
      profiles: 'Tìm hồ sơ Gia đình, Staff hoặc Caregiver...',
      feedback: 'Tìm phản hồi theo tên Caregiver hoặc Family...',
    },
  },
  admin: {
    logo: 'shield_with_heart', subtitle: 'Quản trị hệ thống Admin', section: 'HỆ THỐNG & BẢO TRÌ',
    user: ['A', 'Trần Quốc Việt', 'Admin · Quản trị Web & Server'],
    nav: (s) => [
      ['/admin', 'admin_panel_settings', 'Trang chính Admin'],
      ['/admin/accounts', 'manage_accounts', 'Quản lý tài khoản', 213 + s.accounts.length, 'teal'],
      ['/admin/maintenance', 'dns', 'Bảo trì Server & API'],
      ['/admin/feedback', 'reviews', 'Feedback về AI', 10 + s.aiFb.filter((f) => !f.done).length, 'orange'],
      ['/admin/settings', 'settings', 'Cài đặt Web'],
    ],
    search: {
      '': 'Tìm thống kê tài khoản, API, phản hồi AI...',
      accounts: 'Tìm email tài khoản, vai trò phân quyền...',
      maintenance: 'Tìm dịch vụ Server, endpoint AI, nhật ký...',
      feedback: 'Tìm phản hồi về Đồng hồ AI, Camera AI...',
      settings: 'Tìm cài đặt Web, ngưỡng AI, bảo mật...',
    },
  },
};

export default function Layout({ role }) {
  const store = useStore();
  const { pathname } = useLocation();
  const c = config[role];
  const page = pathname.split('/')[2] || '';

  useEffect(() => { store.setSearch(''); store.setModal(null); }, [pathname]);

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
            <div className="shift"><b>Ca tối · 18:00 – 22:00</b><span>Cụm A (CAM-001 → 040)</span></div>
          )}
          {role === 'admin' && page === 'feedback' && (
            <Link to="/staff" className="nav-item"><Icon name="videocam" size={19} />Trạm trực Staff</Link>
          )}
          <Link to="/" className="nav-item"><Icon name="logout" size={19} />Đăng xuất</Link>
        </div>
      </aside>

      <div className="main">
        <header className="topbar">
          <label className="search">
            <Icon name="search" />
            <input value={store.search} onChange={(e) => store.setSearch(e.target.value)} placeholder={c.search[page] || c.search['']} />
          </label>
          <div className="top-right">
            {role === 'staff' && <span className="live"><Icon name="sensors" size={15} />Camera & Đồng hồ AI đang trực</span>}
            <div className="user">
              <span className="avatar teal">{c.user[0]}</span>
              <div><b>{c.user[1]}</b><small>{c.user[2]}</small></div>
            </div>
          </div>
        </header>
        <main className="content"><Outlet /></main>
      </div>

      {store.modal && (
        <div className="overlay" onClick={() => store.setModal(null)}>
          <div className="modal" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <h3>{store.modal.title}</h3>
            {store.modal.rows?.map(([k, v]) => <div className="kv" key={k}><span>{k}</span><b>{v}</b></div>)}
            {store.modal.content}
            <Button variant="outline" className="block" onClick={() => store.setModal(null)}>Đóng</Button>
          </div>
        </div>
      )}
      {store.toast && <div className="toast" role="status">{store.toast}</div>}
    </div>
  );
}
