import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Badge, Button, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import { SHIFT_TYPES } from '../data/constants.js';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

const PHONE_REGEX = /^0\d{9}$/;

const roleLabel = {
  ADMIN: 'Admin',
  MANAGER: 'Manager điều phối',
  STAFF: 'Staff trực camera',
  CAREGIVER: 'Người chăm sóc',
  FAMILY_MEMBER: 'Thành viên gia đình',
  ELDER: 'Người cao tuổi',
};

const roleTone = {
  ADMIN: 'purple',
  MANAGER: 'teal',
  STAFF: 'blue',
  CAREGIVER: 'green',
  FAMILY_MEMBER: 'orange',
  ELDER: 'green',
};

const PERMISSION_CATALOG = {
  MANAGER: [
    'Quản lý, tạo mới & chỉnh sửa tài khoản/hồ sơ Người cao tuổi và Liên hệ khẩn cấp (UC-05)',
    'Quản lý Monitoring Staff & Lập lịch ca trực 3 ca (UC-37)',
    'Quản lý thiết bị Camera/Watch & cấu hình ngưỡng sinh hiệu (UC-08, UC-13)',
    'Phê duyệt hồ sơ tuyển dụng Người chăm sóc (UC-07)',
    'Phân công yêu cầu dịch vụ chăm sóc tại nhà',
    'Quản lý mẫu câu hỏi xác minh giọng nói AI',
    'Tiếp nhận Feedback về chất lượng Người chăm sóc',
  ],
  STAFF: [
    'Giám sát luồng Camera & Cảnh báo SOS từ Đồng hồ AI theo ca trực (UC-16)',
    'Xác minh giọng nói, điều phối 115 và ghi nhận Problem Solving (UC-17, UC-18, UC-19)',
    'Lập và xác nhận biên bản họp ca & bàn giao ca trực',
    'Xem danh sách hộ Người cao tuổi & SĐT khẩn cấp được phân công',
    'Kích hoạt đo lại sinh hiệu từ xa trên Đồng hồ AI',
  ],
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

function defaultRolePerms(roleCode, rolePermissions) {
  const found = (rolePermissions || []).find((r) => r.role === roleCode);
  if (found?.allowedPermissions?.length) return found.allowedPermissions;
  return PERMISSION_CATALOG[roleCode] || [];
}

function StaffManagerAccountModal({ existing, rolePermissions, onSave }) {
  const isEditing = Boolean(existing);
  const currentRole = existing ? (existing.role || existing.accountType) : 'STAFF';
  const isStaffOrManager = currentRole === 'STAFF' || currentRole === 'MANAGER';

  const [selectedRole, setSelectedRole] = useState(isStaffOrManager ? currentRole : currentRole);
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
  const [permissions, setPermissions] = useState(() => {
    if (existing?.permissions?.length) return existing.permissions;
    return defaultRolePerms(currentRole, rolePermissions);
  });
  const [customPerm, setCustomPerm] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const availablePerms = useMemo(() => {
    const base = [
      ...defaultRolePerms(selectedRole, rolePermissions),
      ...(PERMISSION_CATALOG[selectedRole] || []),
      ...permissions,
    ];
    return Array.from(new Set(base.filter(Boolean)));
  }, [selectedRole, rolePermissions, permissions]);

  const handleRoleSwitch = (nextRole) => {
    setSelectedRole(nextRole);
    setPermissions(defaultRolePerms(nextRole, rolePermissions));
    setError('');
  };

  const togglePerm = (perm) => {
    setPermissions((prev) =>
      prev.includes(perm) ? prev.filter((p) => p !== perm) : [...prev, perm]
    );
  };

  const addCustomPerm = () => {
    const clean = customPerm.trim();
    if (!clean) return;
    if (!permissions.includes(clean)) {
      setPermissions((prev) => [...prev, clean]);
    }
    setCustomPerm('');
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    const cleanName = fullName.trim();
    const cleanPhone = phone.replace(/\s+/g, '').trim();
    const cleanBackup = backupPhone.replace(/\s+/g, '').trim();

    if (!cleanName) return setError('Vui lòng nhập họ và tên.');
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
    if ((selectedRole === 'STAFF' || selectedRole === 'MANAGER') && permissions.length === 0) {
      return setError('Vui lòng chọn ít nhất 1 quyền hạn cho tài khoản.');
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
              permissions: selectedRole === 'STAFF' || selectedRole === 'MANAGER' ? permissions : undefined,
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
              permissions: selectedRole === 'STAFF' || selectedRole === 'MANAGER' ? permissions : undefined,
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
            {isEditing ? '1. Vai trò tài khoản (có thể chuyển đổi giữa Staff ↔ Manager)' : '1. Chọn vai trò cần cấp tài khoản'}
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
                Tài khoản sẽ được chuyển vai trò từ <b>{roleLabel[currentRole]}</b> sang <b>{roleLabel[selectedRole]}</b> và tự động cập nhật bộ quyền tương ứng trên MySQL.
              </span>
            </div>
          )}
        </div>
      )}

      <div className="section-divider">2. Thông tin định danh & bảo mật đăng nhập</div>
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
          <div className="section-divider">3. Cấu hình ca trực & địa bàn Monitoring Staff</div>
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

      {(selectedRole === 'STAFF' || selectedRole === 'MANAGER') && (
        <>
          <div className="row between" style={{ paddingTop: 4 }}>
            <span className="section-divider" style={{ borderTop: 0, paddingTop: 0 }}>
              {selectedRole === 'STAFF' ? '4.' : '3.'} Phân quyền chức năng cho tài khoản ({permissions.length} quyền)
            </span>
            <button
              type="button"
              className="link"
              onClick={() => setPermissions(defaultRolePerms(selectedRole, rolePermissions))}
            >
              Khôi phục mặc định vai trò
            </button>
          </div>
          <div className="perm-box">
            {availablePerms.map((perm) => {
              const checked = permissions.includes(perm);
              return (
                <label key={perm} className={`perm-check ${checked ? 'on' : ''}`}>
                  <input
                    type="checkbox"
                    checked={checked}
                    onChange={() => togglePerm(perm)}
                  />
                  <span>{perm}</span>
                </label>
              );
            })}
            <div className="row">
              <input
                placeholder="Thêm quyền tùy chỉnh khác cho tài khoản này..."
                value={customPerm}
                onChange={(e) => setCustomPerm(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    addCustomPerm();
                  }
                }}
              />
              <Button variant="outline" className="lg" icon="add" onClick={addCustomPerm}>
                Thêm quyền
              </Button>
            </div>
          </div>
        </>
      )}

      <Button type="submit" variant="primary" icon="save" className="block big" disabled={busy}>
        {busy ? 'Đang lưu lên MySQL...' : isEditing ? 'Lưu cập nhật Tài khoản & Phân quyền' : `Tạo tài khoản ${roleLabel[selectedRole]}`}
      </Button>
    </form>
  );
}

