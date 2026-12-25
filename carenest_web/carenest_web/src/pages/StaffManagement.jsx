import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import { SHIFT_TYPES } from '../data/constants.js';
import {
  formatAttendanceDateTime,
  formatAttendanceTime,
  formatDurationMinutes,
  listStaffAttendance,
  sourceLabelVi,
} from '../services/attendanceService.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import { useStore } from '../store.jsx';

const SKILL_PRESETS = [
  'Giám sát Smartwatch AI',
  'Sơ cấp cứu đột quỵ',
  'Điều phối cấp cứu 115',
  'Xử lý sự cố khẩn cấp',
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
  skills: 'Giám sát Smartwatch AI, Điều phối cấp cứu 115',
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

// Bộ chọn Hộ được giao dùng chung cho Modal (Danh sách Staff) và thẻ Bước 1 (Hồ sơ Staff)
function StaffElderAssignmentPicker({
  staff,
  families,
  staffs,
  maxCapOverride = null,
  onSave,
  onClose = null,
  savedCount = null,
  compact = false,
}) {
  const [selectedIds, setSelectedIds] = useState(() => [...(staff.assignedElderIds || [])]);
  const [query, setQuery] = useState('');
  const [saving, setSaving] = useState(false);
  const [err, setErr] = useState('');

  const maxCap = maxCapOverride || staff.maxConcurrentElders || 10;
  const locked = staff.accountStatus === 'LOCKED';
  const otherStaffByElder = useMemo(() => {
    const map = new Map();
    for (const s of staffs) {
      if (s.id === staff.id) continue;
      for (const eid of s.assignedElderIds || []) {
        if (!map.has(eid)) map.set(eid, []);
        map.get(eid).push(`${s.fullName} (${s.staffCode})`);
      }
    }
    return map;
  }, [staffs, staff.id]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return families.filter((f) => {
      const alreadyAssignedHere = (staff.assignedElderIds || []).includes(f.id);
      const assignedElsewhere = otherStaffByElder.get(f.id) || [];
      if (!alreadyAssignedHere && assignedElsewhere.length >= 2) return false;
      if (!q) return true;
      return [f.name, f.cam, f.address, f.phone, f.room]
        .filter(Boolean)
        .join(' ')
        .toLowerCase()
        .includes(q);
    });
  }, [families, query, staff.assignedElderIds, otherStaffByElder]);

  const toggle = (eid) => {
    setErr('');
    setSelectedIds((prev) => {
      if (prev.includes(eid)) return prev.filter((x) => x !== eid);
      if (prev.length >= maxCap) {
        setErr(`Vượt hạn mức tối đa ${maxCap} hộ của ${staff.fullName}.`);
        return prev;
      }
      return [...prev, eid];
    });
  };

  const handleSave = async () => {
    setErr('');
    setSaving(true);
    try {
      await onSave(staff.id, selectedIds);
      if (onClose) onClose();
    } catch (e) {
      setErr(e?.message || 'Không thể lưu hộ được giao.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="stack" style={{ gap: compact ? 10 : 12, flex: compact ? 1 : undefined }}>
      {!compact && (
        <div className="info-box row between wrap">
          <span>
            Bước 1: Chọn hộ được giao cho <b>{staff.fullName} ({staff.staffCode})</b>
          </span>
          <Badge tone={selectedIds.length >= maxCap ? 'orange' : 'teal'}>
            Đã chọn {selectedIds.length} / {maxCap} hộ
          </Badge>
        </div>
      )}
      {compact && (
        <div className="row between wrap">
          <small>
            Chọn các hộ mà <b>{staff.fullName}</b> quản lý giám sát, sau đó bấm lưu trước khi xếp ca.
          </small>
          <Badge tone={selectedIds.length >= maxCap ? 'orange' : 'teal'}>
            {selectedIds.length} / {maxCap} hộ
          </Badge>
        </div>
      )}
      {err && <div className="alert-banner danger"><Icon name="error" size={16} /><span>{err}</span></div>}
      <label className="picker-search">
        <Icon name="search" size={16} />
        <input
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Tìm tên người cao tuổi, địa chỉ, SĐT, mã Đồng hồ..."
        />
      </label>
      <div
        className="stack"
        style={{ gap: compact ? 6 : 8, maxHeight: compact ? 260 : 340, overflowY: 'auto', paddingRight: 4, flex: compact ? 1 : undefined }}
      >
        {filtered.length === 0 ? (
          <div className="info-box">Không tìm thấy hộ phù hợp hoặc các hộ đã đủ 2 Staff giám sát.</div>
        ) : (
          filtered.map((f) => {
            const checked = selectedIds.includes(f.id);
            const others = otherStaffByElder.get(f.id) || [];
            return (
              <label
                key={f.id}
                className={`elder-pick ${checked ? 'picked' : ''}`}
                style={{ padding: compact ? '8px 10px' : undefined, cursor: 'pointer' }}
              >
                <input type="checkbox" checked={checked} disabled={locked || saving} onChange={() => toggle(f.id)} />
                {!compact && <Avatar src={f.avatar} letter={f.letter} tone={f.tone} size={34} />}
                <div className="elder-info">
                  <div className="elder-card-top">
                    <b className="elder-name">{f.name}</b>
                    {others.length > 0 && (
                      <Badge tone="blue" title={others.join(', ')}>
                        +{others.length} Staff{compact ? '' : ' khác'}
                      </Badge>
                    )}
                  </div>
                  <small>{compact ? (f.watchSerial || f.phone) : `${f.watchSerial || 'Đồng hồ AI'} · ${f.address}`}</small>
                </div>
              </label>
            );
          })
        )}
      </div>
      <div className="row between wrap" style={{ marginTop: 'auto', paddingTop: 6, borderTop: '1px solid var(--line)' }}>
        {compact ? (
          <small>Đã lưu: <b>{savedCount ?? selectedIds.length} hộ</b></small>
        ) : (
          <Button variant="ghost" onClick={() => setSelectedIds([])} disabled={saving || selectedIds.length === 0}>
            Bỏ chọn tất cả
          </Button>
        )}
        <div className="row tight">
          {onClose && (
            <Button variant="outline" onClick={onClose} disabled={saving}>Hủy</Button>
          )}
          <Button variant="primary" icon="save" onClick={handleSave} disabled={locked || saving}>
            {saving ? 'Đang lưu...' : compact ? 'Lưu hộ được giao' : `Lưu hộ được giao (${selectedIds.length} hộ)`}
          </Button>
        </div>
      </div>
    </div>
  );
}

// Trang danh sách & tạo mới Nhân viên Trực ca (UC-37)
export function StaffList() {
  const { staffs, shifts, families, loading, match, createStaff, assignStaffElders, toggleStaffDuty, setModal, notify } = useStore();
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
      await createStaff(form); // gửi thông tin kiểm tra hợp lệ lên backend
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
        sub="Quản lý hồ sơ Staff giám sát Smartwatch AI, trạng thái trực ca (Online/Offline) và phạm vi theo dõi"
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
                  maxLength={20}
                  pattern="[A-Za-zÀ-ỹĐđ][A-Za-zÀ-ỹĐđ .'-]*"
                  title="Nhập họ tên hợp lệ, tối đa 20 ký tự."
                  required
                />
              </label>
              <label>
                Số điện thoại đăng nhập *
                <input
                  placeholder="0911223445"
                  value={form.phone}
                  onChange={(e) => setForm({ ...form, phone: e.target.value })}
                  inputMode="numeric"
                  maxLength={10}
                  pattern="0[0-9]{9}"
                  title="Nhập đúng 10 chữ số, bắt đầu bằng 0."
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
                  minLength={8}
                  maxLength={8}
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
                  placeholder="VD: STF-05"
                  value={form.staffCode}
                  onChange={(e) => setForm({ ...form, staffCode: e.target.value })}
                  maxLength={8}
                  pattern="[A-Za-z0-9][A-Za-z0-9_-]*"
                  required
                />
              </label>
              <label>
                Khu vực / Địa bàn phụ trách *
                <input
                  placeholder="VD: Khu vực Cầu Giấy – Ba Đình"
                  value={form.clusterName}
                  onChange={(e) => setForm({ ...form, clusterName: e.target.value })}
                  maxLength={120}
                  required
                />
              </label>
              <label>
                SĐT khẩn cấp / dự phòng (bàn giao ca)
                <input
                  placeholder="VD: 0988111222 (khác SĐT chính)"
                  value={form.backupPhone}
                  onChange={(e) => setForm({ ...form, backupPhone: e.target.value })}
                  inputMode="numeric"
                  maxLength={10}
                  pattern="0[0-9]{9}"
                  required
                />
              </label>
              <label>
                Hạn mức hộ giám sát tối đa / ca (1–10) *
                <input
                  type="number"
                  min={1}
                  max={10}
                  value={form.maxConcurrentElders}
                  onChange={(e) => setForm({ ...form, maxConcurrentElders: e.target.value })}
                  required
                />
              </label>
            </div>
            <label>
              Kỹ năng & chứng chỉ ứng biến khẩn cấp *
              <input
                placeholder="VD: Sơ cấp cứu đột quỵ, Điều phối 115, Giám sát Smartwatch AI"
                value={form.skills}
                onChange={(e) => setForm({ ...form, skills: e.target.value })}
                maxLength={255}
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
            const assigned = getAssignedElderlyForStaff(s.id, shifts, families, s.assignedElderIds);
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
                  <small>
                    {assigned.length
                      ? `${assigned.map((e) => e.name).slice(0, 2).join(', ')}${assigned.length > 2 ? ` +${assigned.length - 2}` : ''}`
                      : 'Chưa giao hộ'}
                  </small>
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
                  {s.lastCheckInAt ? (
                    <small style={{ display: 'block', marginTop: 4 }}>
                      Vào: <b>{formatAttendanceDateTime(s.lastCheckInAt)}</b>
                      {s.lastCheckOutAt
                        ? ` · Ra: ${formatAttendanceTime(s.lastCheckOutAt)}`
                        : ' · Đang trong ca'}
                    </small>
                  ) : (
                    <small style={{ display: 'block', marginTop: 4, color: 'var(--muted)' }}>
                      Chưa ghi nhận Check-in
                    </small>
                  )}
                </td>
                <td>
                  <div className="row tight right wrap">
                    <Button
                      variant="outline"
                      icon="visibility"
                      onClick={() =>
                        setModal({
                          title: `Hộ được giao · ${s.fullName}`,
                          className: 'modal-wide',
                          content: (
                            <div className="stack">
                              <div className="info-box">
                                {assigned.length} hộ đang được giao cho <b>{s.fullName}</b>.
                              </div>
                              {assigned.length === 0 ? (
                                <div className="info-box">Nhân viên này chưa được giao hộ nào.</div>
                              ) : (
                                <div className="stack" style={{ maxHeight: 420, overflowY: 'auto' }}>
                                  {assigned.map((elder) => (
                                    <div className="card row between wrap" key={elder.id} style={{ padding: 12 }}>
                                      <div>
                                        <b>{elder.name}</b>
                                        <small>{[elder.cam, elder.room, elder.address].filter(Boolean).join(' · ')}</small>
                                      </div>
                                      {elder.phone && <small>{elder.phone}</small>}
                                    </div>
                                  ))}
                                </div>
                              )}
                              <div className="row right">
                                <Button variant="outline" onClick={() => setModal(null)}>Đóng</Button>
                              </div>
                            </div>
                          ),
                        })
                      }
                    >
                      Xem hộ
                    </Button>
                    <Button
                      variant="tint"
                      icon="family_restroom"
                      disabled={s.accountStatus === 'LOCKED'}
                      onClick={() =>
                        setModal({
                          title: `Hộ được giao · ${s.fullName}`,
                          className: 'modal-wide',
                          content: (
                            <StaffElderAssignmentPicker
                              key={`${s.id}:${(s.assignedElderIds || []).join(',')}`}
                              staff={s}
                              families={families}
                              staffs={staffs}
                              onSave={assignStaffElders}
                              onClose={() => setModal(null)}
                            />
                          ),
                        })
                      }
                    >
                      Giao hộ
                    </Button>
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
  const { staffs, shifts, families, loading, updateStaff, assignStaffElders, toggleStaffDuty, toggleStaffAccount, notify } = useStore();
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
      staffs={staffs}
      shifts={shifts}
      families={families}
      navigate={navigate}
      updateStaff={updateStaff}
      assignStaffElders={assignStaffElders}
      toggleStaffDuty={toggleStaffDuty}
      toggleStaffAccount={toggleStaffAccount}
      notify={notify}
    />
  );
}

// Form chỉnh sửa hồ sơ, trạng thái trực và khóa/mở tài khoản nhân viên
function StaffProfileEditor({
  staff,
  staffs,
  shifts,
  families,
  navigate,
  updateStaff,
  assignStaffElders,
  toggleStaffDuty,
  toggleStaffAccount,
  notify,
}) {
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
  const [attendanceHistory, setAttendanceHistory] = useState([]);
  const [attendanceLoading, setAttendanceLoading] = useState(true);

  useEffect(() => {
    let cancelled = false;
    const timer = setTimeout(async () => {
      if (cancelled) return;
      setAttendanceLoading(true);
      try {
        const rows = await listStaffAttendance({ staffId: staff.id, size: 20 });
        if (!cancelled) setAttendanceHistory(rows);
      } catch {
        if (!cancelled) setAttendanceHistory([]);
      } finally {
        if (!cancelled) setAttendanceLoading(false);
      }
    }, 0);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [staff.id]);

  const myShifts = shifts.filter((s) => s.staffId === staff.id);
  const assignedElderly = getAssignedElderlyForStaff(staff.id, shifts, families, staff.assignedElderIds);
  const isOnline = staff.dutyStatus === 'ONLINE' && staff.accountStatus === 'ACTIVE';
  const maxCap = Number(form.maxConcurrentElders) || staff.maxConcurrentElders || 10;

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
          <Link to={`/manager/shifts?staffId=${encodeURIComponent(staff.id)}`} className="btn primary lg">
            <Icon name="calendar_month" size={16} />
            Bước 2: Xếp lịch ca trực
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
                Hạn mức hộ giám sát tối đa / ca (1–10) *
                <input
                  type="number"
                  min={1}
                  max={10}
                  value={form.maxConcurrentElders}
                  onChange={(e) => setForm({ ...form, maxConcurrentElders: e.target.value })}
                  required
                />
              </label>
              <label>
                Khu vực / Địa bàn phụ trách *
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
        </div>
      </div>

      {/* Hàng ngang: Bước 1 · Hộ được giao | Bước 2 · Lịch ca trực | Giờ Đăng nhập / Đăng xuất ca */}
      <div className="staff-steps-row">
        <section className="card staff-step-card">
          <div className="card-head" style={{ marginBottom: 4 }}>
            <h2><Icon name="family_restroom" size={19} />Bước 1 · Hộ được giao</h2>
          </div>
          <StaffElderAssignmentPicker
            key={`${staff.id}:${(staff.assignedElderIds || []).join(',')}`}
            staff={staff}
            families={families}
            staffs={staffs}
            maxCapOverride={maxCap}
            savedCount={assignedElderly.length}
            onSave={assignStaffElders}
            compact
          />
        </section>

        <section className="card staff-step-card">
          <div className="card-head" style={{ marginBottom: 4 }}>
            <h2><Icon name="calendar_month" size={19} />Bước 2 · Lịch ca trực</h2>
            <Badge tone="teal">{myShifts.length} ca</Badge>
          </div>
          <small>
            Xếp ca Sáng / Chiều / Đêm dựa trên danh sách <b>Hộ được giao</b> ở Bước 1.
          </small>
          <div className="stack" style={{ gap: 8, maxHeight: 280, overflowY: 'auto', paddingRight: 2, flex: 1 }}>
            {myShifts.length === 0 ? (
              <div className="info-box">
                Nhân viên chưa có ca trực nào được lên lịch. Hãy lưu Hộ được giao ở Bước 1 rồi bấm nút bên dưới để xếp ca.
              </div>
            ) : (
              myShifts.slice(0, 8).map((sh) => {
                const shMeta = SHIFT_TYPES[sh.shiftType] || SHIFT_TYPES.AFTERNOON;
                return (
                  <div className="line-item" key={sh.id} style={{ alignItems: 'flex-start' }}>
                    <div>
                      <b>{sh.shiftDate} · {shMeta.label}</b>
                      <small style={{ display: 'block' }}>
                        {sh.shiftStart} – {sh.shiftEnd} · {(sh.elderlyIds || []).length} hộ
                      </small>
                    </div>
                    <Badge tone={sh.status === 'ACTIVE' ? 'green' : sh.status === 'SCHEDULED' ? 'blue' : 'teal'}>
                      {sh.status === 'ACTIVE' ? 'Đang trực' : sh.status === 'SCHEDULED' ? 'Đã lên lịch' : sh.status}
                    </Badge>
                  </div>
                );
              })
            )}
          </div>
          <div className="row right" style={{ marginTop: 'auto', paddingTop: 6, borderTop: '1px solid var(--line)' }}>
            <Link to={`/manager/shifts?staffId=${encodeURIComponent(staff.id)}`} className="btn primary block">
              <Icon name="calendar_month" size={16} />
              Xếp lịch ca trực ngay
            </Link>
          </div>
        </section>

        <section className="card staff-step-card">
          <div className="card-head" style={{ marginBottom: 4 }}>
            <h2><Icon name="schedule" size={19} />Giờ Đăng nhập / Đăng xuất ca</h2>
            <Badge tone="blue">{attendanceHistory.length} lượt</Badge>
          </div>
          <div className="stack" style={{ gap: 8, maxHeight: 320, overflowY: 'auto', paddingRight: 2, flex: 1 }}>
            {attendanceLoading ? (
              <div className="info-box">Đang tải lịch sử Check-in / Check-out...</div>
            ) : attendanceHistory.length === 0 ? (
              <div className="info-box">Nhân viên chưa có lượt Check-in / Check-out nào được ghi nhận.</div>
            ) : (
              attendanceHistory.slice(0, 8).map((log) => {
                const isIn = log.attendanceStatus === 'CHECKED_IN';
                return (
                  <div className="line-item" key={log.id} style={{ alignItems: 'flex-start' }}>
                    <div>
                      <b>{log.workDate}</b>
                      <small style={{ display: 'block' }}>
                        Vào: {formatAttendanceTime(log.checkInAt)} ({sourceLabelVi(log.checkInSource)})
                        {log.checkOutAt
                          ? ` · Ra: ${formatAttendanceTime(log.checkOutAt)} (${sourceLabelVi(log.checkOutSource)})`
                          : ' · Đang trong ca trực'}
                      </small>
                    </div>
                    <Badge tone={isIn ? 'green' : 'teal'}>
                      {isIn ? 'Đang trực' : formatDurationMinutes(log.durationMinutes)}
                    </Badge>
                  </div>
                );
              })
            )}
          </div>
        </section>
      </div>
    </>
  );
}
