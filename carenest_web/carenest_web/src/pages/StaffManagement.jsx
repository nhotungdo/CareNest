import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import { SHIFT_TYPES } from '../data/constants.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import { useStore } from '../store.jsx';

const SKILL_PRESETS = [
  'Giám sát Camera AI',
  'Sơ cấp cứu đột quỵ',
  'Điều phối cấp cứu 115',
  'Xử lý té ngã khẩn cấp',
  'Trực đêm 24/7',
];

const EMPTY_FORM = {
  staffCode: '',
  fullName: '',
  phone: '',
  backupPhone: '',
  password: '',
  shiftPreference: 'AFTERNOON',
  clusterName: '',
  skills: 'Giám sát Camera AI, Điều phối cấp cứu 115',
  maxConcurrentElders: 10,
  notes: '',
  dutyStatus: 'OFFLINE',
};

// Bật/tắt một kỹ năng gợi ý trong chuỗi kỹ năng phân tách bởi dấu phẩy của Staff
function toggleSkillPreset(currentSkills, preset) {
  const parts = String(currentSkills || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
  const exists = parts.some((s) => s.toLowerCase() === preset.toLowerCase());
  const next = exists
    ? parts.filter((s) => s.toLowerCase() !== preset.toLowerCase())
    : [...parts, preset];
  return next.join(', ');
}

// Trang danh sách & tạo mới Nhân viên Trực ca (UC-37)
export function StaffList() {
  const { staffs, shifts, families, loading, match, createStaff, toggleStaffDuty, notify } = useStore();
  const navigate = useNavigate();
  const [tab, setTab] = useState('all');
  const [shiftFilter, setShiftFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(5);
  const [showCreate, setShowCreate] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [error, setError] = useState('');

  const onlineCount = staffs.filter((s) => s.dutyStatus === 'ONLINE' && s.accountStatus === 'ACTIVE').length;
  const lockedCount = staffs.filter((s) => s.accountStatus === 'LOCKED').length;
  const activeShiftsCount = shifts.filter((s) => s.status === 'ACTIVE').length;

  const list = staffs.filter((s) => {
    if (tab === 'online' && !(s.dutyStatus === 'ONLINE' && s.accountStatus === 'ACTIVE')) return false;
    if (tab === 'offline' && !(s.dutyStatus === 'OFFLINE' && s.accountStatus === 'ACTIVE')) return false;
    if (tab === 'locked' && s.accountStatus !== 'LOCKED') return false;
    if (shiftFilter !== 'ALL' && s.shiftPreference !== shiftFilter) return false;
    return match(s.fullName, s.staffCode, s.phone, s.backupPhone, s.clusterName, s.skills, s.notes);
  });

  const totalPages = Math.max(1, Math.ceil(list.length / pageSize));
  const safePage = Math.min(page, totalPages);
  const pagedList = list.slice((safePage - 1) * pageSize, safePage * pageSize);

  // Xử lý submit biểu mẫu tạo mới hồ sơ Monitoring Staff và hiển thị lỗi nếu trùng mã/SĐT
  const handleCreate = async (e) => {
    e.preventDefault();
    setError('');
    try {
      await createStaff(form);
      setForm(EMPTY_FORM);
      setShowCreate(false);
    } catch (err) {
      setError(err.message || 'Không thể tạo nhân viên.');
    }
  };

  // Xử lý bật/tắt trạng thái đang trực (Online/Offline) trực tiếp trên từng dòng danh sách
  const handleToggleDuty = async (staff) => {
    try {
      await toggleStaffDuty(staff.id);
    } catch (err) {
      notify(err.message);
    }
  };

  return (
    <>
      <PageHead
        title="Quản lý Nhân viên Trực ca"
        sub="Quản lý hồ sơ Staff trực Camera AI, trạng thái trực ca (Online/Offline) và phạm vi theo dõi"
      >
        <div className="row">
          <Link to="/manager/shifts" className="btn outline lg">
            <Icon name="calendar_month" size={16} />
            Lịch ca trực
          </Link>
          <Button
            variant="primary"
            icon={showCreate ? 'close' : 'person_add'}
            className="lg"
            onClick={() => {
              setShowCreate((v) => !v);
              setError('');
            }}
          >
            {showCreate ? 'Đóng biểu mẫu' : 'Thêm Staff mới'}
          </Button>
        </div>
      </PageHead>

      <div className="grid-4">
        <div className="card stat">
          <div>
            <small>Tổng nhân viên trực</small>
            <strong>{staffs.length}</strong>
            <small className="ok-text">{staffs.length - lockedCount} đang hoạt động</small>
          </div>
          <span className="square lg teal"><Icon name="badge" size={22} /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Đang trực (Online)</small>
            <strong>{onlineCount}</strong>
            <small className="ok-text">Sẵn sàng nhận cảnh báo</small>
          </div>
          <span className="square lg green"><Icon name="sensors" size={22} /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Ca đang vận hành</small>
            <strong>{activeShiftsCount}</strong>
            <small>Theo lịch ca hôm nay</small>
          </div>
          <span className="square lg blue"><Icon name="schedule" size={22} /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Tài khoản bị khóa</small>
            <strong>{lockedCount}</strong>
            <small className={lockedCount ? 'warn-text' : ''}>
              {lockedCount ? 'Không thể gán ca' : 'Tất cả sẵn sàng'}
            </small>
          </div>
          <span className="square lg orange"><Icon name="lock" size={22} /></span>
        </div>
      </div>

      {showCreate && (
        <section className="card">
          <div className="card-head">
            <h2><Icon name="person_add" size={20} />Tạo hồ sơ Staff mới</h2>
            <Badge tone="teal">Tạo mới Staff</Badge>
          </div>
          <form className="form" onSubmit={handleCreate}>
            {error && <div className="alert-banner danger"><Icon name="error" size={18} />{error}</div>}
            <small className="strong">1. Thông tin tài khoản & ca trực</small>
            <div className="grid-2">
              <label>
                Họ và tên *
                <input
                  placeholder="VD: Đỗ Hoàng Long"
                  value={form.fullName}
                  onChange={(e) => setForm({ ...form, fullName: e.target.value })}
                  required
                />
              </label>
              <label>
                Số điện thoại đăng nhập *
                <input
                  placeholder="0911223445"
                  value={form.phone}
                  onChange={(e) => setForm({ ...form, phone: e.target.value })}
                  required
                />
              </label>
              <label>
                Mật khẩu đăng nhập
                <input
                  type="password"
                  placeholder="Để trống mặc định: 12345678"
                  value={form.password}
                  onChange={(e) => setForm({ ...form, password: e.target.value })}
                />
              </label>
              <label>
                Ca trực mặc định *
                <select
                  value={form.shiftPreference}
                  onChange={(e) => setForm({ ...form, shiftPreference: e.target.value })}
                >
                  {Object.values(SHIFT_TYPES).map((sh) => (
                    <option key={sh.code} value={sh.code}>
                      {sh.label} ({sh.start} – {sh.end})
                    </option>
                  ))}
                </select>
              </label>
            </div>

            <small className="strong" style={{ marginTop: 4 }}>2. Thông tin nghiệp vụ giám sát & ứng biến sự cố</small>
            <div className="grid-2">
              <label>
                Mã nhân viên trực
                <input
                  placeholder="VD: STF-05 (để trống hệ thống tự sinh)"
                  value={form.staffCode}
                  onChange={(e) => setForm({ ...form, staffCode: e.target.value })}
                />
              </label>
              <label>
                Cụm Camera / Địa bàn phụ trách *
                <input
                  placeholder="VD: Cụm Camera Cầu Giấy – Ba Đình"
                  value={form.clusterName}
                  onChange={(e) => setForm({ ...form, clusterName: e.target.value })}
                  required
                />
              </label>
              <label>
                SĐT khẩn cấp / dự phòng (bàn giao ca)
                <input
                  placeholder="VD: 0988111222 (khác SĐT chính)"
                  value={form.backupPhone}
                  onChange={(e) => setForm({ ...form, backupPhone: e.target.value })}
                />
              </label>
              <label>
                Hạn mức hộ giám sát tối đa / ca (1–50) *
                <input
                  type="number"
                  min={1}
                  max={50}
                  value={form.maxConcurrentElders}
                  onChange={(e) => setForm({ ...form, maxConcurrentElders: e.target.value })}
                  required
                />
              </label>
            </div>
            <label>
              Kỹ năng & chứng chỉ ứng biến khẩn cấp *
              <input
                placeholder="VD: Sơ cấp cứu đột quỵ, Điều phối 115, Giám sát Camera AI"
                value={form.skills}
                onChange={(e) => setForm({ ...form, skills: e.target.value })}
                required
              />
              <div className="row wrap tight" style={{ marginTop: 6 }}>
                {SKILL_PRESETS.map((preset) => {
                  const active = String(form.skills || '').toLowerCase().includes(preset.toLowerCase());
                  return (
                    <button
                      type="button"
                      key={preset}
                      className={`btn ${active ? 'primary' : 'outline'}`}
                      style={{ fontSize: 12, padding: '4px 10px' }}
                      onClick={() => setForm({ ...form, skills: toggleSkillPreset(form.skills, preset) })}
                    >
                      {active ? '✓ ' : '+ '}
                      {preset}
                    </button>
                  );
                })}
              </div>
            </label>
            <label>
              Ghi chú nghiệp vụ & phương án bàn giao ca
              <input
                placeholder="VD: Nắm rõ tuyến BV Bạch Mai / 115 Cầu Giấy, nhận bàn giao ca đêm từ STF-01"
                value={form.notes}
                onChange={(e) => setForm({ ...form, notes: e.target.value })}
              />
            </label>
            <div className="row right">
              <Button variant="outline" className="lg" onClick={() => setShowCreate(false)}>Hủy</Button>
              <Button type="submit" variant="primary" icon="save" className="lg">Lưu hồ sơ Staff</Button>
            </div>
          </form>
        </section>
      )}

      <div className="card flush">
        <div className="card-head pad">
          <Tabs
            value={tab}
            onChange={(nextTab) => {
              setTab(nextTab);
              setPage(1);
            }}
            items={[
              ['all', `Tất cả (${staffs.length})`],
              ['online', `Đang trực (${onlineCount})`],
              ['offline', `Nghỉ ca (${staffs.length - onlineCount - lockedCount})`],
              ['locked', `Đã khóa (${lockedCount})`],
            ]}
          />
          <div className="row tight">
            <select
              className="compact-select"
              value={shiftFilter}
              onChange={(e) => {
                setShiftFilter(e.target.value);
                setPage(1);
              }}
              aria-label="Lọc theo ca mặc định"
            >
              <option value="ALL">Mọi ca trực</option>
              {Object.values(SHIFT_TYPES).map((sh) => (
                <option key={sh.code} value={sh.code}>{sh.label}</option>
              ))}
            </select>
          </div>
        </div>

        <Table
          head={['Nhân viên & Mã', 'Liên hệ & Cụm trực', 'Ca ưu tiên', 'Hộ được giao', 'Trạng thái trực', 'Thao tác']}
          empty={loading ? 'Đang tải danh sách nhân viên từ máy chủ...' : 'Không tìm thấy nhân viên phù hợp.'}
        >
          {pagedList.map((s) => {
            const shiftMeta = SHIFT_TYPES[s.shiftPreference] || SHIFT_TYPES.AFTERNOON;
            const assigned = getAssignedElderlyForStaff(s.id, shifts, families);
            const isOnline = s.dutyStatus === 'ONLINE' && s.accountStatus === 'ACTIVE';
            return (
              <tr key={s.id}>
                <td>
                  <div className="row">
                    <Avatar letter={s.letter} tone={s.tone} />
                    <div>
                      <b>{s.fullName} <span className="muted-code">({s.staffCode})</span></b>
                      <small>{s.skills}</small>
                    </div>
                  </div>
                </td>
                <td>
                  <b>{s.phone}</b>
                  <small>
                    {s.clusterName}
                    {s.backupPhone ? ` · Dự phòng: ${s.backupPhone}` : ''}
                  </small>
                </td>
                <td>
                  <Badge tone={shiftMeta.tone}>{shiftMeta.label}</Badge>
                  <small>{shiftMeta.start} – {shiftMeta.end}</small>
                </td>
                <td>
                  <b className={assigned.length >= (s.maxConcurrentElders || 10) ? 'warn-text' : ''}>
                    {assigned.length} / {s.maxConcurrentElders || 10} hộ
                  </b>
                  <small>{assigned.length ? assigned.map((e) => e.cam).join(', ') : 'Chưa gán ca'}</small>
                </td>
                <td>
                  <div className="row tight">
                    {s.accountStatus === 'LOCKED' ? (
                      <Badge tone="red">Tài khoản khóa</Badge>
                    ) : (
                      <>
                        <button
                          type="button"
                          className={`switch ${isOnline ? 'on' : ''}`}
                          onClick={() => handleToggleDuty(s)}
                          aria-label={`Đổi trạng thái trực của ${s.fullName}`}
                          title={isOnline ? 'Đang trực (bấm để chuyển nghỉ ca)' : 'Nghỉ ca (bấm để bật trực)'}
                        />
                        <Badge tone={isOnline ? 'green' : 'orange'}>
                          {isOnline ? 'Đang trực' : 'Nghỉ ca'}
                        </Badge>
                      </>
                    )}
                  </div>
                </td>
                <td>
                  <div className="row tight right">
                    <Button variant="outline" icon="edit" onClick={() => navigate(`/manager/staffs/${s.id}`)}>
                      Hồ sơ & Sửa
                    </Button>
                  </div>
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
          label="nhân viên"
        />
      </div>
    </>
  );
}

// Trang chi tiết hồ sơ nhân viên trực ca (/manager/staffs/:id)
export function StaffProfile() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { staffs, shifts, families, loading, updateStaff, toggleStaffDuty, toggleStaffAccount, notify } = useStore();
  const staff = staffs.find((s) => s.id === id);

  if (!staff) {
    return (
      <div className="card empty">
        <p>{loading ? 'Đang tải hồ sơ nhân viên từ máy chủ...' : 'Không tìm thấy hồ sơ nhân viên.'}</p>
        {!loading && (
          <div style={{ marginTop: 12 }}>
            <Button variant="primary" onClick={() => navigate('/manager/staffs')}>Quay lại danh sách Staff</Button>
          </div>
        )}
      </div>
    );
  }

  return (
    <StaffProfileEditor
      key={staff.id}
      staff={staff}
      shifts={shifts}
      families={families}
      navigate={navigate}
      updateStaff={updateStaff}
      toggleStaffDuty={toggleStaffDuty}
      toggleStaffAccount={toggleStaffAccount}
      notify={notify}
    />
  );
}

// Form chỉnh sửa hồ sơ, trạng thái trực và khóa/mở tài khoản nhân viên
function StaffProfileEditor({ staff, shifts, families, navigate, updateStaff, toggleStaffDuty, toggleStaffAccount, notify }) {
  const [form, setForm] = useState(() => ({
    staffCode: staff.staffCode || '',
    fullName: staff.fullName || '',
    phone: staff.phone || '',
    backupPhone: staff.backupPhone || '',
    shiftPreference: staff.shiftPreference || 'AFTERNOON',
    clusterName: staff.clusterName || '',
    skills: staff.skills || '',
    maxConcurrentElders: staff.maxConcurrentElders || 10,
    notes: staff.notes || '',
  }));
  const [error, setError] = useState('');

  const myShifts = shifts.filter((s) => s.staffId === staff.id);
  const assignedElderly = getAssignedElderlyForStaff(staff.id, shifts, families);
  const isOnline = staff.dutyStatus === 'ONLINE' && staff.accountStatus === 'ACTIVE';

  // Lưu các thay đổi thông tin hồ sơ nhân viên sau khi chỉnh sửa
  // Lưu thay đổi thông tin nhân viên trực ca (PUT /api/v1/staffs/{id})
  const handleSave = async (e) => {
    e.preventDefault();
    setError('');
    try {
      await updateStaff(staff.id, form);
    } catch (err) {
      setError(err.message || 'Cập nhật thất bại.');
    }
  };

  return (
    <>
      <PageHead
        title={`Hồ sơ Staff: ${staff.fullName} (${staff.staffCode})`}
        sub={`Tham gia từ ${staff.joinedAt} · Cập nhật thông tin cá nhân, ca trực mặc định và theo dõi hộ gia đình được gán`}
      >
        <div className="row">
          <Button variant="outline" icon="arrow_back" className="lg" onClick={() => navigate('/manager/staffs')}>
            Danh sách Staff
          </Button>
          <Link to="/manager/shifts" className="btn primary lg">
            <Icon name="calendar_month" size={16} />
            Phân ca trực
          </Link>
        </div>
      </PageHead>

      <div className="settings-grid">
        <section className="card">
          <div className="card-head">
            <h2><Icon name="manage_accounts" size={20} />Chỉnh sửa thông tin hồ sơ</h2>
            <Badge tone={staff.accountStatus === 'ACTIVE' ? 'green' : 'red'}>
              {staff.accountStatus === 'ACTIVE' ? 'Hoạt động' : 'Đã khóa'}
            </Badge>
          </div>
          <form className="form" onSubmit={handleSave}>
            {error && <div className="alert-banner danger"><Icon name="error" size={18} />{error}</div>}
            <div className="grid-2">
              <label>
                Họ và tên *
                <input value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} required />
              </label>
              <label>
                Mã nhân viên trực *
                <input value={form.staffCode} onChange={(e) => setForm({ ...form, staffCode: e.target.value })} required />
              </label>
              <label>
                Số điện thoại đăng nhập *
                <input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} required />
              </label>
              <label>
                SĐT khẩn cấp / dự phòng
                <input
                  placeholder="Khác SĐT đăng nhập chính"
                  value={form.backupPhone}
                  onChange={(e) => setForm({ ...form, backupPhone: e.target.value })}
                />
              </label>
              <label>
                Ca trực ưu tiên *
                <select value={form.shiftPreference} onChange={(e) => setForm({ ...form, shiftPreference: e.target.value })}>
                  {Object.values(SHIFT_TYPES).map((sh) => (
                    <option key={sh.code} value={sh.code}>{sh.label} ({sh.start} – {sh.end})</option>
                  ))}
                </select>
              </label>
              <label>
                Hạn mức hộ giám sát tối đa / ca (1–50) *
                <input
                  type="number"
                  min={1}
                  max={50}
                  value={form.maxConcurrentElders}
                  onChange={(e) => setForm({ ...form, maxConcurrentElders: e.target.value })}
                  required
                />
              </label>
              <label>
                Cụm Camera / Địa bàn phụ trách *
                <input value={form.clusterName} onChange={(e) => setForm({ ...form, clusterName: e.target.value })} required />
              </label>
              <label>
                Kỹ năng & chứng chỉ ứng biến *
                <input value={form.skills} onChange={(e) => setForm({ ...form, skills: e.target.value })} required />
              </label>
            </div>
            <label>
              Ghi chú nghiệp vụ & phương án bàn giao ca
              <input value={form.notes} onChange={(e) => setForm({ ...form, notes: e.target.value })} />
            </label>
            <div className="row right">
              <Button type="submit" variant="primary" icon="save" className="lg">Lưu thay đổi</Button>
            </div>
          </form>
        </section>

        <div className="stack">
          <section className="card side-card">
            <div className="row">
              <Avatar letter={staff.letter} tone={staff.tone} size={46} />
              <div>
                <b>{staff.fullName}</b>
                <small>{staff.staffCode} · {staff.clusterName}</small>
              </div>
            </div>
            <div className="setting">
              <div>
                <b>Trạng thái trực ca</b>
                <small>{isOnline ? 'Đang trực và nhận cảnh báo' : 'Đang nghỉ ca (Offline)'}</small>
              </div>
              <button
                type="button"
                className={`switch ${isOnline ? 'on' : ''}`}
                onClick={async () => {
                  try {
                    await toggleStaffDuty(staff.id);
                  } catch (err) {
                    notify(err.message);
                  }
                }}
                aria-label="Bật tắt trạng thái trực ca"
              />
            </div>
            <div className="setting">
              <div>
                <b>Trạng thái tài khoản</b>
                <small>{staff.accountStatus === 'ACTIVE' ? 'Cho phép đăng nhập & gán ca' : 'Tạm khóa, không thể gán ca mới'}</small>
              </div>
              <Button
                variant={staff.accountStatus === 'ACTIVE' ? 'danger-soft' : 'primary'}
                onClick={() => toggleStaffAccount(staff.id)}
              >
                {staff.accountStatus === 'ACTIVE' ? 'Khóa' : 'Mở khóa'}
              </Button>
            </div>
          </section>

          <section className="card side-card">
            <div className="card-head" style={{ marginBottom: 4 }}>
              <h2><Icon name="family_restroom" size={19} />Người cao tuổi đang phụ trách</h2>
              <Badge tone="teal">{assignedElderly.length} hộ</Badge>
            </div>
            {assignedElderly.length === 0 ? (
              <div className="info-box">Nhân viên này chưa có ca trực ACTIVE/SCHEDULED nào.</div>
            ) : (
              assignedElderly.map((el) => (
                <div className="line-item" key={el.id}>
                  <span>{el.name}</span>
                  <b>{el.cam} · {el.activeShift.shiftStart}–{el.activeShift.shiftEnd}</b>
                </div>
              ))
            )}
            <small style={{ marginTop: 4 }}>Tổng số ca đã lên lịch: <b>{myShifts.length} ca</b></small>
          </section>
        </div>
      </div>
    </>
  );
}