function EditRolePermissionModal({ roleItem, onSave }) {
  const [displayName, setDisplayName] = useState(roleItem.displayName || '');
  const [summary, setSummary] = useState(roleItem.summary || '');
  const [allowed, setAllowed] = useState(() => roleItem.allowedPermissions || []);
  const [restricted, setRestricted] = useState(() => roleItem.restrictedPermissions || []);
  const [newAllowed, setNewAllowed] = useState('');
  const [newRestricted, setNewRestricted] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const catalog = useMemo(() => {
    const base = [...(PERMISSION_CATALOG[roleItem.role] || []), ...allowed];
    return Array.from(new Set(base.filter(Boolean)));
  }, [roleItem.role, allowed]);

  const toggleAllowed = (perm) => {
    setAllowed((prev) => (prev.includes(perm) ? prev.filter((p) => p !== perm) : [...prev, perm]));
  };

  const addAllowed = () => {
    const clean = newAllowed.trim();
    if (!clean) return;
    if (!allowed.includes(clean)) setAllowed((prev) => [...prev, clean]);
    setNewAllowed('');
  };

  const addRestricted = () => {
    const clean = newRestricted.trim();
    if (!clean) return;
    if (!restricted.includes(clean)) setRestricted((prev) => [...prev, clean]);
    setNewRestricted('');
  };

  const removeRestricted = (item) => {
    setRestricted((prev) => prev.filter((r) => r !== item));
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!displayName.trim()) return setError('Vui lòng nhập tên hiển thị vai trò.');
    if (!summary.trim()) return setError('Vui lòng nhập mô tả phạm vi vai trò.');
    if (allowed.length === 0) return setError('Vai trò phải có ít nhất 1 quyền được phép.');
    setBusy(true);
    try {
      await onSave(roleItem.role, {
        displayName: displayName.trim(),
        portal: roleItem.portal || 'Web Portal',
        summary: summary.trim(),
        allowedPermissions: allowed,
        restrictedPermissions: restricted,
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

      <div className="section-divider">Danh sách Quyền hạn được cấp phép ({allowed.length})</div>
      <div className="perm-box">
        {catalog.map((perm) => {
          const checked = allowed.includes(perm);
          return (
            <label key={perm} className={`perm-check ${checked ? 'on' : ''}`}>
              <input type="checkbox" checked={checked} onChange={() => toggleAllowed(perm)} />
              <span>{perm}</span>
            </label>
          );
        })}
        <div className="row">
          <input
            placeholder="Nhập thêm quyền hạn mới cho vai trò này..."
            value={newAllowed}
            onChange={(e) => setNewAllowed(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault();
                addAllowed();
              }
            }}
          />
          <Button variant="outline" className="lg" icon="add" onClick={addAllowed}>Thêm quyền</Button>
        </div>
      </div>

      <div className="section-divider">Giới hạn bảo mật & Phạm vi bị chặn ({restricted.length})</div>
      <div className="perm-box">
        {restricted.map((item) => (
          <div className="row between" key={item} style={{ background: '#fff', padding: '6px 10px', borderRadius: 8, border: '1px solid var(--line)' }}>
            <span style={{ fontSize: 13 }}>{item}</span>
            <button type="button" className="link danger-text" onClick={() => removeRestricted(item)}>Xóa</button>
          </div>
        ))}
        <div className="row">
          <input
            placeholder="Thêm quy tắc giới hạn quyền truy cập..."
            value={newRestricted}
            onChange={(e) => setNewRestricted(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') {
                e.preventDefault();
                addRestricted();
              }
            }}
          />
          <Button variant="outline" className="lg" icon="add" onClick={addRestricted}>Thêm giới hạn</Button>
        </div>
      </div>

      <Button type="submit" variant="primary" icon="save" className="block big" disabled={busy}>
        {busy ? 'Đang lưu cấu hình...' : `Lưu phân quyền vai trò ${roleItem.role}`}
      </Button>
    </form>
  );
}

