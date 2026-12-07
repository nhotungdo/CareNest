import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { SHIFT_TYPES, TODAY } from '../data/mock.js';
import { useStore } from '../store.jsx';

const SHIFT_STATUS_META = {
  ACTIVE: { label: 'Đang trực', tone: 'green' },
  SCHEDULED: { label: 'Đã lên lịch', tone: 'blue' },
  COMPLETED: { label: 'Hoàn tất', tone: 'teal' },
  CANCELLED: { label: 'Đã hủy', tone: 'orange' },
};

function defaultForm(staffs, date) {
  return {
    staffId: staffs[0]?.id || '',
    shiftDate: date || TODAY,
    shiftType: 'AFTERNOON',
    shiftStart: SHIFT_TYPES.AFTERNOON.start,
    shiftEnd: SHIFT_TYPES.AFTERNOON.end,
    elderlyIds: [],
    status: 'SCHEDULED',
    note: '',
  };
}

export function ShiftPlanner() {
  const { staffs, shifts, families, match, createShift, updateShift, deleteShift } = useStore();
  const [selectedDate, setSelectedDate] = useState(TODAY);
  const [shiftTab, setShiftTab] = useState('ALL');
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(() => defaultForm(staffs, TODAY));
  const [conflictError, setConflictError] = useState('');

  const dayShifts = useMemo(
    () => shifts.filter((s) => s.shiftDate === selectedDate),
    [shifts, selectedDate]
  );

  const visibleShifts = useMemo(
    () =>
      dayShifts.filter((s) => {
        if (shiftTab !== 'ALL' && s.shiftType !== shiftTab) return false;
        const st = staffs.find((x) => x.id === s.staffId);
        const elderNames = s.elderlyIds
          .map((eid) => families.find((f) => f.id === eid)?.name || '')
          .join(' ');
        return match(st?.fullName, st?.staffCode, s.note, elderNames, s.shiftStart, s.shiftEnd);
      }),
    [dayShifts, shiftTab, staffs, families, match]
  );

  const coverageByElderly = useMemo(
    () =>
      families.map((f) => {
        const covering = dayShifts
          .filter((s) => s.status !== 'CANCELLED' && s.elderlyIds.includes(f.id))
          .map((s) => {
            const st = staffs.find((x) => x.id === s.staffId);
            return {
              shiftId: s.id,
              shiftType: s.shiftType,
              time: `${s.shiftStart}–${s.shiftEnd}`,
              staffName: st ? `${st.fullName} (${st.staffCode})` : s.staffId,
            };
          });
        return { elder: f, covering };
      }),
    [families, dayShifts, staffs]
  );

  const uncoveredCount = coverageByElderly.filter((c) => c.covering.length === 0).length;

  // Tự động điền khung giờ bắt đầu/kết thúc mặc định khi Manager chọn loại ca (Sáng/Chiều/Đêm)
  const handleShiftTypeChange = (type) => {
    const preset = SHIFT_TYPES[type];
    setForm((prev) => ({
      ...prev,
      shiftType: type,
      shiftStart: preset?.start || prev.shiftStart,
      shiftEnd: preset?.end || prev.shiftEnd,
    }));
  };

  // Chọn hoặc bỏ chọn một người cao tuổi trong danh sách gán cho ca trực
  const toggleElderly = (eid) => {
    setForm((prev) => {
      const exists = prev.elderlyIds.includes(eid);
      return {
        ...prev,
        elderlyIds: exists ? prev.elderlyIds.filter((x) => x !== eid) : [...prev.elderlyIds, eid],
      };
    });
  };

  // Nạp dữ liệu ca trực vào biểu mẫu để chuyển sang chế độ chỉnh sửa
  const startEdit = (shift) => {
    setEditingId(shift.id);
    setConflictError('');
    setForm({
      staffId: shift.staffId,
      shiftDate: shift.shiftDate,
      shiftType: shift.shiftType,
      shiftStart: shift.shiftStart,
      shiftEnd: shift.shiftEnd,
      elderlyIds: [...shift.elderlyIds],
      status: shift.status,
      note: shift.note || '',
    });
  };

  const resetForm = () => {
    setEditingId(null);
    setConflictError('');
    setForm(defaultForm(staffs, selectedDate));
  };

  // Lưu ca trực mới hoặc cập nhật ca trực; hiển thị cảnh báo xung đột (409) nếu trùng lịch Staff/Người cao tuổi
  const handleSubmit = async (e) => {
    e.preventDefault();
    setConflictError('');
    try {
      if (editingId) {
        await updateShift(editingId, form);
      } else {
        await createShift(form);
      }
      resetForm();
    } catch (err) {
      setConflictError(err.message || 'Không thể lưu ca trực do xung đột dữ liệu.');
    }
  };

  // Xác nhận và xóa một ca trực khỏi lịch phân công
  const handleDelete = async (shift) => {
    const st = staffs.find((x) => x.id === shift.staffId);
    if (!window.confirm(`Xóa ca trực ${shift.shiftStart}–${shift.shiftEnd} của ${st?.fullName || 'nhân viên'}?`)) return;
    await deleteShift(shift.id);
    if (editingId === shift.id) resetForm();
  };

  return (
    <>
      <PageHead
        title="Lập lịch Ca trực Giám sát (Monitoring Shift Planner)"
        sub="Phân công Staff trực theo khung giờ (Sáng/Chiều/Đêm), gán danh sách Người cao tuổi & tự động chặn trùng lịch"
      >
        <div className="row">
          <input
            type="date"
            className="date-input"
            value={selectedDate}
            onChange={(e) => {
              const d = e.target.value;
              setSelectedDate(d);
              if (!editingId) setForm((prev) => ({ ...prev, shiftDate: d }));
            }}
            aria-label="Chọn ngày lập lịch"
          />
          <Link to="/manager/staffs" className="btn outline lg">
            <Icon name="badge" size={16} />
            Danh sách Staff
          </Link>
        </div>
      </PageHead>

      <div className="planner-grid">
        <div className="stack">
          <section className="card flush">
            <div className="card-head pad">
              <h2>
                <Icon name="calendar_month" size={20} />
                Danh sách ca trực ngày {selectedDate}
              </h2>
              <Tabs
                value={shiftTab}
                onChange={setShiftTab}
                items={[
                  ['ALL', `Tất cả (${dayShifts.length})`],
                  ['MORNING', 'Ca sáng'],
                  ['AFTERNOON', 'Ca chiều'],
                  ['NIGHT', 'Ca đêm'],
                ]}
              />
            </div>

            <Table
              head={['Nhân viên trực', 'Khung giờ ca', 'Người cao tuổi được gán', 'Trạng thái', 'Thao tác']}
              empty={`Chưa có ca trực nào cho ngày ${selectedDate}.`}
            >
              {visibleShifts.map((sh) => {
                const st = staffs.find((x) => x.id === sh.staffId);
                const shMeta = SHIFT_TYPES[sh.shiftType] || SHIFT_TYPES.AFTERNOON;
                const statusMeta = SHIFT_STATUS_META[sh.status] || SHIFT_STATUS_META.SCHEDULED;
                return (
                  <tr key={sh.id} className={editingId === sh.id ? 'row-editing' : ''}>
                    <td>
                      <div className="row">
                        <Avatar letter={st?.letter || 'S'} tone={st?.tone || 'teal'} size={34} />
                        <div>
                          <b>{st ? st.fullName : sh.staffId}</b>
                          <small>{st?.staffCode} · {sh.note || 'Trực giám sát'}</small>
                        </div>
                      </div>
                    </td>
                    <td>
                      <Badge tone={shMeta.tone}>{shMeta.label}</Badge>
                      <small className="strong dark">{sh.shiftStart} – {sh.shiftEnd}</small>
                    </td>
                    <td>
                      <div className="chip-list">
                        {sh.elderlyIds.map((eid) => {
                          const el = families.find((f) => f.id === eid);
                          return (
                            <span className="mini-chip" key={eid}>
                              {el ? `${el.name.split('(')[0].trim()} · ${el.cam}` : eid}
                            </span>
                          );
                        })}
                      </div>
                    </td>
                    <td>
                      <Badge tone={statusMeta.tone}>{statusMeta.label}</Badge>
                    </td>
                    <td>
                      <div className="row tight right">
                        <Button variant="outline" icon="edit" onClick={() => startEdit(sh)}>Sửa</Button>
                        <Button variant="ghost" icon="delete" onClick={() => handleDelete(sh)}>Xóa</Button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </Table>
          </section>

          <section className="card">
            <div className="card-head">
              <h2><Icon name="verified_user" size={20} />Độ phủ giám sát hộ gia đình ({selectedDate})</h2>
              <Badge tone={uncoveredCount ? 'orange' : 'green'}>
                {uncoveredCount ? `${uncoveredCount} hộ chưa có ca trực` : '100% hộ đã được phủ ca'}
              </Badge>
            </div>
            <div className="grid-2">
              {coverageByElderly.map(({ elder, covering }) => (
                <div className={`coverage-card ${covering.length === 0 ? 'warn' : ''}`} key={elder.id}>
                  <div className="row between">
                    <b>{elder.name}</b>
                    <Badge tone={covering.length ? 'teal' : 'orange'}>
                      {covering.length ? `${covering.length} ca` : 'Chưa gán'}
                    </Badge>
                  </div>
                  <small>{elder.cam} · {elder.room}</small>
                  {covering.length > 0 ? (
                    <div className="coverage-lines">
                      {covering.map((c) => (
                        <small key={c.shiftId} className="dark">
                          • <b>{SHIFT_TYPES[c.shiftType]?.label || c.shiftType}</b> ({c.time}): {c.staffName}
                        </small>
                      ))}
                    </div>
                  ) : (
                    <small className="warn-text">Cần phân công Staff để tránh bỏ sót cảnh báo SOS.</small>
                  )}
                </div>
              ))}
            </div>
          </section>
        </div>

        <section className="card side-card">
          <div className="card-head" style={{ marginBottom: 4 }}>
            <h2>
              <Icon name={editingId ? 'edit_calendar' : 'add_task'} size={20} />
              {editingId ? 'Chỉnh sửa ca trực' : 'Tạo ca trực mới'}
            </h2>
            {editingId && (
              <Button variant="ghost" onClick={resetForm}>Hủy sửa</Button>
            )}
          </div>
          <p>
            Hệ thống tự động kiểm tra và từ chối nếu <b>trùng khung giờ của cùng Staff</b> hoặc{' '}
            <b>gán cùng Người cao tuổi cho 2 Staff</b> trong khung giờ giao nhau.
          </p>

          <form className="form" onSubmit={handleSubmit}>
            {conflictError && (
              <div className="alert-banner danger" role="alert">
                <Icon name="warning" size={18} />
                <span>{conflictError}</span>
              </div>
            )}

            <label>
              Nhân viên trực (Staff) *
              <select
                value={form.staffId}
                onChange={(e) => setForm({ ...form, staffId: e.target.value })}
                required
              >
                {staffs.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.fullName} ({s.staffCode}) — {s.accountStatus === 'LOCKED' ? 'ĐÃ KHÓA' : s.dutyStatus}
                  </option>
                ))}
              </select>
            </label>

            <div className="grid-2">
              <label>
                Ngày trực *
                <input
                  type="date"
                  value={form.shiftDate}
                  onChange={(e) => setForm({ ...form, shiftDate: e.target.value })}
                  required
                />
              </label>
              <label>
                Loại ca (Preset)
                <select
                  value={form.shiftType}
                  onChange={(e) => handleShiftTypeChange(e.target.value)}
                >
                  {Object.values(SHIFT_TYPES).map((sh) => (
                    <option key={sh.code} value={sh.code}>{sh.label}</option>
                  ))}
                </select>
              </label>
            </div>

            <div className="grid-2">
              <label>
                Giờ bắt đầu *
                <input
                  type="time"
                  value={form.shiftStart}
                  onChange={(e) => setForm({ ...form, shiftStart: e.target.value })}
                  required
                />
              </label>
              <label>
                Giờ kết thúc *
                <input
                  type="time"
                  value={form.shiftEnd}
                  onChange={(e) => setForm({ ...form, shiftEnd: e.target.value })}
                  required
                />
              </label>
            </div>

            <label>
              Trạng thái ca
              <select
                value={form.status}
                onChange={(e) => setForm({ ...form, status: e.target.value })}
              >
                <option value="ACTIVE">Đang trực (ACTIVE)</option>
                <option value="SCHEDULED">Đã lên lịch (SCHEDULED)</option>
                <option value="COMPLETED">Hoàn tất (COMPLETED)</option>
              </select>
            </label>

            <div>
              <div className="row between" style={{ marginBottom: 6 }}>
                <span className="field-label">Chọn Người cao tuổi phụ trách * ({form.elderlyIds.length})</span>
                <div className="row tight">
                  <button
                    type="button"
                    className="link"
                    onClick={() => setForm((p) => ({ ...p, elderlyIds: families.map((f) => f.id) }))}
                  >
                    Chọn hết
                  </button>
                  <span className="muted">·</span>
                  <button
                    type="button"
                    className="link"
                    onClick={() => setForm((p) => ({ ...p, elderlyIds: [] }))}
                  >
                    Bỏ chọn
                  </button>
                </div>
              </div>
              <div className="check-grid">
                {families.map((f) => {
                  const checked = form.elderlyIds.includes(f.id);
                  return (
                    <label key={f.id} className={`elder-pick ${checked ? 'picked' : ''}`}>
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => toggleElderly(f.id)}
                      />
                      <div>
                        <b>{f.name}</b>
                        <small>{f.cam} · {f.room}</small>
                      </div>
                    </label>
                  );
                })}
              </div>
            </div>

            <label>
              Ghi chú ca trực
              <input
                placeholder="VD: Theo dõi nhóm nguy cơ cao..."
                value={form.note}
                onChange={(e) => setForm({ ...form, note: e.target.value })}
              />
            </label>

            <Button type="submit" variant="primary" icon={editingId ? 'save' : 'add_circle'} className="big block">
              {editingId ? 'Cập nhật ca trực' : 'Lưu ca trực mới'}
            </Button>
          </form>
        </section>
      </div>
    </>
  );
}
