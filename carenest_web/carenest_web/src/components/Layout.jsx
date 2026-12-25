import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { Button, Icon } from './ui.jsx';
import { SHIFT_TYPES } from '../data/constants.js';
import { formatAttendanceTime } from '../services/attendanceService.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import { useStore } from '../store.jsx';
import { clearManagerSession } from '../managerApi.js';

const config = {
  staff: {
    logo: 'shield_with_heart',
    subtitle: 'Trạm trực Staff',
    section: 'TRỰC CA & CẢNH BÁO',
    user: ['S', 'Staff trực ca', 'Staff · Trực cảnh báo'],
    nav: (s) => {
      const activeIds = new Set(s.myAttendance?.activeShiftElderIds || []);
      const openScopedCount = s.alerts.filter(
        (a) => (a.status === 'NEW' || a.status === 'ACKNOWLEDGED') && activeIds.has(a.elderlyId)
      ).length;
      return [
        ['/staff', 'notifications_active', 'Cảnh báo & SOS', openScopedCount, 'red', true],
        ['/staff/voice-support', 'support_agent', 'Hỗ trợ giọng nói', (s.voiceSessions || []).filter((v) => v.sessionStatus === 'REQUESTED' || v.sessionStatus === 'CONNECTED').length, 'orange', true],
        ['/staff/briefing', 'groups', 'Họp ca & Bàn giao', 0, 'purple', true],
        ['/staff/families', 'family_restroom', 'Hộ được giao', getAssignedElderlyForStaff(s.currentStaff?.id, s.shifts, s.families, s.currentStaff?.assignedElderIds).length, 'teal', true],
      ];
    },
    search: {
      '': 'Tìm mã cảnh báo, người cao tuổi, nguồn cảnh báo, SĐT người thân...',
      briefing: 'Tìm người cao tuổi, người giao ca, nội dung biên bản họp ca...',
      'voice-support': 'Tìm người cao tuổi, lý do gọi hỗ trợ, nhân viên phụ trách...',
      alerts: 'Tìm trong chi tiết cảnh báo...',
      families: 'Tìm tên người cao tuổi, địa chỉ, SĐT...',
    },
  },
  manager: {
    logo: 'shield_with_heart',
    subtitle: 'Cổng điều phối Manager',
    section: 'QUẢN LÝ & ĐIỀU PHỐI',
    user: ['M', 'Manager điều phối', 'Manager · Duyệt & Phân công'],
    nav: (s) => [
      ['/manager', 'dashboard', 'Trang chính Manager', 0, '', true],
      ['/manager/elders', 'elderly', 'Quản lý hồ sơ người dùng', s.elders.length, 'teal', true],
      ['/manager/staffs', 'badge', 'Quản lý Staff', s.staffs.length, 'teal', false],
      ['/manager/shifts', 'calendar_month', 'Lịch ca trực', s.shifts.length, 'teal', true],
      ['/manager/templates', 'quiz', 'Mẫu câu hỏi xác minh', 0, 'teal', true],
      ['/manager/approvals', 'how_to_reg', 'Phê duyệt hồ sơ', s.caregivers.filter((c) => c.recruitmentStatus === 'PENDING').length, 'orange', true],
      ['/manager/service-catalog', 'medical_services', 'Quản lý dịch vụ', 0, '', true],
      ['/manager/devices', 'devices', 'Quản lý thiết bị', 0, '', true],
      ['/manager/device-condition', 'fact_check', 'Quản lý tình trạng thiết bị', 0, '', true],
      ['/manager/reports', 'assessment', 'Báo cáo vận hành', 0, '', true],
      ['/manager/revenue', 'payments', 'Quản lý doanh thu', 0, 'green', true],
      ['/manager/feedback', 'reviews', 'Feedback Caregiver', s.feedbacks.filter((f) => f.status === 'NEW').length, 'orange', true],
    ],
    search: {
      '': 'Tìm thống kê hồ sơ, ca trực, phản hồi...',
      elders: 'Tìm tên Người cao tuổi, SĐT tài khoản, SĐT khẩn cấp, địa chỉ...',
      staffs: 'Tìm tên Staff, mã STF, SĐT, khu vực giám sát...',
      shifts: 'Tìm nhân viên, người cao tuổi, khung giờ ca trực...',
      templates: 'Tìm tiêu đề, câu hỏi xác minh, loại tình huống...',
      approvals: 'Tìm ứng viên Caregiver theo tên, SĐT...',
      'service-catalog': 'Tìm theo tên dịch vụ...',
      devices: 'Tìm mã Serial Smartwatch, tên thiết bị, ID hoặc hồ sơ người dùng...',
      'device-condition': 'Tìm mã phiếu RMA, tên người cao tuổi, mã u001, Serial thiết bị...',
      thresholds: 'Tìm hồ sơ người cao tuổi, ngưỡng nhịp tim, SpO2...',
      vitals: 'Tìm lịch sử nhịp tim, SpO2, vượt ngưỡng...',
      reports: 'Tìm thống kê sự cố, dịch vụ, thiết bị...',
      revenue: 'Tìm mã giao dịch, nội dung, dòng tiền đi/đến, tên người cao tuổi...',
      feedback: 'Tìm phản hồi dịch vụ Caregiver...',
    },
  },
  admin: {
    logo: 'shield_with_heart',
    subtitle: 'Quản trị hệ thống Admin',
    section: 'HỆ THỐNG & BẢO TRÌ',
    user: ['A', 'Quản trị viên', 'Admin · Quản trị Web & Server'],
    nav: (s) => [
      ['/admin', 'admin_panel_settings', 'Trang chính Admin', 0, '', true],
      ['/admin/accounts', 'manage_accounts', 'Quản lý tài khoản', s.accounts.filter((a) => a.accountType === 'STAFF' || a.accountType === 'MANAGER').length || s.accounts.length, 'teal', true],
      ['/admin/roles', 'verified_user', 'Vai trò & Phân quyền', s.rolePermissions.length || 5, 'purple', true],
      ['/admin/packages', 'inventory_2', 'Cấu hình gói dịch vụ', 2, 'teal', true],
      ['/admin/api-keys', 'key', 'Quản lý API Key', 0, 'teal', true],
      ['/admin/audit-logs', 'history', 'Nhật ký hệ thống', 0, 'blue', true],
      ['/admin/maintenance', 'dns', 'Server & DB Backup', s.maintenances.length, 'green', true],
      ['/admin/device-requests', 'build_circle', 'Yêu cầu thiết bị', (s.deviceRequests || []).length, 'orange', true],
      ['/admin/feedback', 'reviews', 'Feedback User & AI', s.feedbacks.filter((f) => f.status === 'NEW').length, 'orange', true],
      ['/admin/settings', 'settings', 'Cài đặt Web & Updates', 0, '', true],
    ],
    search: {
      '': 'Tìm thống kê tài khoản, API, phản hồi AI...',
      accounts: 'Tìm SĐT tài khoản, họ tên, mã STF hoặc vai trò phân quyền...',
      roles: 'Tìm tên vai trò, quyền được cấp hoặc giới hạn phân quyền...',
      packages: 'Tìm tên gói dịch vụ, mã gói hoặc cấu hình QR...',
      devices: 'Tìm mã Serial Smartwatch, tên thiết bị, ID hoặc hồ sơ người dùng...',
      'api-keys': 'Tìm tên API Key, phạm vi, trạng thái...',
      'audit-logs': 'Tìm người thao tác, hành động, endpoint...',
      maintenance: 'Tìm dịch vụ Server, module AI, nhật ký bảo trì...',
      'device-requests': 'Tìm yêu cầu thiết bị theo tên, địa chỉ, SĐT, nội dung...',
      feedback: 'Tìm phản hồi về Đồng hồ AI, hệ thống...',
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

  const { setSearch, setModal, myPermissions, refreshMyPermissions } = store;

  useEffect(() => {
    setSearch('');
    setModal(null);
    refreshMyPermissions();
  }, [pathname, setSearch, setModal, refreshMyPermissions]);

  useEffect(() => {
    const onFocus = () => refreshMyPermissions();
    window.addEventListener('focus', onFocus);
    return () => window.removeEventListener('focus', onFocus);
  }, [refreshMyPermissions]);

  const activeStaff = role === 'staff' ? store.currentStaff : null;
  const activeShiftId = role === 'staff' ? store.myAttendance?.activeShiftId || null : null;
  const activeShift = activeStaff
    ? (activeShiftId
        ? store.shifts.find((sh) => sh.id === activeShiftId) || null
        : (!store.myAttendance
            ? store.shifts.find((sh) => sh.staffId === activeStaff.id && (sh.status === 'ACTIVE' || sh.status === 'SCHEDULED')) || null
            : null))
    : null;
  const shiftMeta = activeShift ? SHIFT_TYPES[activeShift.shiftType] : null;
  const fallbackShiftTime =
    !activeShift && store.myAttendance?.hasActiveShiftNow && store.myAttendance?.activeShiftStart
      ? `Ca đang trực · ${String(store.myAttendance.activeShiftStart).slice(0, 5)} – ${String(store.myAttendance.activeShiftEnd || '').slice(0, 5)}`
      : null;
  const activeAttendance = role === 'staff' ? store.myAttendance?.activeSession || null : null;
  const completedShiftAttendance =
    role === 'staff' && activeShiftId
      ? (store.myAttendance?.todayLogs || []).find(
          (l) => l.shiftId === activeShiftId && l.attendanceStatus === 'CHECKED_OUT'
        ) || null
      : null;
  const isNoShiftReadOnly = role === 'staff' && Boolean(store.myAttendance) && !store.myAttendance.hasActiveShiftNow;
  const noShiftUserKey = store.authSession?.userId || 'anon';
  const [dismissedNoShiftKey, setDismissedNoShiftKey] = useState(null);
  const noShiftDismissed = dismissedNoShiftKey === noShiftUserKey;

  const handleLogoutClick = async (e) => {
    e.preventDefault();
    await store.logout();
    clearManagerSession();
    navigate('/');
  };

  const userLetter = activeStaff ? activeStaff.letter : c.user[0];
  const userName = activeStaff
    ? activeStaff.fullName
    : (store.authSession?.phone ? `${c.user[1]} (${store.authSession.phone})` : c.user[1]);
  const userRoleLabel = activeStaff
    ? `${activeStaff.staffCode} · ${activeStaff.dutyStatus === 'ONLINE' ? 'Đang trực' : 'Nghỉ ca'}`
    : c.user[2];

  const sessionRole = String(store.authSession?.role || '').toLowerCase();
  const roleMismatch =
    Boolean(store.authSession) &&
    ((role === 'manager' && sessionRole !== 'manager' && sessionRole !== 'admin') ||
      (role === 'admin' && sessionRole !== 'admin'));

  const pageBlocked = (() => {
    if (role !== 'staff' && role !== 'manager') return false;
    if (sessionRole !== role) return false;
    if (!myPermissions || String(myPermissions.role || '').toLowerCase() !== role) return false;
    const catalog = myPermissions.pageCatalog || [];
    if (!catalog.length) return false;
    const allowedSet = new Set(myPermissions.allowedPermissions || []);
    let matched = catalog.find((p) => pathname === p.pagePath);
    if (!matched) {
      if (role === 'staff' && pathname.startsWith('/staff/alerts/')) {
        matched = catalog.find((p) => p.pagePath === '/staff');
      } else {
        matched = catalog
          .filter((p) => p.pagePath !== `/${role}` && pathname.startsWith(`${p.pagePath}/`))
          .sort((a, b) => b.pagePath.length - a.pagePath.length)[0];
      }
    }
    if (!matched) return false;
    return !allowedSet.has(matched.code);
  })();

  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-icon"><Icon name={c.logo} size={22} /></span>
          <div><strong>CareNest</strong><small>{c.subtitle}</small></div>
        </div>
        <div className="section">{c.section}</div>
        <nav>
          {c.nav(store).map(([to, icon, label, count, tone, exact]) => (
            <NavLink key={to} to={to} end={exact} className="nav-item">
              <Icon name={icon} size={19} />
              <span className="nav-label">{label}</span>
              {count > 0 && <span className={`count ${tone}`}>{count}</span>}
            </NavLink>
          ))}
        </nav>
        <div className="side-foot">
          {role === 'staff' && activeStaff && (
            <div className="shift">
              <b>
                {activeShift
                  ? `${shiftMeta?.label || activeShift.shiftType} · ${activeShift.shiftStart} – ${activeShift.shiftEnd}`
                  : (fallbackShiftTime || 'Chưa có ca đang trực')}
              </b>
              <span>{activeStaff.clusterName}</span>
              <div style={{ marginTop: 8, paddingTop: 8, borderTop: '1px solid rgba(15,23,42,.08)', display: 'grid', gap: 6 }}>
                {isNoShiftReadOnly ? (
                  <span style={{ fontSize: 12, fontWeight: 700, color: '#b45309' }}>
                    ○ Không có ca trực hôm nay (Chỉ xem)
                  </span>
                ) : (
                  <>
                    <span style={{ fontSize: 12, fontWeight: 700, color: activeAttendance ? '#15803d' : (completedShiftAttendance ? '#0f766e' : '#b45309') }}>
                      {activeAttendance
                        ? `● Đã Check-in lúc ${formatAttendanceTime(activeAttendance.checkInAt)}`
                        : (completedShiftAttendance
                            ? `✓ Đã Check-out lúc ${formatAttendanceTime(completedShiftAttendance.checkOutAt)}`
                            : '○ Chưa Check-in vào ca')}
                    </span>
                    {activeAttendance ? (
                      <Button
                        variant="outline"
                        icon="logout"
                        className="block"
                        disabled={store.attendanceBusy}
                        onClick={() => store.checkOutMyShift()}
                      >
                        {store.attendanceBusy ? 'Đang xử lý...' : 'Check-out kết ca'}
                      </Button>
                    ) : completedShiftAttendance ? null : (
                      <Button
                        variant="primary"
                        icon="login"
                        className="block"
                        disabled={store.attendanceBusy}
                        onClick={() => store.checkInMyShift({ shiftId: store.myAttendance?.activeShiftId || activeShift?.id || null })}
                      >
                        {store.attendanceBusy ? 'Đang xử lý...' : 'Check-in vào ca'}
                      </Button>
                    )}
                  </>
                )}
              </div>
            </div>
          )}
          <a href="/" className="nav-item" onClick={handleLogoutClick}>
            <Icon name="logout" size={19} />Đăng xuất
          </a>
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
                <span className="pulse-dot" />
                <Icon name="sensors" size={15} />
                {store.liveConnected ? 'Live Stream đang trực' : 'Mất kết nối'}
              </span>
            )}
            <div className="user">
              <span className={`avatar ${activeStaff?.tone || 'teal'}`}>{userLetter}</span>
              <div><b>{userName}</b><small>{userRoleLabel}</small></div>
            </div>
          </div>
        </header>
        <main className="content">
          {roleMismatch && (
            <div className="alert-banner danger" style={{ marginBottom: 16, justifyContent: 'space-between' }}>
              <span className="row tight">
                <Icon name="lock" size={18} />
                {`Phiên hiện tại đang đăng nhập bằng vai trò ${sessionRole.toUpperCase()} (${store.authSession?.phone || ''}), không có quyền truy cập trang ${role.toUpperCase()}. Vui lòng đăng nhập lại bằng tài khoản phù hợp.`}
              </span>
              <Link to={`/?role=${role}`} className="btn outline" onClick={() => store.logout()}>
                Đăng nhập lại ({role.toUpperCase()})
              </Link>
            </div>
          )}
          {isNoShiftReadOnly && (
            <div className="alert-banner warning" role="status" style={{ marginBottom: 16 }}>
              <span className="row tight">
                <Icon name="visibility" size={18} />
                Chế độ chỉ xem: Bạn không được giao ca trực trong hôm nay / khung giờ hiện tại nên không thể thao tác xử lý sự cố.
              </span>
            </div>
          )}
          {store.error && (
            <div className="form-msg" role="alert" style={{ marginBottom: 16 }}>
              Lỗi kết nối Backend: {store.error}
            </div>
          )}
          <div className="content-guard">
            <div
              className={`content-guard-body${pageBlocked ? ' is-blocked' : ''}`}
              aria-hidden={pageBlocked ? 'true' : undefined}
              inert={pageBlocked ? 'true' : undefined}
            >
              <Outlet />
            </div>
            {pageBlocked && (
              <div className="permission-lock-overlay" role="alert" aria-live="polite">
                <div className="permission-lock-card">
                  <span className="permission-lock-icon">
                    <Icon name="lock" size={28} />
                  </span>
                  <h2>Bạn chưa có quyền để truy cập</h2>
                  <p>Admin đã tạm tắt quyền truy cập trang này cho vai trò của bạn.</p>
                </div>
              </div>
            )}
          </div>
        </main>
      </div>

      {store.modal && (
        <div className="overlay" onClick={() => store.setModal(null)}>
          <div className={store.modal.className ? `modal ${store.modal.className}` : 'modal'} role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <h3>{store.modal.title}</h3>
            {store.modal.rows?.map(([k, v]) => <div className="kv" key={k}><span>{k}</span><b>{v || '—'}</b></div>)}
            {store.modal.content}
            {!store.modal.hideFooter && (
              <Button variant="outline" className="block" onClick={() => store.setModal(null)}>Đóng</Button>
            )}
          </div>
        </div>
      )}
      {isNoShiftReadOnly && !noShiftDismissed && (() => {
        const nextStart = store.myAttendance?.nextShiftStart ? String(store.myAttendance.nextShiftStart).slice(0, 5) : null;
        const nextEnd = store.myAttendance?.nextShiftEnd ? String(store.myAttendance.nextShiftEnd).slice(0, 5) : null;
        const nextDate = store.myAttendance?.nextShiftDate || null;
        const nextShiftLabel = { MORNING: 'Ca sáng', AFTERNOON: 'Ca chiều', NIGHT: 'Ca đêm' }[store.myAttendance?.nextWorkShift] || 'Ca trực';
        const hasUpcoming = Boolean(nextStart && nextEnd);
        return (
          <div className="overlay" onClick={() => setDismissedNoShiftKey(noShiftUserKey)}>
            <div className="modal" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
              <h3>{hasUpcoming ? 'Chưa đến giờ vào ca trực' : 'Không được giao ca trực trong hôm nay'}</h3>
              <p className="muted" style={{ margin: '10px 0 16px', lineHeight: 1.55 }}>
                {hasUpcoming ? (
                  <>
                    Ca trực sắp tới của bạn: <b>{nextShiftLabel} ({nextStart} – {nextEnd})</b>
                    {nextDate ? ` ngày ${nextDate}` : ''}. Bạn có thể vào ca sớm trước 15 phút.
                    Hiện tại tài khoản đang ở <b>chế độ chỉ xem</b>.
                  </>
                ) : (
                  <>
                    Hiện tại bạn không có ca trực được Manager phân công trong khung giờ làm việc này.
                    Tài khoản đang ở <b>chế độ chỉ xem</b> và không thể thao tác xử lý cảnh báo, hỗ trợ giọng nói hay bàn giao ca.
                  </>
                )}
              </p>
              <Button variant="primary" className="block" onClick={() => setDismissedNoShiftKey(noShiftUserKey)}>
                Đã hiểu (Chỉ xem)
              </Button>
            </div>
          </div>
        );
      })()}
      {store.toast && <div className="toast" role="status">{store.toast}</div>}
    </div>
  );
}