export function AdminHome() {
  const { accounts, rolePermissions, feedbacks, maintenances } = useStore();
  const countBy = (type) => accounts.filter((a) => (a.role || a.accountType) === type).length;
  const staffManagerTotal = countBy('MANAGER') + countBy('STAFF');
  const newFb = feedbacks.filter((f) => f.status === 'NEW').length;
  const latestMaint = maintenances[0];

  return (
    <Overview
      tag="Tổng quan quản trị Admin"
      tagTone="purple"
      title="Quản trị Tài khoản Staff/Manager, Phân quyền & Hạ tầng"
      text="Admin quản lý tài khoản nhân sự vận hành (Manager & Staff trực camera), cấu hình ma trận Vai trò & Quyền hạn (UC-43), bảo trì Server/AI và tiếp nhận phản hồi hệ thống trực tiếp trên MySQL."
      side={['Nhân sự Web vận hành', `${staffManagerTotal} tài khoản`, `${countBy('MANAGER')} Manager · ${countBy('STAFF')} Staff`, 'ok-text']}
      stats={[
        ['Staff & Manager', staffManagerTotal, `${countBy('MANAGER')} Manager · ${countBy('STAFF')} Staff`, 'manage_accounts', 'teal', '', 'ok-text'],
        ['Vai trò & Phân quyền', rolePermissions.length || 5, 'Ma trận RBAC lưu trên MySQL', 'verified_user', 'purple', '', 'ok-text'],
        ['Tác vụ bảo trì', maintenances.length, latestMaint ? formatDateTime(latestMaint.performedAt) : 'Hệ thống ổn định', 'dns', 'green', 'ok-text'],
        ['Feedback AI & System', feedbacks.length, `${newFb} phản hồi chờ ghi nhận`, 'reviews', 'orange', newFb > 0 ? 'warn-text' : 'ok-text'],
      ]}
      panels={[
        {
          title: 'Quản lý Staff & Manager (UC-43)',
          icon: 'manage_accounts',
          badge: `${staffManagerTotal} nhân sự`,
          tone: 'teal',
          to: '/admin/accounts',
          link: 'Mở Quản lý tài khoản',
          rows: [
            ['Manager điều phối', `${countBy('MANAGER')} tài khoản`],
            ['Monitoring Staff trực camera', `${countBy('STAFF')} tài khoản`, 'ok-text'],
            ['Tổng tài khoản toàn hệ thống', `${accounts.length} tài khoản`],
          ],
        },
        {
          title: 'Vai trò & Quyền hạn (UC-43)',
          icon: 'verified_user',
          badge: 'RBAC MySQL',
          tone: 'purple',
          to: '/admin/roles',
          link: 'Chỉnh sửa Vai trò & Quyền',
          rows: [
            ['Quyền Manager', 'Quản lý Elder/SĐT khẩn (UC-05), Staff & Ca trực'],
            ['Quyền Staff', 'Trực Camera AI, xác minh SOS & gọi 115'],
            ['Tùy biến quyền', 'Hỗ trợ sửa theo vai trò & từng tài khoản', 'ok-text'],
          ],
        },
        {
          title: 'Server, API & Feedback AI',
          icon: 'dns',
          badge: `${maintenances.length} log`,
          tone: 'green',
          to: '/admin/maintenance',
          link: 'Mở Bảo trì Server & API',
          rows: [
            ['AI Engine & Stream Server', 'Online · Đồng bộ MySQL', 'ok-text'],
            ['Nhật ký bảo trì', `${maintenances.length} bản ghi`],
            ['Feedback chờ ghi nhận', `${newFb} phản hồi mới`, newFb > 0 ? 'warn-text' : 'ok-text'],
          ],
        },
      ]}
    />
  );
}

