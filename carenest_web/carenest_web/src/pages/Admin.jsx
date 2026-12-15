import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Badge, Button, GoogleMapLink, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import { apiRequest } from '../services/apiClient.js';
import { SHIFT_TYPES } from '../data/constants.js';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

const PHONE_REGEX = /^0\d{9}$/;
const VIETNAMESE_NAME_REGEX = /^[\p{L}]+(?:\s+[\p{L}]+)*$/u;

const roleLabel = {
  ADMIN: 'Admin',
  MANAGER: 'Manager điều phối',
  STAFF: 'Staff trực camera',
  CAREGIVER: 'Người chăm sóc',
  FAMILY_MEMBER: 'Người giám hộ',
};

const roleTone = {
  ADMIN: 'purple',
  MANAGER: 'teal',
  STAFF: 'blue',
  CAREGIVER: 'green',
  FAMILY_MEMBER: 'orange',
};

const moduleLabel = {
  WEB_PORTAL: 'Web Portal & Gateway',
  STREAM_SERVER: 'Camera AI Stream Server',
  AI_ENGINE: 'AI Companion & Voice Engine',
  DATABASE: 'MySQL Database',
};

const maintenanceTone = {
  COMPLETED: 'green',
  IN_PROGRESS: 'orange',
  SCHEDULED: 'blue',
};

function formatDateTime(iso) {
  if (!iso) return 'Vừa thực hiện';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' });
}

