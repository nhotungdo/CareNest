import { useEffect, useRef, useState } from 'react';
import { Navigate, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Badge, Button, Icon } from './ui.jsx';
import { useStore } from '../store.jsx';

const roleToPath = { ADMIN: 'admin', MANAGER: 'manager', STAFF: 'staff' };

const shiftLabel = {
  MORNING: 'Ca trực sáng · 06:00 – 14:00',
  AFTERNOON: 'Ca trực chiều · 14:00 – 22:00',
  NIGHT: 'Ca trực tối · 22:00 – 06:00',
};

const config = {
  staff: {
    expectedRole: 'STAFF',
    logo: 'shield_with_heart',
    subtitle: 'Trạm trực Camera Staff',
    section: 'TRỰC CA GIÁM SÁT',
    roleTitle: 'Staff · Trực Camera',
    defaultUser: ['S', 'Nguyễn Minh Tuấn', 'staff.cam1@eldercare.vn'],
    nav: (s) => [
      ['/staff', 'notifications_active', 'Cảnh báo Camera & AI', s.alerts.filter((a) => a.primary || a.sos).length, 'red'],
      ['/staff/families', 'groups', 'Gia đình đang theo dõi', 124, 'teal'],
    ],
    search: {
      '': 'Tìm tên người cao tuổi, mã Camera, SĐT người thân...',
      families: 'Tìm hộ gia đình, tên bác, địa chỉ hoặc mã Camera...',
    },
  },
  manager: {
    expectedRole: 'MANAGER',
    logo: 'shield_with_heart',
    subtitle: 'Cổng điều phối Manager',
    section: 'QUẢN LÝ & ĐIỀU PHỐI',
    roleTitle: 'Manager · Duyệt & Phân công',
    defaultUser: ['M', 'Lê Thị Hương', 'manager1@eldercare.vn'],
    nav: (s) => [
      ['/manager', 'dashboard', 'Trang chính Manager'],
      ['/manager/approvals', 'how_to_reg', 'Phê duyệt hồ sơ', s.applications.length, 'orange'],
      ['/manager/assignments', 'assignment_ind', 'Phân công công việc'],
      ['/manager/profiles', 'folder_shared', 'Hồ sơ chung', 146, 'teal'],
      ['/manager/feedback', 'reviews', 'Feedback Người chăm sóc', s.careFb.filter((f) => !f.done).length, 'orange'],
    ],
    search: {
      '': 'Tìm thống kê điều phối, hồ sơ, phản hồi...',
      approvals: 'Tìm ứng viên Staff, Người chăm sóc, hộ gia đình...',
      assignments: 'Tìm ca trực Camera, dịch vụ Người chăm sóc, nhân sự...',
      profiles: 'Tìm hồ sơ Gia đình, Staff hoặc Người chăm sóc...',
      feedback: 'Tìm phản hồi theo tên Người chăm sóc hoặc Family...',
    },
  },
  admin: {
    expectedRole: 'ADMIN',
    logo: 'shield_with_heart',
    subtitle: 'Quản trị hệ thống Admin',
    section: 'HỆ THỐNG & BẢO TRÌ',
    roleTitle: 'Admin · Quản trị Web & Server',
    defaultUser: ['A', 'Trần Quốc Việt', 'admin@eldercare.vn'],
    nav: (s) => [
      ['/admin', 'admin_panel_settings', 'Trang chính Admin'],
      ['/admin/accounts', 'manage_accounts', 'Quản lý tài khoản', s.accounts.length + 213, 'teal'],
      ['/admin/maintenance', 'dns', 'Bảo trì Server & API'],
      ['/admin/feedback', 'reviews', 'Feedback về AI', s.aiFb.filter((f) => !f.done).length, 'orange'],
      ['/admin/settings', 'settings', 'Cài đặt Web'],
    ],
    search: {
      '': 'Tìm thống kê hệ thống, API, phản hồi AI...',
      accounts: 'Tìm email tài khoản, vai trò phân quyền...',
      maintenance: 'Tìm dịch vụ Server, endpoint AI, nhật ký...',
      feedback: 'Tìm phản hồi về Đồng hồ AI, Camera AI...',
      settings: 'Tìm cài đặt Web, ngưỡng AI, bảo mật...',
    },
  },
};