export function Accounts() {
  const {
    accounts,
    rolePermissions,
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
      title: 'Tạo tài khoản Staff / Manager mới (UC-43)',
      className: 'modal-wide',
      content: (
        <StaffManagerAccountModal
          existing={initialRole === 'MANAGER' ? null : undefined}
          key={`create-${initialRole}-${Date.now()}`}
          rolePermissions={rolePermissions}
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
      title: `Chỉnh sửa tài khoản & phân quyền: ${acc.fullName}`,
      className: 'modal-wide',
      content: (
        <StaffManagerAccountModal
          key={`${getRole(acc)}-${acc.id}`}
          existing={acc}
          rolePermissions={rolePermissions}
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
        title="Quản lý Tài khoản Staff & Manager (UC-43)"
        sub="Tạo mới, chỉnh sửa thông tin, chuyển đổi vai trò (Staff ↔ Manager), tùy biến quyền hạn và khóa/mở khóa tài khoản trực tiếp trên MySQL"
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
            <small>Quản lý hồ sơ Elder, Staff & Thiết bị</small>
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
            <small>{countBy('ELDER') + countBy('FAMILY_MEMBER')} User · {countBy('CAREGIVER')} Người chăm sóc</small>
          </div>
          <span className="square lg green"><Icon name="groups" size={22} /></span>
        </div>
      </div>

      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="manage_accounts" size={20} />Danh sách tài khoản & quyền truy cập</h2>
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
              ['ELDER', `Người cao tuổi (${countBy('ELDER')})`],
              ['FAMILY_MEMBER', `Gia đình (${countBy('FAMILY_MEMBER')})`],
              ['CAREGIVER', `Người chăm sóc (${countBy('CAREGIVER')})`],
            ]}
          />
        </div>
        <Table
          head={['Họ tên & Số điện thoại', 'Vai trò', 'Ca trực / Quyền hạn được cấp', 'Ngày tạo', 'Trạng thái', 'Thao tác']}
          empty={loading ? 'Đang tải danh sách tài khoản từ MySQL...' : 'Không tìm thấy tài khoản phù hợp.'}
        >
          {pagedList.map((a) => {
            const r = getRole(a);
            const key = `${r}-${a.id}`;
            const isLocked = a.locked || a.status === 'LOCKED' || a.status === 'INACTIVE';
            const isAdmin = r === 'ADMIN';
            const perms = Array.isArray(a.permissions) && a.permissions.length
              ? a.permissions
              : (r === 'STAFF' || r === 'MANAGER' ? defaultRolePerms(r, rolePermissions) : []);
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
                <td style={{ maxWidth: 320 }}>
                  {r === 'STAFF' && (
                    <div className="row tight wrap" style={{ marginBottom: 4 }}>
                      {shiftMeta && <Badge tone={shiftMeta.tone}>{shiftMeta.label}</Badge>}
                      {a.monitoringZone && <small>{a.monitoringZone}</small>}
                    </div>
                  )}
                  {perms.length > 0 ? (
                    <div className="chip-list">
                      <span className="mini-chip">{perms.length} quyền hạn</span>
                      <small style={{ width: '100%' }}>
                        {perms.slice(0, 2).join(' · ')}
                        {perms.length > 2 ? ` (+${perms.length - 2} quyền khác)` : ''}
                      </small>
                    </div>
                  ) : (
                    <small>{isAdmin ? 'Toàn quyền quản trị hệ thống' : 'Quyền chuẩn ứng dụng Mobile'}</small>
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
                        {r === 'STAFF' || r === 'MANAGER' ? 'Sửa & Phân quyền' : 'Chỉnh sửa'}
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
  const [filter, setFilter] = useState('WEB_OPS');

  const countAccounts = (roleCode) => {
    if (roleCode === 'FAMILY_MEMBER') {
      return accounts.filter((a) => (a.role || a.accountType) === 'FAMILY_MEMBER' || (a.role || a.accountType) === 'ELDER').length;
    }
    return accounts.filter((a) => (a.role || a.accountType) === roleCode).length;
  };

  const roles = (rolePermissions || []).filter((item) => {
    const tabOk =
      filter === 'all'
        ? true
        : filter === 'WEB_OPS'
          ? item.role === 'MANAGER' || item.role === 'STAFF' || item.role === 'ADMIN'
          : item.portal === 'Mobile App';
    return tabOk && match(item.role, item.displayName, item.portal, item.summary, ...(item.allowedPermissions || []));
  });

  const openEditRole = (roleItem) => {
    setModal({
      title: `Chỉnh sửa Vai trò & Quyền hạn: ${roleItem.displayName}`,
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
        title="Quản lý Vai trò & Phân quyền Hệ thống (UC-43)"
        sub="Xem và chỉnh sửa bộ quyền hạn chuẩn của Manager, Monitoring Staff và các vai trò hệ thống lưu trực tiếp trong bảng role_permissions"
      >
        <div className="row wrap">
          <Tabs
            value={filter}
            onChange={setFilter}
            items={[
              ['WEB_OPS', 'Staff, Manager & Admin (Web)'],
              ['all', `Tất cả vai trò (${rolePermissions.length})`],
              ['MOBILE', 'Mobile App'],
            ]}
          />
          <Link to="/admin/accounts" className="btn primary lg">
            <Icon name="manage_accounts" size={16} />
            Quản lý tài khoản Staff / Manager
          </Link>
        </div>
      </PageHead>

      {!roles.length && (
        <div className="card empty">Đang tải ma trận phân quyền từ Backend MySQL...</div>
      )}

      <div className="grid-2 start">
        {roles.map((r) => {
          const editable = r.role !== 'ADMIN' && r.editable !== false;
          const accCount = countAccounts(r.role);
          return (
            <section className="card role-card" key={r.role}>
              <div className="row between wrap">
                <div className="row tight">
                  <Badge tone={roleTone[r.role] || 'teal'}>{r.role}</Badge>
                  <Badge tone={r.portal === 'Web Portal' ? 'blue' : 'green'}>{r.portal}</Badge>
                  <Badge tone="gray">{accCount} tài khoản</Badge>
                </div>
                {editable ? (
                  <Button variant="primary" icon="edit_note" onClick={() => openEditRole(r)}>
                    Chỉnh sửa quyền vai trò
                  </Button>
                ) : (
                  <Badge tone="purple">Quyền quản trị gốc</Badge>
                )}
              </div>

              <div>
                <h2 style={{ fontSize: 17 }}>{r.displayName}</h2>
                <p className="muted" style={{ marginTop: 4 }}>{r.summary}</p>
              </div>

              <div>
                <small className="strong ok-text" style={{ marginBottom: 4 }}>
                  Quyền hạn được cấp phép ({r.allowedPermissions?.length || 0})
                </small>
                <ul className="role-list">
                  {(r.allowedPermissions || []).map((perm) => (
                    <li key={perm}>{perm}</li>
                  ))}
                </ul>
              </div>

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

  const trigger = async (serverModule, actionTitle, status = 'COMPLETED', technicalLog = '') => {
    const key = `${serverModule}-${actionTitle}`;
    setBusy(key);
    try {
      await runMaintenance({ serverModule, actionTitle, status, technicalLog });
    } catch (err) {
      notify(err.message || 'Không thể ghi nhận tác vụ bảo trì.');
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
      badge: 'Ổn định',
      text: 'Cơ sở dữ liệu elder_care_db (27 bảng)',
      actions: [['Sao lưu & Kiểm tra Schema', 'COMPLETED', 'Manual database integrity backup logged']],
    },
  ];

  const logs = maintenances.filter((l) => match(l.serverModule, l.actionTitle, l.status, l.technicalLog));

  return (
    <>
      <PageHead
        title="Thao tác Bảo trì Server & Cụm API AI"
        sub="Ghi nhận kiểm tra sức khỏe dịch vụ, khởi động lại module và lưu nhật ký trực tiếp vào bảng server_maintenances"
      >
        <Button
          variant="primary"
          icon="build"
          className="lg"
          disabled={Boolean(busy)}
          onClick={() =>
            trigger('WEB_PORTAL', 'Kiểm tra toàn bộ hệ thống & API', 'COMPLETED', 'Full health check from Admin Portal')
          }
        >
          {busy ? 'Đang ghi nhận...' : 'Kiểm tra Server & API'}
        </Button>
      </PageHead>

      <div className="grid-3">
        {apis.map((api) => (
          <section className="card api" key={api.module}>
            <div className="row between"><b>{api.name}</b><Badge tone="green">{api.badge}</Badge></div>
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
                  {idx === 0 && api.actions.length > 1 ? 'Kiểm tra / Restart' : idx === 1 ? 'Bảo trì' : 'Sao lưu ngay'}
                </Button>
              ))}
            </div>
          </section>
        ))}
      </div>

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

export function AiFeedback() {
  const { feedbacks, acknowledgeFb, match, notify } = useStore();
  const [tab, setTab] = useState('all');
  const [busyId, setBusyId] = useState(null);

  const list = feedbacks.filter(
    (f) => (tab === 'all' || f.category === tab) && match(f.category, f.senderType, f.content, f.status),
  );

  const handleAck = async (id) => {
    setBusyId(id);
    try {
      await acknowledgeFb(id);
    } catch (err) {
      notify(err.message || 'Không thể ghi nhận phản hồi.');
    } finally {
      setBusyId(null);
    }
  };

  return (
    <>
      <PageHead
        title="Thao tác Ghi nhận Feedback về AI & Hệ thống"
        sub="Tiếp nhận đánh giá về Đồng hồ AI, Camera AI và Hạ tầng hệ thống từ bảng feedbacks"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${feedbacks.length})`],
            ['AI', `AI (${feedbacks.filter((f) => f.category === 'AI').length})`],
            ['SYSTEM', `Hệ thống (${feedbacks.filter((f) => f.category === 'SYSTEM').length})`],
          ]}
        />
      </PageHead>
      {!list.length && <div className="card empty">Chưa có phản hồi AI / Hệ thống nào trong CSDL.</div>}
      <div className="grid-2 start">
        {list.map((f) => {
          const isDone = f.status !== 'NEW';
          return (
            <article className="card feedback" key={f.id}>
              <div className="row between">
                <b>Feedback · {f.category}</b>
                <Badge tone={isDone ? 'green' : 'orange'}>{isDone ? `Đã ghi nhận (${f.status})` : 'Chờ ghi nhận'}</Badge>
              </div>
              <p>"{f.content}"</p>
              <small>Người gửi: {f.senderType} · {formatDateTime(f.createdAt)}</small>
              <div className="card-actions">
                {isDone ? (
                  <b className="ok-text saved">Đã lưu trạng thái {f.status}</b>
                ) : (
                  <Button variant="primary" disabled={busyId === f.id} onClick={() => handleAck(f.id)}>
                    {busyId === f.id ? 'Đang lưu...' : 'Ghi nhận phản hồi'}
                  </Button>
                )}
              </div>
            </article>
          );
        })}
      </div>
    </>
  );
}

const defaults = {
  name: 'CareNest — Cổng Quản trị & Trực Camera',
  lang: 'Tiếng Việt (UTC+07:00)',
  refresh: true,
  maintain: false,
  fall: true,
  family: true,
  auto: true,
  threshold: '88% (Khuyên dùng)',
  twoFa: true,
  log: true,
};

function loadSettings() {
  try { return { ...defaults, ...JSON.parse(localStorage.getItem('carenest.settings')) }; } catch { return defaults; }
}

export function Settings() {
  const { authSession, session, notify, match } = useStore();
  const [s, setS] = useState(loadSettings);
  const user = session?.user || {};
  const adminPhone = authSession?.phone || user.phone || '0901000111';
  const set = (k, v) => setS((x) => ({ ...x, [k]: v }));
  const save = () => {
    try { localStorage.setItem('carenest.settings', JSON.stringify(s)); notify('Đã lưu cấu hình giao diện trên trình duyệt.'); }
    catch { notify('Trình duyệt không cho phép lưu cấu hình.'); }
  };
  const row = (k, title, text, options) => match(title, text) && (
    <div className="setting" key={k}>
      <div><b>{title}</b><small>{text}</small></div>
      {options
        ? <select value={s[k]} onChange={(e) => set(k, e.target.value)} aria-label={title}>{options.map((o) => <option key={o}>{o}</option>)}</select>
        : <button type="button" role="switch" aria-checked={s[k]} aria-label={title} className={`switch ${s[k] ? 'on' : ''}`} onClick={() => set(k, !s[k])} />}
    </div>
  );

  return (
    <>
      <PageHead title="Cài đặt Web & Hệ thống" sub="Cấu hình cổng vận hành Web và thông tin phiên quản trị hiện tại">
        <Button variant="primary" icon="save" className="lg" onClick={save}>Lưu cấu hình</Button>
      </PageHead>
      <div className="settings-grid">
        <div className="stack">
          <section className="card">
            <div className="card-head"><h2><Icon name="language" size={20} />Cấu hình chung cổng Web</h2></div>
            <div className="grid-2 form">
              <label>Tên hiển thị cổng Web<input value={s.name} onChange={(e) => set('name', e.target.value)} /></label>
              <label>Ngôn ngữ & Múi giờ mặc định<select value={s.lang} onChange={(e) => set('lang', e.target.value)}><option>Tiếng Việt (UTC+07:00)</option><option>English (UTC+07:00)</option></select></label>
            </div>
            {row('refresh', 'Tự động làm mới màn hình trực Camera Staff', 'Đồng bộ trạng thái Camera AI và cảnh báo SOS')}
            {row('maintain', 'Chế độ bảo trì cổng Web', 'Hiển thị thông báo bảo trì khi nâng cấp hệ thống')}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="smart_toy" size={20} />Luồng Cảnh báo AI & Điều phối</h2><Badge tone="green">API Backend đang kết nối</Badge></div>
            {row('fall', 'Đẩy cảnh báo té ngã / đột quỵ về trạm Staff', 'Hiển thị luồng SOS ngay khi phát hiện sự cố')}
            {row('family', 'Gửi cảnh báo song song về App Family Member', 'Đồng bộ tới người thân khi Đồng hồ hoặc Camera AI báo khẩn')}
            {row('auto', 'Tự động phân công ca Người chăm sóc dịch vụ ngoài', 'Tự động chia ca theo khu vực')}
            {row('threshold', 'Ngưỡng độ tin cậy tối thiểu của Camera AI', 'Giảm báo động giả trước khi gửi cảnh báo', ['80%', '88% (Khuyên dùng)', '95%'])}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="verified_user" size={20} />Bảo mật & Quyền riêng tư Web</h2></div>
            {row('twoFa', 'Xác thực 2 bước (2FA) cho Admin & Manager', 'Yêu cầu mã OTP khi đăng nhập từ thiết bị lạ')}
            {row('log', 'Ghi nhật ký xem Camera gia đình', 'Lưu lại mã Staff và thời gian mở luồng Camera')}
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
            </div>
          </section>
        </div>
      </div>
    </>
  );
}