function StaffManagerAccountModal({ existing, onSave }) {
  const isEditing = Boolean(existing);
  const currentRole = existing ? (existing.role || existing.accountType) : 'STAFF';
  const isStaffOrManager = currentRole === 'STAFF' || currentRole === 'MANAGER';

  const [selectedRole, setSelectedRole] = useState(currentRole);
  const [fullName, setFullName] = useState(existing?.fullName || '');
  const [phone, setPhone] = useState(existing?.phone || existing?.identifier || '');
  const [password, setPassword] = useState('');
  const [status, setStatus] = useState(
    existing?.locked || existing?.status === 'LOCKED' || existing?.status === 'INACTIVE' ? 'LOCKED' : 'ACTIVE'
  );
  const [staffCode, setStaffCode] = useState(existing?.staffCode || '');
  const [backupPhone, setBackupPhone] = useState(existing?.backupPhone || '');
  const [workShift, setWorkShift] = useState(existing?.workShift || 'MORNING');
  const [monitoringZone, setMonitoringZone] = useState(existing?.monitoringZone || 'Cụm Camera AI Trung tâm');
  const [emergencySkills, setEmergencySkills] = useState(
    existing?.emergencySkills || 'Giám sát Camera AI, Xử lý SOS, Điều phối 115'
  );
  const [maxConcurrentElders, setMaxConcurrentElders] = useState(existing?.maxConcurrentElders || 10);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const handleRoleSwitch = (nextRole) => {
    setSelectedRole(nextRole);
    setError('');
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    const cleanName = fullName.trim().replace(/\s+/g, ' ');
    const cleanPhone = phone.replace(/\s+/g, '').trim();
    const cleanBackup = backupPhone.replace(/\s+/g, '').trim();

    if (!cleanName) return setError('Vui lòng nhập họ và tên.');
    if (cleanName.length < 2 || !VIETNAMESE_NAME_REGEX.test(cleanName)) {
      return setError('Họ và tên chỉ được chứa chữ cái tiếng Việt và khoảng trắng, không chứa số hoặc ký tự đặc biệt.');
    }
    if (!PHONE_REGEX.test(cleanPhone)) {
      return setError('Số điện thoại phải bắt đầu bằng số 0 và gồm đúng 10 chữ số.');
    }
    if (cleanBackup && !PHONE_REGEX.test(cleanBackup)) {
      return setError('Số điện thoại dự phòng phải bắt đầu bằng số 0 và gồm đúng 10 chữ số.');
    }
    if (cleanBackup && cleanBackup === cleanPhone) {
      return setError('Số điện thoại dự phòng phải khác số điện thoại đăng nhập chính.');
    }
    if (!isEditing && password.trim().length < 8) {
      return setError('Mật khẩu khởi tạo phải có ít nhất 8 ký tự.');
    }
    if (isEditing && password.trim() && password.trim().length < 8) {
      return setError('Mật khẩu đặt lại (nếu nhập) phải có ít nhất 8 ký tự.');
    }

    setBusy(true);
    try {
      await onSave({
        isEditing,
        currentRole,
        id: existing?.id,
        payload: isEditing
          ? {
              fullName: cleanName,
              phone: cleanPhone,
              newRole: isStaffOrManager ? selectedRole : undefined,
              password: password.trim() || undefined,
              status,
              workShift: selectedRole === 'STAFF' ? workShift : undefined,
              staffCode: selectedRole === 'STAFF' ? (staffCode.trim() || undefined) : undefined,
              backupPhone: selectedRole === 'STAFF' ? cleanBackup : undefined,
              monitoringZone: selectedRole === 'STAFF' ? monitoringZone.trim() : undefined,
              emergencySkills: selectedRole === 'STAFF' ? emergencySkills.trim() : undefined,
              maxConcurrentElders: selectedRole === 'STAFF' ? Number(maxConcurrentElders) || 10 : undefined,
            }
          : {
              role: selectedRole,
              fullName: cleanName,
              phone: cleanPhone,
              password: password.trim(),
              workShift: selectedRole === 'STAFF' ? workShift : undefined,
              staffCode: selectedRole === 'STAFF' ? (staffCode.trim() || undefined) : undefined,
              backupPhone: selectedRole === 'STAFF' ? (cleanBackup || undefined) : undefined,
              monitoringZone: selectedRole === 'STAFF' ? monitoringZone.trim() : undefined,
              emergencySkills: selectedRole === 'STAFF' ? emergencySkills.trim() : undefined,
              maxConcurrentElders: selectedRole === 'STAFF' ? Number(maxConcurrentElders) || 10 : undefined,
            },
      });
    } catch (err) {
      setError(err?.message || 'Không thể lưu thông tin tài khoản.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      {error && <div className="alert-banner danger" role="alert"><Icon name="error" size={18} />{error}</div>}

      {(!isEditing || isStaffOrManager) && (
        <div>
          <span className="field-label">
            {isEditing ? '1. Vai trò tài khoản (chuyển đổi qua lại Staff ↔ Manager)' : '1. Chọn vai trò cần cấp tài khoản'}
          </span>
          <div className="segment role" style={{ marginTop: 6 }}>
            <button
              type="button"
              className={selectedRole === 'STAFF' ? 'on' : ''}
              onClick={() => handleRoleSwitch('STAFF')}
            >
              <Icon name="videocam" size={17} />
              Staff trực camera
            </button>
            <button
              type="button"
              className={selectedRole === 'MANAGER' ? 'on' : ''}
              onClick={() => handleRoleSwitch('MANAGER')}
            >
              <Icon name="badge" size={17} />
              Manager điều phối
            </button>
          </div>
          {isEditing && selectedRole !== currentRole && (
            <div className="alert-banner warn" style={{ marginTop: 8 }}>
              <Icon name="swap_horiz" size={18} />
              <span>
                Tài khoản sẽ được chuyển từ <b>{roleLabel[currentRole]}</b> sang <b>{roleLabel[selectedRole]}</b> và hưởng bộ quyền của vai trò mới.
              </span>
            </div>
          )}
        </div>
      )}

      <div className="section-divider">2. Thông tin tài khoản & trạng thái khóa</div>
      <div className="grid-2">
        <label>
          Họ và tên *
          <input
            required
            maxLength={120}
            placeholder={selectedRole === 'MANAGER' ? 'VD: Lê Thu Quản Lý' : 'VD: Trần Minh Trực'}
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
          />
        </label>
        <label>
          Số điện thoại đăng nhập (10 số) *
          <input
            required
            maxLength={10}
            placeholder="VD: 0903112233"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
          />
        </label>
        <label>
          {isEditing ? 'Đặt lại mật khẩu mới (tùy chọn)' : 'Mật khẩu khởi tạo (≥ 8 ký tự) *'}
          <input
            type="password"
            required={!isEditing}
            placeholder={isEditing ? 'Để trống nếu giữ mật khẩu hiện tại' : 'Nhập tối thiểu 8 ký tự'}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
          />
        </label>
        {isEditing ? (
          <label>
            Trạng thái tài khoản
            <select value={status} onChange={(e) => setStatus(e.target.value)}>
              <option value="ACTIVE">Hoạt động (Cho phép đăng nhập)</option>
              <option value="LOCKED">Tạm khóa (Chặn đăng nhập)</option>
            </select>
          </label>
        ) : (
          <label>
            Trạng thái mặc định
            <input value="ACTIVE · Kích hoạt ngay sau khi tạo" readOnly />
          </label>
        )}
      </div>

      {selectedRole === 'STAFF' && (
        <>
          <div className="section-divider">3. Thông tin ca trực & địa bàn Monitoring Staff</div>
          <div className="grid-2">
            <label>
              Mã nhân viên trực
              <input
                placeholder="Để trống tự sinh (VD: STF-A1B2)"
                value={staffCode}
                onChange={(e) => setStaffCode(e.target.value)}
              />
            </label>
            <label>
              Ca trực mặc định *
              <select value={workShift} onChange={(e) => setWorkShift(e.target.value)}>
                {Object.values(SHIFT_TYPES).map((sh) => (
                  <option key={sh.code} value={sh.code}>
                    {sh.label} ({sh.start} – {sh.end})
                  </option>
                ))}
              </select>
            </label>
            <label>
              Cụm Camera / Địa bàn phụ trách
              <input
                value={monitoringZone}
                onChange={(e) => setMonitoringZone(e.target.value)}
                placeholder="VD: Cụm Camera AI Trung tâm"
              />
            </label>
            <label>
              SĐT dự phòng bàn giao ca (10 số)
              <input
                maxLength={10}
                value={backupPhone}
                onChange={(e) => setBackupPhone(e.target.value)}
                placeholder="Tùy chọn, khác SĐT chính"
              />
            </label>
            <label>
              Kỹ năng ứng biến khẩn cấp
              <input
                value={emergencySkills}
                onChange={(e) => setEmergencySkills(e.target.value)}
              />
            </label>
            <label>
              Hạn mức hộ giám sát tối đa / ca (1–50)
              <input
                type="number"
                min={1}
                max={50}
                value={maxConcurrentElders}
                onChange={(e) => setMaxConcurrentElders(e.target.value)}
              />
            </label>
          </div>
        </>
      )}

      <Button type="submit" variant="primary" icon="save" className="block big" disabled={busy}>
        {busy ? 'Đang lưu lên MySQL...' : isEditing ? 'Lưu thay đổi tài khoản' : `Tạo tài khoản ${roleLabel[selectedRole]}`}
      </Button>
    </form>
  );
}

function EditRolePermissionModal({ roleItem, onSave }) {
  const pageCatalog = roleItem.pageCatalog || [];
  const [displayName, setDisplayName] = useState(roleItem.displayName || '');
  const [summary, setSummary] = useState(roleItem.summary || '');
  const [allowed, setAllowed] = useState(() =>
    (roleItem.allowedPermissions || []).filter((code) => pageCatalog.some((p) => p.code === code))
  );
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const toggleAllowed = (code) => {
    setAllowed((prev) => (prev.includes(code) ? prev.filter((p) => p !== code) : [...prev, code]));
  };

  const enableAll = () => {
    setAllowed(pageCatalog.map((p) => p.code));
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!displayName.trim()) return setError('Vui lòng nhập tên hiển thị vai trò.');
    if (!summary.trim()) return setError('Vui lòng nhập mô tả phạm vi vai trò.');
    setBusy(true);
    try {
      await onSave(roleItem.role, {
        displayName: displayName.trim(),
        portal: roleItem.portal || 'Web Portal',
        summary: summary.trim(),
        allowedPermissions: allowed,
        restrictedPermissions: roleItem.restrictedPermissions || [],
      });
    } catch (err) {
      setError(err?.message || 'Không thể lưu phân quyền vai trò.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      {error && <div className="alert-banner danger" role="alert"><Icon name="error" size={18} />{error}</div>}
      <div className="grid-2">
        <label>
          Mã vai trò hệ thống
          <input value={roleItem.role} readOnly />
        </label>
        <label>
          Cổng ứng dụng áp dụng
          <input value={roleItem.portal} readOnly />
        </label>
      </div>
      <label>
        Tên hiển thị vai trò *
        <input required maxLength={120} value={displayName} onChange={(e) => setDisplayName(e.target.value)} />
      </label>
      <label>
        Mô tả nhiệm vụ & phạm vi dữ liệu *
        <textarea rows={2} required maxLength={1000} value={summary} onChange={(e) => setSummary(e.target.value)} />
      </label>

      <div className="row between" style={{ paddingTop: 4 }}>
        <span className="section-divider" style={{ borderTop: 0, paddingTop: 0 }}>
          Phân quyền theo từng trang của {roleItem.role} ({allowed.length}/{pageCatalog.length} trang đang bật)
        </span>
        <button type="button" className="link" onClick={enableAll}>
          Bật tất cả quyền gốc
        </button>
      </div>
      <div className="alert-banner warn">
        <Icon name="info" size={18} />
        <span>
          Mỗi quyền gắn cố định với 1 trang (không thể thêm quyền mới). Khi tắt quyền của trang nào và lưu, trang đó vẫn hiển thị trên thanh bên của {roleItem.role} nhưng sẽ bị phủ lớp khóa <b>&quot;Bạn chưa có quyền để truy cập&quot;</b>.
        </span>
      </div>
      <div className="perm-box">
        {pageCatalog.map((perm) => {
          const checked = allowed.includes(perm.code);
          return (
            <label key={perm.code} className={`perm-check ${checked ? 'on' : ''}`}>
              <input type="checkbox" checked={checked} onChange={() => toggleAllowed(perm.code)} />
              <div className="grow">
                <div className="row between wrap">
                  <b>{perm.pageTitle}</b>
                  <span className="mini-chip">{perm.pagePath}</span>
                </div>
                <small>{perm.description}</small>
              </div>
              <Badge tone={checked ? 'green' : 'red'}>{checked ? 'Đang bật' : 'Đã tắt'}</Badge>
            </label>
          );
        })}
      </div>

      <Button type="submit" variant="primary" icon="save" className="block big" disabled={busy}>
        {busy ? 'Đang lưu lên MySQL...' : `Lưu phân quyền vai trò ${roleItem.role}`}
      </Button>
    </form>
  );
}

export function AdminHome() {
  const { accounts, rolePermissions, feedbacks, deviceRequests, maintenances } = useStore();
  const countBy = (type) => accounts.filter((a) => (a.role || a.accountType) === type).length;
  const staffManagerTotal = countBy('MANAGER') + countBy('STAFF');
  const newFb = feedbacks.filter((f) => f.status === 'NEW').length;
  const pendingDeviceReq = (deviceRequests || []).length;
  const latestMaint = maintenances[0];

  return (
    <Overview
      tag="Tổng quan quản trị Admin"
      tagTone="purple"
      title="Quản trị Tài khoản Staff/Manager, Phân quyền & Hạ tầng"
      text="Admin quản lý thông tin tài khoản, khóa/mở khóa và chuyển đổi vai trò qua lại giữa Staff ↔ Manager, cấu hình phân quyền động theo trang cho Staff và Manager, quản lý API Key, theo dõi Audit Log, bảo trì Server/AI và tiếp nhận yêu cầu thiết bị trực tiếp trên MySQL."
      side={['Nhân sự Web vận hành', `${staffManagerTotal} tài khoản`, `${countBy('MANAGER')} Manager · ${countBy('STAFF')} Staff`, 'ok-text']}
      stats={[
        ['Staff & Manager', staffManagerTotal, `${countBy('MANAGER')} Manager · ${countBy('STAFF')} Staff`, 'manage_accounts', 'teal', '', 'ok-text'],
        ['Vai trò & Phân quyền', rolePermissions.filter((r) => r.editable).length || 2, 'Staff & Manager · Gắn theo trang', 'verified_user', 'purple', '', 'ok-text'],
        ['Yêu cầu thiết bị', pendingDeviceReq, pendingDeviceReq > 0 ? `${pendingDeviceReq} yêu cầu cần xử lý` : 'Chưa có yêu cầu mới', 'build_circle', 'orange', pendingDeviceReq > 0 ? 'warn-text' : 'ok-text'],
        ['Feedback AI & System', feedbacks.length, `${newFb} phản hồi chờ ghi nhận`, 'reviews', 'green', newFb > 0 ? 'warn-text' : 'ok-text'],
      ]}
      panels={[
        {
          title: 'Quản lý Staff & Manager',
          icon: 'manage_accounts',
          badge: `${staffManagerTotal} nhân sự`,
          tone: 'teal',
          to: '/admin/accounts',
          link: 'Mở Quản lý tài khoản',
          rows: [
            ['Manager điều phối', `${countBy('MANAGER')} tài khoản`],
            ['Monitoring Staff trực camera', `${countBy('STAFF')} tài khoản`, 'ok-text'],
            ['Thao tác hỗ trợ', 'Đổi thông tin · Khóa TK · Staff ↔ Manager'],
          ],
        },
        {
          title: 'Vai trò & Phân quyền',
          icon: 'verified_user',
          badge: 'Phân quyền trang',
          tone: 'purple',
          to: '/admin/roles',
          link: 'Chỉnh sửa quyền Staff & Manager',
          rows: [
            ['Manager điều phối', 'Bật/tắt quyền từng trang Manager'],
            ['Staff trực camera', 'Bật/tắt quyền từng trang Staff'],
            ['User Mobile', 'Mặc định hệ thống (không chỉnh sửa)', 'ok-text'],
          ],
        },
        {
          title: 'Yêu cầu thiết bị & Hỗ trợ',
          icon: 'build_circle',
          badge: `${pendingDeviceReq} chờ`,
          tone: pendingDeviceReq > 0 ? 'orange' : 'green',
          to: '/admin/device-requests',
          link: 'Mở Yêu cầu thiết bị',
          rows: [
            ['Yêu cầu từ Người giám hộ', `${pendingDeviceReq} yêu cầu chờ xử lý`, pendingDeviceReq > 0 ? 'warn-text' : 'ok-text'],
            ['Hỗ trợ Google Map', 'Mở bản đồ trực tiếp địa chỉ lắp thiết bị'],
            ['Server & AI Engine', `${maintenances.length} log bảo trì`, 'ok-text'],
          ],
        },
      ]}
    />
  );
}

export function Accounts() {
  const {
    accounts,
    createAdminAccount,
    updateAdminAccount,
    toggleAccountStatus,
    loading,
    match,
    notify,
    setModal,
  } = useStore();
  const [tab, setTab] = useState('STAFF_MANAGER');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(8);
  const [busyKey, setBusyKey] = useState('');

  const getRole = (a) => a.role || a.accountType;
  const countBy = (type) => accounts.filter((a) => getRole(a) === type).length;
  const staffManagerCount = countBy('MANAGER') + countBy('STAFF');
  const lockedStaffManagerCount = accounts.filter(
    (a) => (getRole(a) === 'MANAGER' || getRole(a) === 'STAFF') && (a.locked || a.status === 'LOCKED')
  ).length;

  const list = accounts.filter((a) => {
    const r = getRole(a);
    const tabOk =
      tab === 'all'
        ? true
        : tab === 'STAFF_MANAGER'
          ? r === 'STAFF' || r === 'MANAGER'
          : r === tab;
    return tabOk && match(a.identifier, a.phone, a.fullName, r, a.staffCode, a.monitoringZone, roleLabel[r]);
  });

  const totalPages = Math.max(1, Math.ceil(list.length / pageSize));
  const safePage = Math.min(page, totalPages);
  const pagedList = list.slice((safePage - 1) * pageSize, safePage * pageSize);

  const openCreateModal = (initialRole = 'STAFF') => {
    setModal({
      title: 'Tạo tài khoản Staff / Manager mới',
      className: 'modal-wide',
      content: (
        <StaffManagerAccountModal
          existing={initialRole === 'MANAGER' ? null : undefined}
          key={`create-${initialRole}-${Date.now()}`}
          onSave={async ({ payload }) => {
            await createAdminAccount(payload);
            setModal(null);
          }}
        />
      ),
    });
  };

  const openEditModal = (acc) => {
    setModal({
      title: `Chỉnh sửa tài khoản: ${acc.fullName}`,
      className: 'modal-wide',
      content: (
        <StaffManagerAccountModal
          key={`${getRole(acc)}-${acc.id}`}
          existing={acc}
          onSave={async ({ currentRole, id, payload }) => {
            await updateAdminAccount(currentRole, id, payload);
            setModal(null);
          }}
        />
      ),
    });
  };

  const toggle = async (a) => {
    const key = `${getRole(a)}-${a.id}`;
    setBusyKey(key);
    try {
      await toggleAccountStatus(a);
    } catch (err) {
      notify(err.message || 'Không thể cập nhật trạng thái tài khoản.');
    } finally {
      setBusyKey('');
    }
  };

  return (
    <>
      <PageHead
        title="Quản lý Tài khoản Staff & Manager"
        sub="Thay đổi thông tin tài khoản, khóa/mở khóa và chuyển đổi vai trò qua lại giữa Staff ↔ Manager trực tiếp trên MySQL"
      >
        <div className="row wrap">
          <Link to="/admin/roles" className="btn outline lg">
            <Icon name="verified_user" size={16} />
            Vai trò & Phân quyền
          </Link>
          <Button variant="primary" icon="person_add" className="lg" onClick={() => openCreateModal('STAFF')}>
            Tạo tài khoản Staff / Manager
          </Button>
        </div>
      </PageHead>

      <div className="grid-4">
        <div className="card stat clickable" onClick={() => { setTab('STAFF_MANAGER'); setPage(1); }}>
          <div>
            <small>Tổng Staff & Manager</small>
            <strong>{staffManagerCount}</strong>
            <small className="ok-text">{staffManagerCount - lockedStaffManagerCount} tài khoản đang hoạt động</small>
          </div>
          <span className="square lg teal"><Icon name="manage_accounts" size={22} /></span>
        </div>
        <div className="card stat clickable" onClick={() => { setTab('MANAGER'); setPage(1); }}>
          <div>
            <small>Manager điều phối</small>
            <strong>{countBy('MANAGER')}</strong>
            <small>Điều hành hồ sơ, Staff & Thiết bị</small>
          </div>
          <span className="square lg purple"><Icon name="supervisor_account" size={22} /></span>
        </div>
        <div className="card stat clickable" onClick={() => { setTab('STAFF'); setPage(1); }}>
          <div>
            <small>Monitoring Staff</small>
            <strong>{countBy('STAFF')}</strong>
            <small>Trực Camera AI, xác minh SOS & 115</small>
          </div>
          <span className="square lg blue"><Icon name="videocam" size={22} /></span>
        </div>
        <div className="card stat clickable" onClick={() => { setTab('all'); setPage(1); }}>
          <div>
            <small>Toàn bộ tài khoản hệ thống</small>
            <strong>{accounts.length}</strong>
            <small>{countBy('FAMILY_MEMBER')} User · {countBy('CAREGIVER')} Người chăm sóc</small>
          </div>
          <span className="square lg green"><Icon name="groups" size={22} /></span>
        </div>
      </div>

      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="manage_accounts" size={20} />Danh sách tài khoản</h2>
          <Tabs
            value={tab}
            onChange={(next) => {
              setTab(next);
              setPage(1);
            }}
            items={[
              ['STAFF_MANAGER', `Staff & Manager (${staffManagerCount})`],
              ['MANAGER', `Manager (${countBy('MANAGER')})`],
              ['STAFF', `Staff (${countBy('STAFF')})`],
              ['all', `Tất cả (${accounts.length})`],
              ['FAMILY_MEMBER', `Người giám hộ (${countBy('FAMILY_MEMBER')})`],
              ['CAREGIVER', `Người chăm sóc (${countBy('CAREGIVER')})`],
            ]}
          />
        </div>
        <Table
          head={['Họ tên & Số điện thoại', 'Vai trò', 'Thông tin vận hành', 'Ngày tạo', 'Trạng thái', 'Thao tác']}
          empty={loading ? 'Đang tải danh sách tài khoản từ MySQL...' : 'Không tìm thấy tài khoản phù hợp.'}
        >
          {pagedList.map((a) => {
            const r = getRole(a);
            const key = `${r}-${a.id}`;
            const isLocked = a.locked || a.status === 'LOCKED' || a.status === 'INACTIVE';
            const isAdmin = r === 'ADMIN';
            const shiftMeta = a.workShift ? SHIFT_TYPES[a.workShift] : null;

            return (
              <tr key={key}>
                <td>
                  <b>
                    {a.fullName}
                    {a.staffCode ? <span className="muted-code"> ({a.staffCode})</span> : null}
                  </b>
                  <small>
                    SĐT: {a.phone || a.identifier}
                    {a.backupPhone ? ` · Dự phòng: ${a.backupPhone}` : ''}
                  </small>
                </td>
                <td>
                  <Badge tone={roleTone[r] || 'teal'}>{roleLabel[r] || r}</Badge>
                </td>
                <td style={{ maxWidth: 280 }}>
                  {r === 'STAFF' ? (
                    <div className="row tight wrap">
                      {shiftMeta && <Badge tone={shiftMeta.tone}>{shiftMeta.label}</Badge>}
                      <small>{a.monitoringZone || 'Cụm Camera AI Trung tâm'}</small>
                    </div>
                  ) : r === 'MANAGER' ? (
                    <small>Điều phối hồ sơ, Staff & Thiết bị (Cổng Web)</small>
                  ) : (
                    <small>{isAdmin ? 'Quản trị hệ thống Web' : 'Tài khoản ứng dụng Mobile'}</small>
                  )}
                </td>
                <td>{formatDateTime(a.createdAt)}</td>
                <td>
                  <Badge tone={isLocked ? 'red' : 'green'}>{isLocked ? 'Tạm khóa' : 'Hoạt động'}</Badge>
                </td>
                <td>
                  {isAdmin ? (
                    <small className="strong">Quản trị gốc</small>
                  ) : (
                    <div className="row tight right">
                      <Button
                        variant="outline"
                        icon="edit"
                        onClick={() => openEditModal(a)}
                      >
                        {r === 'STAFF' || r === 'MANAGER' ? 'Sửa & Đổi vai trò' : 'Chỉnh sửa'}
                      </Button>
                      <Button
                        variant={isLocked ? 'primary' : 'danger-soft'}
                        disabled={busyKey === key}
                        onClick={() => toggle(a)}
                      >
                        {busyKey === key ? 'Đang lưu...' : isLocked ? 'Mở khóa' : 'Tạm khóa'}
                      </Button>
                    </div>
                  )}
                </td>
              </tr>
            );
          })}
        </Table>
        <Pagination
          page={safePage}
          pageSize={pageSize}
          totalItems={list.length}
          onPageChange={setPage}
          onPageSizeChange={setPageSize}
          pageSizeOptions={[5, 8, 15, 30]}
          label="tài khoản"
        />
      </div>
    </>
  );
}

export function RolesPermissions() {
  const { rolePermissions, accounts, updateRolePermissionMatrix, match, setModal } = useStore();
  const [filter, setFilter] = useState('EDITABLE');

  const countAccounts = (roleCode) =>
    accounts.filter((a) => (a.role || a.accountType) === roleCode).length;

  const roles = (rolePermissions || []).filter((item) => {
    const isEditable = item.role === 'MANAGER' || item.role === 'STAFF';
    const tabOk = filter === 'all' ? true : isEditable;
    return tabOk && match(item.role, item.displayName, item.portal, item.summary, ...(item.allowedPermissions || []));
  });

  const openEditRole = (roleItem) => {
    setModal({
      title: `Phân quyền trang cho vai trò: ${roleItem.displayName}`,
      className: 'modal-wide',
      content: (
        <EditRolePermissionModal
          key={roleItem.role}
          roleItem={roleItem}
          onSave={async (code, payload) => {
            await updateRolePermissionMatrix(code, payload);
            setModal(null);
          }}
        />
      ),
    });
  };

  return (
    <>
      <PageHead
        title="Vai trò & Phân quyền Động"
        sub="Chỉ chỉnh sửa quyền của Staff và Manager (không sửa quyền User). Mỗi quyền gắn với 1 trang cố định; khi tắt quyền của trang nào, trang đó trên cổng Staff/Manager sẽ bị khóa bằng lớp phủ."
      >
        <div className="row wrap">
          <Tabs
            value={filter}
            onChange={setFilter}
            items={[
              ['EDITABLE', 'Staff & Manager (Chỉnh sửa quyền)'],
              ['all', `Tất cả vai trò (${rolePermissions.length})`],
            ]}
          />
          <Link to="/admin/accounts" className="btn primary lg">
            <Icon name="manage_accounts" size={16} />
            Quản lý tài khoản Staff / Manager
          </Link>
        </div>
      </PageHead>

      {!roles.length && (
        <div className="card empty">Đang tải cấu hình phân quyền từ Backend MySQL...</div>
      )}

      <div className="grid-2 start">
        {roles.map((r) => {
          const editable = r.role === 'MANAGER' || r.role === 'STAFF';
          const accCount = countAccounts(r.role);
          const pageCatalog = r.pageCatalog || [];
          const allowedSet = new Set(r.allowedPermissions || []);

          return (
            <section className="card role-card" key={r.role}>
              <div className="row between wrap">
                <div className="row tight">
                  <Badge tone={roleTone[r.role] || 'teal'}>{r.role}</Badge>
                  <Badge tone={r.portal === 'Web Portal' ? 'blue' : 'green'}>{r.portal}</Badge>
                  <Badge tone="gray">{accCount} tài khoản</Badge>
                </div>
                {editable ? (
                  <Button variant="primary" icon="tune" onClick={() => openEditRole(r)}>
                    Chỉnh sửa phân quyền
                  </Button>
                ) : (
                  <Badge tone="gray">Mặc định (Không chỉnh sửa)</Badge>
                )}
              </div>

              <div>
                <h2 style={{ fontSize: 17 }}>{r.displayName}</h2>
                <p className="muted" style={{ marginTop: 4 }}>{r.summary}</p>
              </div>

              {editable && pageCatalog.length > 0 ? (
                <div>
                  <small className="strong ok-text" style={{ marginBottom: 6 }}>
                    Quyền truy cập theo từng trang ({allowedSet.size}/{pageCatalog.length} trang đang bật)
                  </small>
                  <div className="stack" style={{ gap: 6 }}>
                    {pageCatalog.map((perm) => {
                      const active = allowedSet.has(perm.code);
                      return (
                        <div
                          key={perm.code}
                          className="line-item"
                          style={{
                            border: active ? '1px solid #99e0d3' : '1px solid #efb4ae',
                            background: active ? '#f0fdfa' : '#fff5f5',
                          }}
                        >
                          <div style={{ minWidth: 0 }}>
                            <b style={{ display: 'block', textAlign: 'left', color: 'var(--text)' }}>
                              {perm.pageTitle} <span className="muted-code">({perm.pagePath})</span>
                            </b>
                            <small>{perm.description}</small>
                          </div>
                          <Badge tone={active ? 'green' : 'red'}>
                            {active ? 'Được truy cập' : 'Đã khóa'}
                          </Badge>
                        </div>
                      );
                    })}
                  </div>
                </div>
              ) : (
                <div>
                  <small className="strong ok-text" style={{ marginBottom: 4 }}>
                    Quyền mặc định ({r.allowedPermissions?.length || 0})
                  </small>
                  <ul className="role-list">
                    {(r.allowedPermissions || []).map((perm) => (
                      <li key={perm}>{perm}</li>
                    ))}
                  </ul>
                </div>
              )}

              {(r.restrictedPermissions || []).length > 0 && (
                <div>
                  <small className="strong warn-text" style={{ marginBottom: 4 }}>
                    Giới hạn phạm vi & Bảo mật dữ liệu
                  </small>
                  <ul className="role-list restricted">
                    {r.restrictedPermissions.map((res) => (
                      <li key={res}>{res}</li>
                    ))}
                  </ul>
                </div>
              )}

              {r.updatedAt && (
                <small className="foot-note">Cập nhật gần nhất: {formatDateTime(r.updatedAt)}</small>
              )}
            </section>
          );
        })}
      </div>
    </>
  );
}

export function Maintenance() {
  const { maintenances, runMaintenance, notify, match } = useStore();
  const [busy, setBusy] = useState('');
  const [health, setHealth] = useState(null);
  const [healthLoading, setHealthLoading] = useState(true);
  const [backups, setBackups] = useState([]);
  const [backupsLoading, setBackupsLoading] = useState(true);
  const [backupName, setBackupName] = useState('');
  const [backupType, setBackupType] = useState('MANUAL');

  const loadHealthAndBackups = async (showSpinner = true) => {
    if (showSpinner) {
      setHealthLoading(true);
      setBackupsLoading(true);
    }
    try {
      const [h, b] = await Promise.all([
        apiRequest('/server-maintenances/health'),
        apiRequest('/server-maintenances/backups'),
      ]);
      setHealth(h);
      setBackups(Array.isArray(b) ? b : []);
    } catch (err) {
      notify(err?.message || 'Không thể tải trạng thái Server & Backup.');
    } finally {
      setHealthLoading(false);
      setBackupsLoading(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    Promise.all([
      apiRequest('/server-maintenances/health'),
      apiRequest('/server-maintenances/backups'),
    ])
      .then(([h, b]) => {
        if (cancelled) return;
        setHealth(h);
        setBackups(Array.isArray(b) ? b : []);
      })
      .catch((err) => {
        if (!cancelled) notify(err?.message || 'Không thể tải trạng thái Server & Backup.');
      })
      .finally(() => {
        if (!cancelled) {
          setHealthLoading(false);
          setBackupsLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [notify]);

  const trigger = async (serverModule, actionTitle, status = 'COMPLETED', technicalLog = '') => {
    const key = `${serverModule}-${actionTitle}`;
    setBusy(key);
    try {
      await runMaintenance({ serverModule, actionTitle, status, technicalLog });
      await loadHealthAndBackups();
    } catch (err) {
      notify(err.message || 'Không thể ghi nhận tác vụ bảo trì.');
    } finally {
      setBusy('');
    }
  };

  const handleCreateBackup = async (e) => {
    e.preventDefault();
    setBusy('CREATE_BACKUP');
    try {
      const created = await apiRequest('/server-maintenances/backups', {
        method: 'POST',
        body: { backupName: backupName.trim() || undefined, backupType },
      });
      setBackups((prev) => [created, ...prev]);
      setBackupName('');
      notify('Đã sao lưu CSDL MySQL thành công.');
      await loadHealthAndBackups();
    } catch (err) {
      notify(err?.message || 'Không thể tạo bản sao lưu CSDL.');
    } finally {
      setBusy('');
    }
  };

  const handleRestoreBackup = async (b) => {
    if (!window.confirm(`Xác nhận khôi phục & kiểm tra toàn vẹn từ bản sao lưu "${b.backupName}"?`)) {
      return;
    }
    setBusy(`RESTORE_${b.id}`);
    try {
      const updated = await apiRequest(`/server-maintenances/backups/${b.id}/restore`, {
        method: 'POST',
      });
      setBackups((prev) => prev.map((x) => (x.id === b.id ? updated : x)));
      notify(`Đã khôi phục thành công bản sao lưu ${b.backupName}.`);
      await loadHealthAndBackups();
    } catch (err) {
      notify(err?.message || 'Không thể khôi phục bản sao lưu.');
    } finally {
      setBusy('');
    }
  };

  const apis = [
    {
      module: 'STREAM_SERVER',
      name: 'Camera AI Stream Server',
      badge: 'Online',
      text: 'Luồng Camera gia đình & phát hiện té ngã',
      actions: [
        ['Khởi động lại Camera Node', 'COMPLETED', 'Restart stream node triggered from Admin portal'],
        ['Bảo trì định kỳ Camera', 'SCHEDULED', 'Scheduled maintenance window for Stream Server'],
      ],
    },
    {
      module: 'AI_ENGINE',
      name: 'AI Companion & Voice Engine',
      badge: 'Online',
      text: 'Gemini LLM + Google Cloud STT/TTS cho Smartwatch',
      actions: [
        ['Kiểm tra AI Voice Pipeline', 'COMPLETED', 'Verified Gemini + Speech endpoints latency'],
        ['Chế độ bảo trì AI', 'IN_PROGRESS', 'AI model maintenance flag toggled from Web Admin'],
      ],
    },
    {
      module: 'DATABASE',
      name: 'MySQL Database & Gateway',
      badge: health?.databaseConnected === false ? 'Degraded' : 'Ổn định',
      text: `Cơ sở dữ liệu elder_care_db (${health?.tableCount ?? '—'} bảng · ${health?.totalRows ?? '—'} bản ghi)`,
      actions: [['Kiểm tra toàn vẹn Schema', 'COMPLETED', 'Manual database integrity check logged']],
    },
  ];

  const logs = maintenances.filter((l) => match(l.serverModule, l.actionTitle, l.status, l.technicalLog));

  return (
    <>
      <PageHead
        title="Giám sát Trạng thái Server, Bảo trì & Sao lưu CSDL"
        sub="Theo dõi sức khỏe Server trực tiếp, thao tác bảo trì dịch vụ và sao lưu / khôi phục MySQL"
      >
        <div className="row wrap">
          <Button variant="outline" icon="refresh" onClick={loadHealthAndBackups} disabled={healthLoading}>
            Làm mới trạng thái
          </Button>
          <Button
            variant="primary"
            icon="build"
            className="lg"
            disabled={Boolean(busy)}
            onClick={() =>
              trigger('WEB_PORTAL', 'Kiểm tra toàn bộ hệ thống & API', 'COMPLETED', 'Full health check from Admin Portal')
            }
          >
            {busy ? 'Đang thực hiện...' : 'Kiểm tra Server & API'}
          </Button>
        </div>
      </PageHead>

      <div className="grid-4" style={{ marginBottom: 16 }}>
        <div className="card stat">
          <div>
            <small>Trạng thái tổng thể</small>
            <strong>{health?.overallStatus || (healthLoading ? '...' : 'HEALTHY')}</strong>
            <small className="ok-text">Uptime: {health ? `${health.uptimeSeconds}s` : '—'}</small>
          </div>
          <span className="square lg green"><Icon name="dns" size={22} /></span>
        </div>
        <div className="card stat">
          <div>
            <small>JVM Memory / Heap</small>
            <strong>{health ? `${health.heapUsedMb} / ${health.heapMaxMb} MB` : '—'}</strong>
            <small>{health ? `${health.heapUsagePercent}% sử dụng · ${health.availableProcessors} CPU` : '—'}</small>
          </div>
          <span className="square lg teal"><Icon name="memory" size={22} /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Ổ đĩa trống</small>
            <strong>{health ? `${health.diskFreeGb} / ${health.diskTotalGb} GB` : '—'}</strong>
            <small>CPU Load: {health ? `${health.systemCpuLoadPercent}%` : '—'}</small>
          </div>
          <span className="square lg purple"><Icon name="storage" size={22} /></span>
        </div>
        <div className="card stat">
          <div>
            <small>MySQL Database</small>
            <strong>{health?.databaseConnected ? `${health.databaseLatencyMs} ms` : '—'}</strong>
            <small className="ok-text">
              {health ? `${health.tableCount} bảng · ${health.totalRows} dòng` : 'Đang kiểm tra...'}
            </small>
          </div>
          <span className="square lg blue"><Icon name="database" size={22} /></span>
        </div>
      </div>

      <div className="grid-3">
        {apis.map((api) => (
          <section className="card api" key={api.module}>
            <div className="row between"><b>{api.name}</b><Badge tone={api.badge === 'Degraded' ? 'red' : 'green'}>{api.badge}</Badge></div>
            <p>{api.text}</p>
            <div className="card-actions">
              {api.actions.map(([title, st, logText], idx) => (
                <Button
                  key={title}
                  variant={api.actions.length === 1 ? 'primary' : idx === 1 ? 'warn' : 'soft'}
                  className={idx === 0 ? 'grow pill-btn' : 'pill-btn'}
                  disabled={Boolean(busy)}
                  onClick={() => trigger(api.module, title, st, logText)}
                >
                  {idx === 0 && api.actions.length > 1 ? 'Kiểm tra / Restart' : idx === 1 ? 'Bảo trì' : 'Kiểm tra Schema'}
                </Button>
              ))}
            </div>
          </section>
        ))}
      </div>

      <section className="card" style={{ marginTop: 16, marginBottom: 16 }}>
        <div className="card-head">
          <h2><Icon name="backup" size={20} />Sao lưu & Khôi phục CSDL (DB Backup / Restore)</h2>
        </div>
        <form className="row wrap" style={{ gap: 12, alignItems: 'flex-end', marginBottom: 14 }} onSubmit={handleCreateBackup}>
          <label style={{ flex: 2, minWidth: 220 }}>
            Tên bản sao lưu (tùy chọn)
            <input
              placeholder="VD: backup_truoc_nang_cap"
              value={backupName}
              onChange={(e) => setBackupName(e.target.value)}
            />
          </label>
          <label style={{ flex: 1, minWidth: 160 }}>
            Loại sao lưu
            <select value={backupType} onChange={(e) => setBackupType(e.target.value)}>
              <option value="MANUAL">Thủ công (MANUAL)</option>
              <option value="PRE_UPDATE">Trước cập nhật (PRE_UPDATE)</option>
              <option value="SCHEDULED">Định kỳ (SCHEDULED)</option>
            </select>
          </label>
          <Button variant="primary" icon="cloud_download" type="submit" disabled={Boolean(busy)}>
            {busy === 'CREATE_BACKUP' ? 'Đang sao lưu...' : 'Tạo bản sao lưu'}
          </Button>
        </form>
        <Table
          head={['Tên bản sao lưu', 'Loại', 'Quy mô & Checksum', 'Trạng thái', 'Thời gian', 'Thao tác']}
          empty={backupsLoading ? 'Đang tải danh sách sao lưu...' : 'Chưa có bản sao lưu nào.'}
        >
          {backups.map((b) => (
            <tr key={b.id}>
              <td>
                <b>{b.backupName}</b>
                <small>Tạo bởi: {b.createdByAdminName || 'Admin'}</small>
              </td>
              <td><Badge tone="blue">{b.backupType}</Badge></td>
              <td>
                <b>{b.tableCount} bảng · {b.totalRows} dòng</b>
                <small>{(b.fileSizeBytes / 1024).toFixed(2)} KB · SHA256: {b.checksum?.slice(0, 12)}...</small>
              </td>
              <td>
                <Badge tone={b.status === 'RESTORED' ? 'teal' : 'green'}>
                  {b.status === 'RESTORED' ? 'Đã khôi phục' : b.status}
                </Badge>
              </td>
              <td>
                <small>Tạo: {formatDateTime(b.createdAt)}</small>
                {b.restoredAt && <small style={{ display: 'block' }}>Restore: {formatDateTime(b.restoredAt)}</small>}
              </td>
              <td>
                <Button
                  variant="outline"
                  icon="restore"
                  disabled={Boolean(busy)}
                  onClick={() => handleRestoreBackup(b)}
                >
                  {busy === `RESTORE_${b.id}` ? 'Đang khôi phục...' : 'Khôi phục'}
                </Button>
              </td>
            </tr>
          ))}
        </Table>
      </section>

      <div className="card flush">
        <div className="card-head pad">
          <h2>Nhật ký bảo trì gần đây ({logs.length})</h2>
          <small className="strong">Đồng bộ MySQL</small>
        </div>
        <Table head={['Thời gian', 'Module Server', 'Thao tác', 'Trạng thái']}>
          {logs.map((l) => (
            <tr key={l.id}>
              <td>{formatDateTime(l.performedAt)}</td>
              <td><b>{moduleLabel[l.serverModule] || l.serverModule}</b></td>
              <td>
                {l.actionTitle}
                {l.technicalLog && <small>{l.technicalLog}</small>}
              </td>
              <td><Badge tone={maintenanceTone[l.status] || 'green'}>{l.status}</Badge></td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}

function FeedbackResolutionModal({ feedbackId, initialData, onResolve, onResolveDelete, onClose }) {
  const [detail, setDetail] = useState(initialData);
  const [loading, setLoading] = useState(true);
  const [status, setStatus] = useState(
    initialData?.status === 'NEW' ? 'RESOLVED' : (initialData?.status || 'RESOLVED')
  );
  const [resolutionNote, setResolutionNote] = useState(initialData?.resolutionNote || '');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let cancelled = false;
    apiRequest(`/feedbacks/${feedbackId}`)
      .then((res) => {
        if (!cancelled && res) {
          setDetail(res);
          setStatus(res.status === 'NEW' ? 'RESOLVED' : res.status);
          setResolutionNote(res.resolutionNote || '');
        }
      })
      .catch((err) => {
        if (!cancelled) setError(err?.message || 'Không thể tải chi tiết phản hồi.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [feedbackId]);

  const submit = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    try {
      await onResolve(feedbackId, { status, resolutionNote: resolutionNote.trim() || null });
      onClose();
    } catch (err) {
      setError(err?.message || 'Không thể cập nhật xử lý phản hồi.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      {error && <div className="alert-banner danger">{error}</div>}
      {loading ? (
        <div className="note-box">Đang tải chi tiết phản hồi...</div>
      ) : (
        <>
          <div className="info-box" style={{ marginBottom: 14 }}>
            <div className="row between"><span>Loại phản hồi</span><b>{detail?.category}</b></div>
            <div className="row between"><span>Người gửi</span><b>{detail?.senderName || detail?.senderType} ({detail?.senderType})</b></div>
            <div className="row between"><span>Thời gian gửi</span><b>{formatDateTime(detail?.createdAt)}</b></div>
            <div className="row between"><span>Trạng thái hiện tại</span><b>{detail?.status}</b></div>
            {detail?.handledByName && (
              <div className="row between"><span>Người xử lý</span><b>{detail.handledByName}</b></div>
            )}
            {detail?.resolvedAt && (
              <div className="row between"><span>Thời gian xử lý</span><b>{formatDateTime(detail.resolvedAt)}</b></div>
            )}
          </div>
          <label>
            Nội dung phản hồi
            <textarea rows={3} readOnly value={detail?.content || ''} />
          </label>
          <label>
            Trạng thái xử lý *
            <select value={status} onChange={(e) => setStatus(e.target.value)}>
              <option value="REVIEWED">Đã xem xét (REVIEWED)</option>
              <option value="RESOLVED">Đã giải quyết (RESOLVED)</option>
            </select>
          </label>
          <label>
            Ghi chú hướng xử lý / Phản hồi cho người dùng
            <textarea
              rows={3}
              placeholder="Nhập ghi chú xử lý..."
              value={resolutionNote}
              onChange={(e) => setResolutionNote(e.target.value)}
            />
          </label>
        </>
      )}
      <div className="modal-actions">
        <Button type="button" variant="ghost" onClick={onClose}>Đóng</Button>
        {onResolveDelete && (
          <Button
            type="button"
            variant="danger"
            disabled={loading || saving}
            onClick={async () => {
              setSaving(true);
              setError('');
              try {
                await onResolveDelete(feedbackId);
                onClose();
              } catch (err) {
                setError(err?.message || 'Không thể xóa phản hồi đã xử lý.');
                setSaving(false);
              }
            }}
          >
            Đã xử lý (Xóa DB)
          </Button>
        )}
        <Button type="submit" variant="primary" disabled={loading || saving}>
          {saving ? 'Đang lưu...' : 'Lưu kết quả xử lý'}
        </Button>
      </div>
    </form>
  );
}

export function AiFeedback() {
  const { feedbacks, acknowledgeFb, resolveAndDeleteFb, match, setModal, notify } = useStore();
  const [catTab, setCatTab] = useState('all');
  const [statusTab, setStatusTab] = useState('all');
  const [busyId, setBusyId] = useState(null);

  const list = feedbacks.filter(
    (f) =>
      (catTab === 'all' || f.category === catTab) &&
      (statusTab === 'all' || f.status === statusTab) &&
      match(f.category, f.senderType, f.senderName, f.content, f.status, f.resolutionNote),
  );

  const handleDoneDelete = async (id) => {
    setBusyId(id);
    try {
      await resolveAndDeleteFb(id);
    } catch (err) {
      notify(err?.message || 'Không thể xóa phản hồi.');
    } finally {
      setBusyId(null);
    }
  };

  const openDetailModal = (f) => {
    setModal({
      title: `Chi tiết & Xử lý Feedback (${f.category})`,
      className: 'modal-wide',
      content: (
        <FeedbackResolutionModal
          key={f.id}
          feedbackId={f.id}
          initialData={f}
          onResolve={acknowledgeFb}
          onResolveDelete={resolveAndDeleteFb}
          onClose={() => setModal(null)}
        />
      ),
    });
  };

  return (
    <>
      <PageHead
        title="Tiếp nhận & Xử lý Feedback AI / Hệ thống"
        sub="Admin xem phản hồi về AI và Hệ thống trong bảng feedbacks; bấm Đã xử lý để xóa khỏi database"
      >
        <div className="row wrap">
          <Tabs
            value={catTab}
            onChange={setCatTab}
            items={[
              ['all', `Tất cả (${feedbacks.length})`],
              ['AI', `AI (${feedbacks.filter((f) => f.category === 'AI').length})`],
              ['SYSTEM', `Hệ thống (${feedbacks.filter((f) => f.category === 'SYSTEM').length})`],
            ]}
          />
          <Tabs
            value={statusTab}
            onChange={setStatusTab}
            items={[
              ['all', 'Mọi trạng thái'],
              ['NEW', `Chờ xử lý (${feedbacks.filter((f) => f.status === 'NEW').length})`],
              ['REVIEWED', 'Đang xem xét'],
              ['RESOLVED', 'Đã giải quyết'],
            ]}
          />
        </div>
      </PageHead>
      {!list.length && <div className="card empty">Chưa có phản hồi nào phù hợp.</div>}
      <div className="grid-2 start">
        {list.map((f) => {
          const isDone = f.status !== 'NEW';
          return (
            <article className="card feedback" key={f.id}>
              <div className="row between">
                <b>Feedback · {f.category}</b>
                <Badge tone={f.status === 'RESOLVED' ? 'green' : isDone ? 'teal' : 'orange'}>
                  {f.status === 'RESOLVED' ? 'Đã giải quyết' : isDone ? 'Đã xem xét' : 'Chờ xử lý'}
                </Badge>
              </div>
              <p>"{f.content}"</p>
              <small>
                Người gửi: {f.senderName || f.senderType} ({f.senderType}) · {formatDateTime(f.createdAt)}
              </small>
              {f.resolutionNote && (
                <div className="note-box teal" style={{ marginTop: 8 }}>
                  <b>Hướng xử lý:</b> {f.resolutionNote}
                </div>
              )}
              <div className="card-actions row wrap" style={{ gap: 8 }}>
                <Button variant="primary" disabled={busyId === f.id} onClick={() => handleDoneDelete(f.id)}>
                  {busyId === f.id ? 'Đang xóa...' : 'Đã xử lý'}
                </Button>
                <Button variant="outline" onClick={() => openDetailModal(f)}>
                  {isDone ? 'Xem chi tiết & Cập nhật' : 'Xem chi tiết'}
                </Button>
              </div>
            </article>
          );
        })}
      </div>
    </>
  );
}

const defaults = {
  siteName: 'CareNest — Cổng Quản trị & Trực Camera',
  languageTz: 'Tiếng Việt (UTC+07:00)',
  autoRefresh: true,
  maintenanceMode: false,
  fallAlertPush: true,
  familyParallelAlert: true,
  autoDispatchCaregiver: true,
  aiConfidenceThreshold: '88% (Khuyên dùng)',
  twoFactorRequired: true,
  cameraAccessAudit: true,
  announcementBanner: '',
};

export function Settings() {
  const { authSession, session, notify, match } = useStore();
  const [s, setS] = useState(defaults);
  const [updates, setUpdates] = useState([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  const [versionTag, setVersionTag] = useState('');
  const [updateTitle, setUpdateTitle] = useState('');
  const [environment, setEnvironment] = useState('PRODUCTION');
  const [changelog, setChangelog] = useState('');
  const [updateBusy, setUpdateBusy] = useState('');

  const user = session?.user || {};
  const adminPhone = authSession?.phone || user.phone || '0901000111';
  const set = (k, v) => setS((x) => ({ ...x, [k]: v }));

  useEffect(() => {
    let cancelled = false;
    Promise.all([
      apiRequest('/admins/website-settings'),
      apiRequest('/admins/system-updates'),
    ])
      .then(([ws, su]) => {
        if (cancelled) return;
        if (ws) setS({ ...defaults, ...ws, announcementBanner: ws.announcementBanner || '' });
        setUpdates(Array.isArray(su) ? su : []);
      })
      .catch((err) => {
        if (!cancelled) notify(err?.message || 'Không thể tải cấu hình Website & Bản cập nhật.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [notify]);

  const save = async () => {
    setSaving(true);
    try {
      const updated = await apiRequest('/admins/website-settings', {
        method: 'PUT',
        body: {
          siteName: s.siteName,
          languageTz: s.languageTz,
          maintenanceMode: Boolean(s.maintenanceMode),
          autoRefresh: Boolean(s.autoRefresh),
          fallAlertPush: Boolean(s.fallAlertPush),
          familyParallelAlert: Boolean(s.familyParallelAlert),
          autoDispatchCaregiver: Boolean(s.autoDispatchCaregiver),
          aiConfidenceThreshold: s.aiConfidenceThreshold,
          twoFactorRequired: Boolean(s.twoFactorRequired),
          cameraAccessAudit: Boolean(s.cameraAccessAudit),
          announcementBanner: s.announcementBanner || '',
        },
      });
      if (updated) setS({ ...defaults, ...updated, announcementBanner: updated.announcementBanner || '' });
      notify('Đã lưu cấu hình Website vào MySQL.');
    } catch (err) {
      notify(err?.message || 'Không thể lưu cấu hình Website.');
    } finally {
      setSaving(false);
    }
  };

  const handleCreateUpdate = async (e) => {
    e.preventDefault();
    if (!versionTag.trim() || !updateTitle.trim() || !changelog.trim()) {
      notify('Vui lòng nhập đầy đủ Phiên bản, Tiêu đề và Nội dung cập nhật.');
      return;
    }
    setUpdateBusy('CREATE');
    try {
      const created = await apiRequest('/admins/system-updates', {
        method: 'POST',
        body: {
          versionTag: versionTag.trim(),
          title: updateTitle.trim(),
          environment,
          changelog: changelog.trim(),
        },
      });
      setUpdates((prev) => [created, ...prev]);
      setVersionTag('');
      setUpdateTitle('');
      setChangelog('');
      notify('Đã tạo gói cập nhật mới.');
    } catch (err) {
      notify(err?.message || 'Không thể tạo gói cập nhật.');
    } finally {
      setUpdateBusy('');
    }
  };

  const handleDeploy = async (u) => {
    setUpdateBusy(`DEPLOY_${u.id}`);
    try {
      const updated = await apiRequest(`/admins/system-updates/${u.id}/deploy`, { method: 'POST' });
      setUpdates((prev) => prev.map((x) => (x.id === u.id ? updated : x)));
      notify(`Đã triển khai phiên bản ${u.versionTag} (${u.environment}).`);
    } catch (err) {
      notify(err?.message || 'Không thể triển khai bản cập nhật.');
    } finally {
      setUpdateBusy('');
    }
  };

  const handleRollback = async (u) => {
    setUpdateBusy(`ROLLBACK_${u.id}`);
    try {
      const updated = await apiRequest(`/admins/system-updates/${u.id}/rollback`, { method: 'POST' });
      setUpdates((prev) => prev.map((x) => (x.id === u.id ? updated : x)));
      notify(`Đã rollback phiên bản ${u.versionTag}.`);
    } catch (err) {
      notify(err?.message || 'Không thể rollback bản cập nhật.');
    } finally {
      setUpdateBusy('');
    }
  };

  const row = (k, title, text, options) => match(title, text) && (
    <div className="setting" key={k}>
      <div><b>{title}</b><small>{text}</small></div>
      {options
        ? <select value={s[k]} onChange={(e) => set(k, e.target.value)} aria-label={title}>{options.map((o) => <option key={o}>{o}</option>)}</select>
        : <button type="button" role="switch" aria-checked={Boolean(s[k])} aria-label={title} className={`switch ${s[k] ? 'on' : ''}`} onClick={() => set(k, !s[k])} />}
    </div>
  );

  return (
    <>
      <PageHead title="Quản lý Nền tảng Website & Triển khai Cập nhật" sub="Cấu hình hệ thống trên MySQL và quản lý phát hành phiên bản mới">
        <Button variant="primary" icon="save" className="lg" onClick={save} disabled={loading || saving}>
          {saving ? 'Đang lưu...' : 'Lưu cấu hình Website'}
        </Button>
      </PageHead>
      <div className="settings-grid">
        <div className="stack">
          <section className="card">
            <div className="card-head"><h2><Icon name="language" size={20} />Cấu hình nền tảng Website</h2></div>
            <div className="grid-2 form">
              <label>Tên hiển thị cổng Web<input value={s.siteName} onChange={(e) => set('siteName', e.target.value)} /></label>
              <label>Ngôn ngữ & Múi giờ mặc định<select value={s.languageTz} onChange={(e) => set('languageTz', e.target.value)}><option>Tiếng Việt (UTC+07:00)</option><option>English (UTC+07:00)</option></select></label>
            </div>
            <div className="form" style={{ marginTop: 10 }}>
              <label>Thông báo hệ thống toàn cổng (Announcement Banner)<input placeholder="VD: Hệ thống bảo trì 02:00 - 02:30..." value={s.announcementBanner} onChange={(e) => set('announcementBanner', e.target.value)} /></label>
            </div>
            {row('autoRefresh', 'Tự động làm mới màn hình trực Camera Staff', 'Đồng bộ trạng thái Camera AI và cảnh báo SOS')}
            {row('maintenanceMode', 'Chế độ bảo trì cổng Web', 'Hiển thị thông báo bảo trì khi nâng cấp hệ thống')}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="smart_toy" size={20} />Luồng Cảnh báo AI & Điều phối</h2><Badge tone="green">Đồng bộ MySQL</Badge></div>
            {row('fallAlertPush', 'Đẩy cảnh báo té ngã / đột quỵ về trạm Staff', 'Hiển thị luồng SOS ngay khi phát hiện sự cố')}
            {row('familyParallelAlert', 'Gửi cảnh báo song song về App Family Member', 'Đồng bộ tới người thân khi Đồng hồ hoặc Camera AI báo khẩn')}
            {row('autoDispatchCaregiver', 'Tự động phân công ca Người chăm sóc dịch vụ ngoài', 'Tự động chia ca theo khu vực')}
            {row('aiConfidenceThreshold', 'Ngưỡng độ tin cậy tối thiểu của Camera AI', 'Giảm báo động giả trước khi gửi cảnh báo', ['80%', '88% (Khuyên dùng)', '95%'])}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="verified_user" size={20} />Bảo mật & Quyền riêng tư Web</h2></div>
            {row('twoFactorRequired', 'Xác thực 2 bước (OTP) cho Admin & Manager', 'Yêu cầu mã OTP khi đăng nhập')}
            {row('cameraAccessAudit', 'Ghi nhật ký xem Camera gia đình', 'Lưu lại mã Staff và thời gian mở luồng Camera')}
          </section>

          <section className="card">
            <div className="card-head">
              <h2><Icon name="system_update" size={20} />Quản lý & Triển khai Bản cập nhật Hệ thống</h2>
            </div>
            <form className="form" style={{ marginBottom: 16 }} onSubmit={handleCreateUpdate}>
              <div className="grid-3">
                <label>
                  Phiên bản *
                  <input placeholder="VD: v2.5.0" value={versionTag} onChange={(e) => setVersionTag(e.target.value)} />
                </label>
                <label>
                  Tiêu đề bản cập nhật *
                  <input placeholder="VD: Cập nhật nhận diện đột quỵ AI" value={updateTitle} onChange={(e) => setUpdateTitle(e.target.value)} />
                </label>
                <label>
                  Môi trường triển khai
                  <select value={environment} onChange={(e) => setEnvironment(e.target.value)}>
                    <option value="PRODUCTION">PRODUCTION (Web & API)</option>
                    <option value="STAGING">STAGING</option>
                    <option value="MOBILE">MOBILE APP</option>
                    <option value="WATCH">SMARTWATCH</option>
                  </select>
                </label>
              </div>
              <label>
                Ghi chú thay đổi (Changelog) *
                <textarea rows={2} placeholder="Mô tả các tính năng và bản vá trong lần phát hành..." value={changelog} onChange={(e) => setChangelog(e.target.value)} />
              </label>
              <div className="row right">
                <Button variant="primary" icon="publish" type="submit" disabled={Boolean(updateBusy)}>
                  {updateBusy === 'CREATE' ? 'Đang tạo...' : 'Tạo gói cập nhật'}
                </Button>
              </div>
            </form>

            <Table
              head={['Phiên bản & Tiêu đề', 'Môi trường', 'Trạng thái', 'Triển khai', 'Thao tác']}
              empty={loading ? 'Đang tải danh sách cập nhật...' : 'Chưa có gói cập nhật nào.'}
            >
              {updates.map((u) => (
                <tr key={u.id}>
                  <td>
                    <b>{u.versionTag} · {u.title}</b>
                    <small>{u.changelog}</small>
                  </td>
                  <td><Badge tone="blue">{u.environment}</Badge></td>
                  <td>
                    <Badge tone={u.deploymentStatus === 'DEPLOYED' ? 'green' : u.deploymentStatus === 'ROLLED_BACK' ? 'red' : 'orange'}>
                      {u.deploymentStatus}
                    </Badge>
                  </td>
                  <td>
                    <small>{u.deployedByAdminName || '—'}</small>
                    {u.deployedAt && <small style={{ display: 'block' }}>{formatDateTime(u.deployedAt)}</small>}
                  </td>
                  <td>
                    <div className="row tight right">
                      {u.deploymentStatus !== 'DEPLOYED' && (
                        <Button variant="primary" disabled={Boolean(updateBusy)} onClick={() => handleDeploy(u)}>
                          {updateBusy === `DEPLOY_${u.id}` ? 'Đang triển khai...' : 'Triển khai'}
                        </Button>
                      )}
                      {u.deploymentStatus === 'DEPLOYED' && (
                        <Button variant="danger-soft" disabled={Boolean(updateBusy)} onClick={() => handleRollback(u)}>
                          {updateBusy === `ROLLBACK_${u.id}` ? 'Đang rollback...' : 'Rollback'}
                        </Button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </Table>
          </section>
        </div>
        <div className="stack">
          <section className="card side-card">
            <div className="row">
              <span className="avatar teal" style={{ width: 48, height: 48 }}>
                {(user.fullName || 'A').charAt(0).toUpperCase()}
              </span>
              <div>
                <h2>{user.fullName || 'Quản trị viên'}</h2>
                <small>Admin · {adminPhone}</small>
              </div>
            </div>
            <div className="info-box">
              <div className="row between"><span>Số điện thoại</span><b>{adminPhone}</b></div>
              <div className="row between"><span>Trạng thái</span><b className="ok-text">{user.status || 'ACTIVE'}</b></div>
              <div className="row between"><span>Cập nhật gần nhất</span><b>{s.updatedAt ? formatDateTime(s.updatedAt) : 'Mới nhất'}</b></div>
            </div>
          </section>
        </div>
      </div>
    </>
  );
}

const providerMeta = {
  GEMINI: { label: 'GEMINI_API_KEY', sub: 'Gemini AI Companion & Camera Vision', tone: 'teal' },
  GOOGLE_CLOUD: { label: 'GOOGLE_CLOUD_API_KEY', sub: 'Google Cloud STT & TTS', tone: 'blue' },
  CUSTOM: { label: 'Tích hợp khác', sub: 'Khóa tích hợp hệ thống / bên thứ 3', tone: 'purple' },
};

const runtimeSourceMeta = {
  DB_ACTIVE: { label: 'Khóa cấu hình Admin (DB)', tone: 'green' },
  ENV_FALLBACK: { label: 'Biến môi trường (.env)', tone: 'blue' },
  REVOKED_ALL: { label: 'Đã thu hồi toàn bộ', tone: 'red' },
  UNCONFIGURED: { label: 'Chưa cấu hình', tone: 'orange' },
};

export function ApiKeyManagement() {
  const { notify, match } = useStore();
  const [keys, setKeys] = useState([]);
  const [runtimeStatuses, setRuntimeStatuses] = useState([]);
  const [loading, setLoading] = useState(true);
  const [provider, setProvider] = useState('GEMINI');
  const [name, setName] = useState('');
  const [apiKeyValue, setApiKeyValue] = useState('');
  const [showSecret, setShowSecret] = useState(false);
  const [revokeExisting, setRevokeExisting] = useState(false);
  const [busy, setBusy] = useState(false);
  const [testingId, setTestingId] = useState('');
  const [testingProvider, setTestingProvider] = useState('');
  const [createdKey, setCreatedKey] = useState(null);
  const [rotateTarget, setRotateTarget] = useState(null);
  const [rotateValue, setRotateValue] = useState('');
  const [rotateName, setRotateName] = useState('');
  const [rotateRevokeOld, setRotateRevokeOld] = useState(false);
  const [rotating, setRotating] = useState(false);

  const loadAll = async () => {
    setLoading(true);
    try {
      const [keyList, statuses] = await Promise.all([
        apiRequest('/admins/api-keys'),
        apiRequest('/admins/api-keys/runtime-status').catch(() => []),
      ]);
      setKeys(Array.isArray(keyList) ? keyList : []);
      setRuntimeStatuses(Array.isArray(statuses) ? statuses : []);
    } catch (err) {
      notify(err?.message || 'Không thể tải danh sách API Key.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    Promise.all([
      apiRequest('/admins/api-keys'),
      apiRequest('/admins/api-keys/runtime-status').catch(() => []),
    ])
      .then(([keyList, statuses]) => {
        if (cancelled) return;
        setKeys(Array.isArray(keyList) ? keyList : []);
        setRuntimeStatuses(Array.isArray(statuses) ? statuses : []);
      })
      .catch((err) => {
        if (!cancelled) notify(err?.message || 'Không thể tải danh sách API Key.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [notify]);

  const handleCreate = async (e) => {
    e.preventDefault();
    if (!name.trim()) {
      notify('Vui lòng nhập tên gợi nhớ cho API Key.');
      return;
    }
    if (provider !== 'CUSTOM' && !apiKeyValue.trim()) {
      notify(`Vui lòng dán giá trị ${provider === 'GEMINI' ? 'GEMINI_API_KEY' : 'GOOGLE_CLOUD_API_KEY'}.`);
      return;
    }
    setBusy(true);
    try {
      const scope = provider === 'GEMINI'
        ? 'GEMINI_API_KEY'
        : (provider === 'GOOGLE_CLOUD' ? 'GOOGLE_CLOUD_API_KEY' : 'ALL');
      const created = await apiRequest('/admins/api-keys', {
        method: 'POST',
        body: {
          name: name.trim(),
          provider,
          scope,
          apiKeyValue: apiKeyValue.trim(),
          revokeExistingForProvider: revokeExisting,
        },
      });
      setCreatedKey(created);
      setName('');
      setApiKeyValue('');
      setRevokeExisting(false);
      await loadAll();
      notify(`Đã lưu cấu hình ${scope}. Hãy bấm "Kiểm tra" để xác nhận kết nối trước khi thu hồi khóa cũ.`);
    } catch (err) {
      notify(err?.message || 'Không thể lưu API Key.');
    } finally {
      setBusy(false);
    }
  };

  const handleRotateSubmit = async (e) => {
    e.preventDefault();
    if (!rotateTarget) return;
    if (!rotateValue.trim()) {
      notify('Vui lòng dán giá trị API Key mới.');
      return;
    }
    setRotating(true);
    try {
      await apiRequest(`/admins/api-keys/${rotateTarget.id}/rotate`, {
        method: 'POST',
        body: {
          newApiKeyValue: rotateValue.trim(),
          name: rotateName.trim() || `${rotateTarget.name} (Thay khóa)`,
          revokeOldKey: rotateRevokeOld,
        },
      });
      setRotateTarget(null);
      setRotateValue('');
      setRotateName('');
      setRotateRevokeOld(false);
      await loadAll();
      notify('Đã cập nhật khóa mới cho Backend. Hãy bấm "Kiểm tra" trên khóa mới trước khi thu hồi khóa cũ.');
    } catch (err) {
      notify(err?.message || 'Không thể thay khóa.');
    } finally {
      setRotating(false);
    }
  };

  const handleTestKey = async (id) => {
    setTestingId(id);
    try {
      const updated = await apiRequest(`/admins/api-keys/${id}/test`, { method: 'POST' });
      await loadAll();
      notify(updated?.lastTestMessage || (updated?.lastTestStatus === 'VERIFIED' ? 'Kiểm tra kết nối thành công.' : 'Kiểm tra kết nối thất bại.'));
    } catch (err) {
      notify(err?.message || 'Không thể kiểm tra API Key.');
    } finally {
      setTestingId('');
    }
  };

  const handleTestRuntimeProvider = async (targetProvider) => {
    setTestingProvider(targetProvider);
    try {
      const res = await apiRequest(`/admins/api-keys/runtime-test?provider=${encodeURIComponent(targetProvider)}`, {
        method: 'POST',
      });
      await loadAll();
      notify(res?.lastTestMessage || 'Đã kiểm tra kết nối runtime.');
    } catch (err) {
      notify(err?.message || 'Không thể kiểm tra khóa runtime.');
    } finally {
      setTestingProvider('');
    }
  };

  const handleRevoke = async (id) => {
    try {
      await apiRequest(`/admins/api-keys/${id}/revoke`, { method: 'PATCH' });
      await loadAll();
      notify('Đã thu hồi API Key cũ. Backend đã ngừng sử dụng khóa này.');
    } catch (err) {
      notify(err?.message || 'Không thể thu hồi API Key.');
    }
  };

  const handleDelete = async (id) => {
    try {
      await apiRequest(`/admins/api-keys/${id}`, { method: 'DELETE' });
      await loadAll();
      notify('Đã xóa API Key.');
    } catch (err) {
      notify(err?.message || 'Không thể xóa API Key.');
    }
  };

  const filtered = keys.filter((k) => match(k.name, k.provider, k.keyMask, k.scope, k.status, k.lastTestMessage));

  return (
    <>
      <PageHead
        title="Quản lý API Key (UC45)"
        sub="Quản lý khóa gọi dịch vụ ngoài của CareNest (GEMINI_API_KEY, GOOGLE_CLOUD_API_KEY): thêm khóa, thay khóa, kiểm tra kết nối và thu hồi khóa bị lộ"
      >
        <Button variant="outline" icon="refresh" onClick={loadAll}>
          Làm mới
        </Button>
      </PageHead>

      <div className="grid-2" style={{ gap: 14, marginBottom: 16 }}>
        {(runtimeStatuses.length > 0 ? runtimeStatuses : [
          { provider: 'GEMINI', envVarName: 'GEMINI_API_KEY', source: 'UNCONFIGURED', maskedKey: 'Chưa cấu hình' },
          { provider: 'GOOGLE_CLOUD', envVarName: 'GOOGLE_CLOUD_API_KEY', source: 'UNCONFIGURED', maskedKey: 'Chưa cấu hình' },
        ]).map((rt) => {
          const pMeta = providerMeta[rt.provider] || providerMeta.CUSTOM;
          const sMeta = runtimeSourceMeta[rt.source] || runtimeSourceMeta.UNCONFIGURED;
          return (
            <section key={rt.provider} className="card" style={{ display: 'grid', gap: 8 }}>
              <div className="row between wrap" style={{ gap: 8 }}>
                <div>
                  <Badge tone={pMeta.tone}>{rt.envVarName}</Badge>
                  <div style={{ fontSize: 12, color: 'var(--text-muted)', marginTop: 4 }}>{pMeta.sub}</div>
                </div>
                <Badge tone={sMeta.tone}>{sMeta.label}</Badge>
              </div>
              <div style={{ fontSize: 13 }}>
                <span style={{ color: 'var(--text-muted)' }}>Khóa đang áp dụng: </span>
                <code>{rt.maskedKey || 'Chưa cấu hình'}</code>
                {rt.activeKeyName ? <span> · <b>{rt.activeKeyName}</b></span> : null}
              </div>
              {rt.lastTestMessage && (
                <div style={{ fontSize: 12, color: rt.lastTestStatus === 'VERIFIED' ? '#0f766e' : '#b91c1c' }}>
                  {rt.lastTestMessage}
                </div>
              )}
              <div className="row between wrap" style={{ gap: 8 }}>
                <small style={{ color: 'var(--text-muted)' }}>
                  {rt.lastTestedAt ? `Kiểm tra lúc: ${formatDateTime(rt.lastTestedAt)}` : 'Chưa chạy kiểm tra trực tiếp'}
                </small>
                <Button
                  variant="outline"
                  icon="verified"
                  disabled={testingProvider === rt.provider}
                  onClick={() => handleTestRuntimeProvider(rt.provider)}
                >
                  {testingProvider === rt.provider ? 'Đang kiểm tra...' : `Kiểm tra ${rt.envVarName}`}
                </Button>
              </div>
            </section>
          );
        })}
      </div>

      <div
        className="alert-banner"
        style={{
          marginBottom: 16,
          background: '#f0fdfa',
          color: '#115e59',
          border: '1px solid #99f6e4',
        }}
      >
        <Icon name="shield" size={20} />
        <div style={{ fontSize: 13 }}>
          <b>Quy trình thay khóa an toàn khi khóa bị lộ (UC45):</b>{' '}
          (1) Tạo khóa mới trên Google AI Studio / Google Cloud Console rồi dán vào form bên dưới hoặc bấm <b>Thay khóa</b> {' '}
          (2) Bấm <b>Kiểm tra</b> để xác nhận Backend CareNest vẫn gọi được Gemini / Speech API {' '}
          (3) Bấm <b>Thu hồi</b> khóa cũ để vô hiệu hóa hoàn toàn khóa cũ.
        </div>
      </div>

      {createdKey?.plainKey && (
        <div className="alert-banner warn" style={{ marginBottom: 16 }}>
          <Icon name="key" size={20} />
          <div style={{ flex: 1 }}>
            <b>Khóa tích hợp nội bộ mới ({createdKey.name}):</b>{' '}
            <code style={{ userSelect: 'all', fontWeight: 700 }}>{createdKey.plainKey}</code>
            <div><small>Vui lòng sao chép ngay, khóa tự sinh chỉ hiển thị một lần.</small></div>
          </div>
          <Button variant="ghost" onClick={() => setCreatedKey(null)}>Đóng</Button>
        </div>
      )}

      {rotateTarget && (
        <section className="card" style={{ marginBottom: 16, border: '1px solid #0d9488', background: '#f0fdfa' }}>
          <div className="row between wrap" style={{ marginBottom: 10 }}>
            <div>
              <b>Thay khóa mới cho: {rotateTarget.name}</b>{' '}
              <Badge tone={(providerMeta[rotateTarget.provider] || providerMeta.CUSTOM).tone}>
                {(providerMeta[rotateTarget.provider] || providerMeta.CUSTOM).label}
              </Badge>
            </div>
            <Button variant="ghost" onClick={() => setRotateTarget(null)}>Hủy</Button>
          </div>
          <form className="form" onSubmit={handleRotateSubmit}>
            <div className="grid-2" style={{ gap: 12 }}>
              <label>
                Tên gợi nhớ khóa mới
                <input
                  value={rotateName}
                  onChange={(e) => setRotateName(e.target.value)}
                  placeholder={`${rotateTarget.name} (Thay khóa)`}
                />
              </label>
              <label>
                API Key mới *
                <input
                  type="password"
                  value={rotateValue}
                  onChange={(e) => setRotateValue(e.target.value)}
                  placeholder="Dán khóa mới từ Google AI Studio / Cloud Console (AIza...)"
                />
              </label>
            </div>
            <label className="row" style={{ gap: 8, alignItems: 'center', fontSize: 13 }}>
              <input
                type="checkbox"
                checked={rotateRevokeOld}
                onChange={(e) => setRotateRevokeOld(e.target.checked)}
              />
              Thu hồi khóa cũ ngay lập tức (nên bỏ chọn để kiểm tra khóa mới chạy ổn rồi mới thu hồi khóa cũ)
            </label>
            <div className="row end" style={{ gap: 8 }}>
              <Button variant="primary" icon="sync" type="submit" disabled={rotating}>
                {rotating ? 'Đang thay khóa...' : 'Cập nhật khóa mới vào Backend'}
              </Button>
            </div>
          </form>
        </section>
      )}

      <section className="card" style={{ marginBottom: 16 }}>
        <form className="form" onSubmit={handleCreate}>
          <div className="grid-3" style={{ gap: 12 }}>
            <label>
              Dịch vụ / Biến môi trường *
              <select value={provider} onChange={(e) => setProvider(e.target.value)}>
                <option value="GEMINI">GEMINI_API_KEY (Gemini AI & Camera)</option>
                <option value="GOOGLE_CLOUD">GOOGLE_CLOUD_API_KEY (Google STT / TTS)</option>
                <option value="CUSTOM">Khóa tích hợp khác (CUSTOM)</option>
              </select>
            </label>
            <label>
              Tên gợi nhớ *
              <input
                placeholder="VD: Gemini AI Studio Prod Key"
                value={name}
                onChange={(e) => setName(e.target.value)}
              />
            </label>
            <label>
              {provider === 'CUSTOM' ? 'Giá trị khóa (để trống để tự sinh)' : 'Giá trị API Key *'}
              <div className="row" style={{ gap: 6 }}>
                <input
                  type={showSecret ? 'text' : 'password'}
                  placeholder={provider === 'CUSTOM' ? 'Tự sinh cn_live_... nếu bỏ trống' : 'Dán khóa AIza... từ Google Console'}
                  value={apiKeyValue}
                  onChange={(e) => setApiKeyValue(e.target.value)}
                />
                <Button
                  type="button"
                  variant="outline"
                  icon={showSecret ? 'visibility_off' : 'visibility'}
                  onClick={() => setShowSecret((v) => !v)}
                />
              </div>
            </label>
          </div>
          <div className="row between wrap" style={{ gap: 10 }}>
            {provider !== 'CUSTOM' ? (
              <label className="row" style={{ gap: 8, alignItems: 'center', fontSize: 13 }}>
                <input
                  type="checkbox"
                  checked={revokeExisting}
                  onChange={(e) => setRevokeExisting(e.target.checked)}
                />
                Thu hồi ngay các khóa cũ cùng dịch vụ (bỏ chọn nếu muốn kiểm tra khóa mới trước khi thu hồi khóa cũ)
              </label>
            ) : <span />}
            <Button variant="primary" icon="add" type="submit" disabled={busy}>
              {busy ? 'Đang lưu...' : 'Thêm cấu hình API Key'}
            </Button>
          </div>
        </form>
      </section>

      <div className="card flush">
        <Table
          head={['Dịch vụ', 'Tên khóa', 'Mã che (Mask)', 'Trạng thái & Kiểm tra', 'Người tạo & Hoạt động', 'Thao tác']}
          empty={loading ? 'Đang tải API Key...' : 'Chưa có API Key nào được quản lý trong hệ thống.'}
        >
          {filtered.map((k) => {
            const pMeta = providerMeta[k.provider] || providerMeta.CUSTOM;
            return (
              <tr key={k.id}>
                <td>
                  <Badge tone={pMeta.tone}>{pMeta.label}</Badge>
                  <small style={{ display: 'block', marginTop: 4 }}>{k.scope}</small>
                </td>
                <td>
                  <b>{k.name}</b>
                  {k.inUse && (
                    <div><Badge tone="green">Đang dùng ở Backend</Badge></div>
                  )}
                </td>
                <td><code>{k.keyMask}</code></td>
                <td>
                  <Badge tone={k.status === 'ACTIVE' ? 'green' : 'red'}>
                    {k.status === 'ACTIVE' ? 'ACTIVE' : 'REVOKED (Đã thu hồi)'}
                  </Badge>
                  {k.lastTestStatus && k.lastTestStatus !== 'UNTESTED' && (
                    <div style={{ marginTop: 4, fontSize: 12, color: k.lastTestStatus === 'VERIFIED' ? '#0f766e' : '#b91c1c' }}>
                      <b>{k.lastTestStatus === 'VERIFIED' ? 'Kết nối OK' : 'Kiểm tra lỗi'}:</b> {k.lastTestMessage}
                    </div>
                  )}
                </td>
                <td>
                  <b>{k.createdByAdminName || 'Admin'}</b>
                  <small>Tạo: {formatDateTime(k.createdAt)}</small>
                  {k.lastUsedAt && <small style={{ display: 'block' }}>Dùng lần cuối: {formatDateTime(k.lastUsedAt)}</small>}
                </td>
                <td>
                  <div className="row tight right wrap">
                    {k.status === 'ACTIVE' && (
                      <>
                        <Button
                          variant="outline"
                          icon="verified"
                          disabled={testingId === k.id}
                          onClick={() => handleTestKey(k.id)}
                        >
                          {testingId === k.id ? 'Đang thử...' : 'Kiểm tra'}
                        </Button>
                        <Button
                          variant="outline"
                          icon="sync"
                          onClick={() => {
                            setRotateTarget(k);
                            setRotateName(`${k.name} (Thay khóa)`);
                            setRotateValue('');
                            setRotateRevokeOld(false);
                          }}
                        >
                          Thay khóa
                        </Button>
                        <Button variant="danger-soft" onClick={() => handleRevoke(k.id)}>
                          Thu hồi
                        </Button>
                      </>
                    )}
                    <Button variant="outline" icon="delete" onClick={() => handleDelete(k.id)}>
                      Xóa
                    </Button>
                  </div>
                </td>
              </tr>
            );
          })}
        </Table>
      </div>
    </>
  );
}

const deviceTypeMeta = {
  CAMERA: { label: 'Camera AI', tone: 'blue' },
  SMARTWATCH: { label: 'Đồng hồ AI', tone: 'teal' },
  BOTH: { label: 'Camera & Đồng hồ', tone: 'purple' },
  OTHER: { label: 'Thiết bị khác', tone: 'orange' },
};

export function AdminDeviceRequests() {
  const { deviceRequests, resolveAndDeleteDeviceRequest, match, notify } = useStore();
  const [typeTab, setTypeTab] = useState('all');
  const [busyId, setBusyId] = useState('');

  const items = deviceRequests || [];
  const filtered = items.filter((r) => {
    const typeOk = typeTab === 'all' || r.deviceType === typeTab;
    return typeOk && match(r.elderName, r.elderAddress, r.familyMemberName, r.contactPhone, r.issueSummary, r.description, r.deviceType);
  });

  const handleResolved = async (id) => {
    setBusyId(id);
    try {
      await resolveAndDeleteDeviceRequest(id);
    } catch (err) {
      notify(err?.message || 'Không thể đánh dấu đã xử lý yêu cầu thiết bị.');
    } finally {
      setBusyId('');
    }
  };

  return (
    <>
      <PageHead
        title="Tiếp nhận & Xử lý Yêu cầu Thiết bị"
        sub="Yêu cầu báo hỏng / lỗi Camera AI hoặc Đồng hồ AI do Người giám hộ gửi từ Mobile App; hỗ trợ mở Google Map tới địa chỉ Người cao tuổi"
      >
        <Tabs
          value={typeTab}
          onChange={setTypeTab}
          items={[
            ['all', `Tất cả (${items.length})`],
            ['CAMERA', `Camera AI (${items.filter((r) => r.deviceType === 'CAMERA').length})`],
            ['SMARTWATCH', `Đồng hồ AI (${items.filter((r) => r.deviceType === 'SMARTWATCH').length})`],
            ['BOTH', `Cả 2 (${items.filter((r) => r.deviceType === 'BOTH').length})`],
          ]}
        />
      </PageHead>

      {!filtered.length ? (
        <div className="card empty">Hiện chưa có yêu cầu hỗ trợ thiết bị nào cần xử lý.</div>
      ) : (
        <div className="grid-2 start">
          {filtered.map((r) => {
            const meta = deviceTypeMeta[r.deviceType] || deviceTypeMeta.OTHER;
            return (
              <article className="card feedback" key={r.id}>
                <div className="row between">
                  <b>{r.elderName || 'Người cao tuổi'}</b>
                  <Badge tone={meta.tone}>{meta.label}</Badge>
                </div>
                {r.issueSummary && (
                  <p style={{ fontWeight: 700, marginBottom: 4 }}>{r.issueSummary}</p>
                )}
                <p>{r.description}</p>
                <div className="info-box" style={{ marginTop: 8, marginBottom: 10 }}>
                  <div className="row between">
                    <span>Người giám hộ</span>
                    <b>{r.familyMemberName || '—'} · {r.contactPhone || r.familyMemberPhone || '—'}</b>
                  </div>
                  <div className="row between" style={{ gap: 8, alignItems: 'center' }}>
                    <span>Địa chỉ thiết bị</span>
                    <span className="addr-inline" style={{ justifyContent: 'flex-end' }}>
                      <b>{r.elderAddress || 'Chưa cập nhật'}</b>
                      {r.elderAddress && <GoogleMapLink address={r.elderAddress} label="Mở Map" />}
                    </span>
                  </div>
                  <div className="row between">
                    <span>Thời gian gửi</span>
                    <small>{formatDateTime(r.createdAt)}</small>
                  </div>
                </div>
                <div className="card-actions row wrap" style={{ gap: 8 }}>
                  <Button
                    variant="primary"
                    icon="check_circle"
                    disabled={busyId === r.id}
                    onClick={() => handleResolved(r.id)}
                  >
                    {busyId === r.id ? 'Đang xử lý...' : 'Đã xử lý'}
                  </Button>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </>
  );
}

export function SystemAuditLogs() {
  const { notify, search } = useStore();
  const [logs, setLogs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [roleFilter, setRoleFilter] = useState('ALL');
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [totalItems, setTotalItems] = useState(0);

  const loadLogs = async (nextPage = page, nextSize = size, nextRole = roleFilter, q = search) => {
    setLoading(true);
    try {
      const params = new URLSearchParams({
        page: String(nextPage),
        size: String(nextSize),
      });
      if (nextRole && nextRole !== 'ALL') params.set('actorRole', nextRole);
      if (q && q.trim()) params.set('search', q.trim());
      const res = await apiRequest(`/admins/audit-logs?${params.toString()}`);
      setLogs(Array.isArray(res?.items) ? res.items : []);
      setTotalItems(Number(res?.totalItems || 0));
    } catch (err) {
      notify(err?.message || 'Không thể tải System Audit Log.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let cancelled = false;
    const params = new URLSearchParams({
      page: String(page),
      size: String(size),
    });
    if (roleFilter && roleFilter !== 'ALL') params.set('actorRole', roleFilter);
    if (search && search.trim()) params.set('search', search.trim());
    apiRequest(`/admins/audit-logs?${params.toString()}`)
      .then((res) => {
        if (cancelled) return;
        setLogs(Array.isArray(res?.items) ? res.items : []);
        setTotalItems(Number(res?.totalItems || 0));
      })
      .catch((err) => {
        if (!cancelled) notify(err?.message || 'Không thể tải System Audit Log.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [page, size, roleFilter, search, notify]);

  return (
    <>
      <PageHead
        title="System Audit Log"
        sub="Nhật ký đầy đủ tất cả thao tác trên toàn hệ thống"
      >
        <Button variant="outline" icon="refresh" onClick={() => loadLogs(page, size, roleFilter, search)}>
          Làm mới
        </Button>
      </PageHead>

      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="history" size={20} />Lịch sử thao tác hệ thống ({totalItems})</h2>
          <Tabs
            value={roleFilter}
            onChange={(next) => {
              setRoleFilter(next);
              setPage(0);
            }}
            items={[
              ['ALL', 'Tất cả'],
              ['ADMIN', 'Admin'],
              ['MANAGER', 'Manager'],
              ['STAFF', 'Staff'],
              ['FAMILY_MEMBER', 'Người giám hộ'],
              ['CAREGIVER', 'Người chăm sóc'],
              ['GUEST', 'Khách'],
            ]}
          />
        </div>
        <Table
          head={['Thời gian', 'Người thực hiện', 'Hành động', 'Endpoint', 'IP & Kết quả']}
          empty={loading ? 'Đang tải nhật ký hệ thống...' : 'Chưa có nhật ký thao tác nào.'}
        >
          {logs.map((l) => (
            <tr key={l.id}>
              <td><small>{formatDateTime(l.createdAt)}</small></td>
              <td>
                <b>{l.actorName || 'Hệ thống'}</b>
                <small>{l.actorRole || 'UNKNOWN'}</small>
              </td>
              <td>
                <Badge tone="teal">{l.action}</Badge>
                {l.resourceType && <small style={{ display: 'block' }}>{l.resourceType}</small>}
              </td>
              <td style={{ maxWidth: 300 }}>
                <b>{l.httpMethod}</b> <code>{l.endpoint}</code>
                {l.details && <small style={{ display: 'block' }}>{l.details}</small>}
              </td>
              <td>
                <Badge tone={l.statusCode >= 400 ? 'red' : 'green'}>HTTP {l.statusCode}</Badge>
                <small style={{ display: 'block' }}>{l.ipAddress || '—'}</small>
              </td>
            </tr>
          ))}
        </Table>
        <Pagination
          page={page + 1}
          pageSize={size}
          totalItems={totalItems}
          onPageChange={(p) => setPage(p - 1)}
          onPageSizeChange={(s) => {
            setSize(s);
            setPage(0);
          }}
          pageSizeOptions={[10, 20, 50]}
          label="bản ghi Audit Log"
        />
      </div>
    </>
  );
}