export default function Layout({ role }) {
  const store = useStore();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);
  const menuRef = useRef(null);

  const c = config[role];
  const page = pathname.split('/')[2] || '';

  useEffect(() => {
    store.setSearch('');
    store.setModal(null);
    setMenuOpen(false);
  }, [pathname]);

  useEffect(() => {
    const onDocClick = (e) => {
      if (menuRef.current && !menuRef.current.contains(e.target)) {
        setMenuOpen(false);
      }
    };
    document.addEventListener('mousedown', onDocClick);
    return () => document.removeEventListener('mousedown', onDocClick);
  }, []);

  if (!store.session) {
    return <Navigate to="/" replace />;
  }

  if (store.session.role && store.session.role !== c.expectedRole) {
    const target = roleToPath[store.session.role] || '';
    return <Navigate to={`/${target}`} replace />;
  }

  const displayName = store.session?.fullName || c.defaultUser[1];
  const displayEmail = store.session?.email || store.session?.phone || c.defaultUser[2];
  const avatarLetter = (displayName || c.defaultUser[0]).trim().charAt(0).toUpperCase();

  const handleLogout = async () => {
    setMenuOpen(false);
    await store.signOut();
    navigate('/', { replace: true });
  };

  const openAccountDetails = () => {
    setMenuOpen(false);
    store.setModal({
      title: 'Thông tin tài khoản đang đăng nhập',
      rows: [
        ['Họ và tên', displayName],
        ['Vai trò hệ thống', c.roleTitle],
        ['Gmail / Định danh', displayEmail],
        ...(store.session?.phone ? [['Số điện thoại', store.session.phone]] : []),
        ...(store.session?.workShift ? [['Ca trực Camera', shiftLabel[store.session.workShift] || store.session.workShift]] : []),
        ['Chế độ phiên', store.session?.rememberMe ? 'Ghi nhớ đăng nhập (không tự đăng xuất)' : 'Idle 10 phút · Tối đa 30 phút'],
        ['Trạng thái', store.session?.status || 'ACTIVE'],
      ],
    });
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
              <b>{shiftLabel[store.session?.workShift] || 'Ca trực tối · 18:00 – 22:00'}</b>
              <span>Cụm Camera A · 40 gia đình</span>
            </div>
          )}
          <button
            type="button"
            className="nav-item"
            style={{ border: 0, background: 'none', width: '100%', textAlign: 'left' }}
            onClick={handleLogout}
          >
            <Icon name="logout" size={19} />
            <span className="nav-label">Đăng xuất</span>
          </button>
        </div>
      </aside>

      <div className="main">
        <header className="topbar">
          <label className="search">
            <Icon name="search" />
            <input
              value={store.search}
              onChange={(e) => store.setSearch(e.target.value)}
              placeholder={c.search[page] || c.search['']}
            />
          </label>
          <div className="top-right">
            {role === 'staff' && (
              <span className="live">
                <Icon name="sensors" size={15} />Camera & Đồng hồ AI trực tuyến
              </span>
            )}
            <div className="user-wrap" ref={menuRef}>
              <button
                type="button"
                className="user-btn"
                aria-expanded={menuOpen}
                aria-haspopup="menu"
                onClick={() => setMenuOpen((v) => !v)}
              >
                <span className="avatar teal">{avatarLetter}</span>
                <div>
                  <b>{displayName}</b>
                  <small>{c.roleTitle}</small>
                </div>
                <Icon name={menuOpen ? 'expand_less' : 'expand_more'} size={18} />
              </button>

              {menuOpen && (
                <div className="account-menu" role="menu">
                  <div className="account-menu-head">
                    <div className="row between">
                      <b>{displayName}</b>
                      <Badge tone="teal">{store.session?.role}</Badge>
                    </div>
                    <small>{displayEmail}</small>
                  </div>
                  <button type="button" className="account-menu-item" role="menuitem" onClick={openAccountDetails}>
                    <Icon name="badge" size={18} />Thông tin tài khoản
                  </button>
                  <button type="button" className="account-menu-item danger" role="menuitem" onClick={handleLogout}>
                    <Icon name="logout" size={18} />Đăng xuất khỏi hệ thống
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>
        <main className="content"><Outlet /></main>
      </div>

      {store.modal && (
        <div className="overlay" onClick={() => store.setModal(null)}>
          <div className={`modal ${store.modal.wide ? 'wide' : ''}`} role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <h3>{store.modal.title}</h3>
            {store.modal.rows?.map(([k, v]) => (
              <div className="kv" key={k}>
                <span>{k}</span>
                <b>{v}</b>
              </div>
            ))}
            {store.modal.content}
            {!store.modal.hideClose && (
              <Button variant="outline" className="block" onClick={() => store.setModal(null)}>
                Đóng
              </Button>
            )}
          </div>
        </div>
      )}
      {store.toast && <div className="toast" role="status">{store.toast}</div>}
    </div>
  );
}
