import { useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import {
  ALERT_SOURCES,
  ALERT_STATUS_META,
  SEVERITY_META,
  SHIFT_TYPES,
  statusTone,
} from '../data/constants.js';
import { formatRelativeTime, formatTimeHHMM } from '../services/alertService.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import { useStore } from '../store.jsx';
import camera from '../assets/camera.jpg';

function useFamilyActions() {
  const { families, setModal, notify } = useStore();
  const detail = (id) => {
    const f = families.find((x) => x.id === id);
    if (!f) return;
    setModal({
      title: f.name,
      rows: [
        ['Địa chỉ', f.address],
        ['Người thân', `${f.relative} (${f.relation})`],
        ['Số điện thoại', f.phone],
        ['Camera', `${f.cam} · ${f.room}`],
        ['Đồng hồ AI', `${f.bpm} bpm · SpO2 ${f.spo2}% · Pin ${f.watchBattery}%`],
        ['Tiền sử y tế', f.medicalHistory],
        ['Trạng thái', f.status],
      ],
    });
  };
  const call = (id) => {
    const f = families.find((x) => x.id === id);
    if (f) notify(`Đang gọi ${f.relative} · ${f.phone}`);
  };
  const watch = (id) => {
    const f = families.find((x) => x.id === id);
    if (!f) return;
    setModal({
      title: `${f.cam} · ${f.room}`,
      content: (
        <div className="cam-view">
          <img src={camera} alt="Ảnh camera mô phỏng" />
          <small>Ảnh mô phỏng Iteration 1, chưa nối luồng camera RTSP/WebRTC thật.</small>
        </div>
      ),
    });
  };
  return { detail, call, watch };
}

export function StaffAlerts() {
  const {
    alerts,
    families,
    staffs,
    shifts,
    currentStaff,
    liveConnected,
    acknowledgeAlert,
    refreshFromApi,
    match,
    notify,
  } = useStore();
  const { detail, call, watch } = useFamilyActions();
  const navigate = useNavigate();

  const [sourceTab, setSourceTab] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('OPEN'); // OPEN | ALL | NEW | ACKNOWLEDGED | CLOSED

  const myElderly = useMemo(
    () => getAssignedElderlyForStaff(currentStaff?.id, shifts, families),
    [currentStaff, shifts, families]
  );

  const openAlerts = alerts.filter((a) => a.status === 'NEW' || a.status === 'ACKNOWLEDGED');
  const newCount = alerts.filter((a) => a.status === 'NEW').length;

  const list = alerts.filter((a) => {
    if (sourceTab !== 'ALL' && a.sourceType !== sourceTab) return false;
    if (statusFilter === 'OPEN' && !(a.status === 'NEW' || a.status === 'ACKNOWLEDGED')) return false;
    if (statusFilter === 'NEW' && a.status !== 'NEW') return false;
    if (statusFilter === 'ACKNOWLEDGED' && a.status !== 'ACKNOWLEDGED') return false;
    if (statusFilter === 'CLOSED' && !(a.status === 'RESOLVED' || a.status === 'FALSE_ALARM')) return false;

    const f = families.find((x) => x.id === a.elderlyId);
    const assigned = staffs.find((s) => s.id === a.assignedStaffId);
    return match(
      a.id,
      a.title,
      a.description,
      a.sourceType,
      f?.name,
      f?.cam,
      f?.phone,
      f?.relative,
      assigned?.fullName
    );
  });

  // Xử lý tiếp nhận & khóa cảnh báo (Acknowledge) cho Staff hiện tại; báo lỗi nếu Staff khác đã tiếp nhận
  const handleAck = async (alertId) => {
    try {
      await acknowledgeAlert(alertId);
    } catch (err) {
      notify(err.message);
    }
  };

  return (
    <>
      <PageHead
        title="Trạm tiếp nhận Cảnh báo Thời gian thực"
        sub="Nhận trực tiếp tín hiệu SOS / Không phản hồi từ Đồng hồ CareNest (Wear OS / Mobile) qua SSE và khóa xử lý sự cố"
      >
        <div className="row wrap">
          <Badge tone={liveConnected ? 'green' : 'orange'}>
            {liveConnected ? 'SSE Realtime đang trực' : 'SSE đang kết nối lại'}
          </Badge>
          <Badge tone={newCount > 0 ? 'red' : 'green'}>
            {newCount > 0 ? `${newCount} cảnh báo chờ tiếp nhận` : 'Không có cảnh báo mới'}
          </Badge>
          <Button variant="outline" icon="refresh" onClick={() => refreshFromApi()}>
            Làm mới
          </Button>
          <select
            className="compact-select"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            aria-label="Lọc trạng thái cảnh báo"
          >
            <option value="OPEN">Đang mở ({openAlerts.length})</option>
            <option value="NEW">Chờ tiếp nhận ({newCount})</option>
            <option value="ACKNOWLEDGED">Đã tiếp nhận ({alerts.filter((a) => a.status === 'ACKNOWLEDGED').length})</option>
            <option value="CLOSED">Đã đóng ({alerts.filter((a) => a.status === 'RESOLVED' || a.status === 'FALSE_ALARM').length})</option>
            <option value="ALL">Tất cả ({alerts.length})</option>
          </select>
        </div>
      </PageHead>

      <div className="row between wrap">
        <Tabs
          value={sourceTab}
          onChange={setSourceTab}
          items={[
            ['ALL', `Tất cả nguồn (${alerts.length})`],
            ['CAMERA_STROKE', 'Đột quỵ / Camera'],
            ['WATCH_VITAL', 'Sinh tồn (Watch)'],
            ['WATCH_SOS', 'SOS Đồng hồ'],
            ['NO_RESPONSE', 'Không phản hồi'],
          ]}
        />
        <small className="strong">
          Ưu tiên: <b className="danger-text">Chờ tiếp nhận & Khẩn cấp</b> luôn ghim trên cùng
        </small>
      </div>

      <div className="alert-grid">
        <div className="stack">
          {!list.length && (
            <div className="card empty">
              Trạm trực đang kết nối realtime (SSE). Chưa có cảnh báo nào khớp bộ lọc — khi người cao tuổi bấm <b>SOS trên Đồng hồ Wear OS / Mobile</b>, cảnh báo sẽ tự xuất hiện tại đây!
            </div>
          )}

          {list.map((a) => {
            const elder = families.find((x) => x.id === a.elderlyId);
            const assigned = staffs.find((s) => s.id === a.assignedStaffId);
            const srcMeta = ALERT_SOURCES[a.sourceType] || ALERT_SOURCES.WATCH_SOS;
            const sevMeta = SEVERITY_META[a.severity] || SEVERITY_META.HIGH;
            const stMeta = ALERT_STATUS_META[a.status] || ALERT_STATUS_META.NEW;
            const isCriticalOpen = a.severity === 'CRITICAL' && a.status === 'NEW';
            const lockedByOther =
              a.status === 'ACKNOWLEDGED' &&
              a.acknowledgedById &&
              currentStaff &&
              a.acknowledgedById !== currentStaff.id;

            return (
              <article className={`card alert-card ${isCriticalOpen ? 'sos' : ''}`} key={a.id}>
                <div className={isCriticalOpen ? 'sos-top' : 'alert-row'}>
                  {isCriticalOpen ? (
                    <button
                      type="button"
                      className="snapshot"
                      onClick={() => navigate(`/staff/alerts/${a.id}`)}
                      aria-label={`Xem chi tiết cảnh báo ${a.id}`}
                    >
                      <img src={camera} alt={elder?.room || 'Camera'} />
                      <span className="cam-id">{elder?.cam} · {srcMeta.short}</span>
                      <span className="cam-time">{formatTimeHHMM(a.lastTriggeredAt)}</span>
                      <span className="cam-caption">
                        {elder?.room || 'Camera AI'}
                        {(a.vitalsSnapshot?.bpm ?? elder?.bpm) != null
                          ? ` · ${a.vitalsSnapshot?.bpm ?? elder?.bpm} bpm / SpO2 ${a.vitalsSnapshot?.spo2 ?? elder?.spo2}%`
                          : ''}
                      </span>
                    </button>
                  ) : (
                    <span className={`square ${srcMeta.tone}`}>
                      <Icon name={srcMeta.icon} size={20} />
                    </span>
                  )}

                  <div className="sos-body grow">
                    <div className="row between wrap">
                      <div className="row tight wrap">
                        <Badge tone={srcMeta.tone}>{srcMeta.short}</Badge>
                        <Badge tone={sevMeta.tone}>{sevMeta.label}</Badge>
                        <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
                        {a.occurrenceCount > 1 && (
                          <Badge tone="purple">×{a.occurrenceCount} lần</Badge>
                        )}
                        {a.isSimulated && <Badge tone="orange">[SIMULATED]</Badge>}
                      </div>
                      <small className="strong">
                        {a.id} · {formatRelativeTime(a.lastTriggeredAt)}
                      </small>
                    </div>

                    <h3 style={{ marginTop: 4 }}>
                      {elder?.name || a.elderFullName || a.elderlyId} — <span className="alert-sub">{a.title}</span>
                    </h3>
                    <p>{a.description}</p>

                    <div className="row between wrap" style={{ marginTop: 6 }}>
                      <small className="strong">
                        Phụ trách: <b className="dark">{assigned ? `${assigned.fullName} (${assigned.staffCode})` : (a.assignedStaffName || 'Chưa gán')}</b>
                        {elder && <> · Người thân: {elder.relative} ({elder.phone})</>}
                      </small>
                      {a.acknowledgedBy && (
                        <small className={lockedByOther ? 'warn-text' : 'ok-text'}>
                          <Icon name="lock" size={13} /> Đã tiếp nhận bởi: <b>{a.acknowledgedBy}</b>
                        </small>
                      )}
                    </div>
                  </div>
                </div>

                <div className="card-actions between">
                  <div className="row tight wrap">
                    {a.status === 'NEW' ? (
                      <Button variant="primary" icon="how_to_reg" className="lg" onClick={() => handleAck(a.id)}>
                        Tiếp nhận (Acknowledge)
                      </Button>
                    ) : lockedByOther ? (
                      <Button variant="ghost" icon="lock" className="lg" onClick={() => handleAck(a.id)}>
                        Đã khóa bởi {a.acknowledgedBy}
                      </Button>
                    ) : (
                      <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
                    )}

                    {elder && (
                      <Button variant="outline" icon="call" className="lg" onClick={() => call(elder.id)}>
                        Gọi người thân
                      </Button>
                    )}
                  </div>

                  <div className="row tight">
                    {elder && (
                      <Button variant="tint" icon="person" onClick={() => detail(elder.id)}>
                        Hồ sơ nhanh
                      </Button>
                    )}
                    <Link to={`/staff/alerts/${a.id}`} className="btn primary lg">
                      <Icon name="open_in_new" size={16} />
                      Xem chi tiết
                    </Link>
                  </div>
                </div>
              </article>
            );
          })}
        </div>

        <section className="card flush">
          <div className="card-head line">
            <h2><Icon name="family_restroom" size={20} />Hộ đang giao cho {currentStaff?.staffCode}</h2>
            <Badge tone="teal">{myElderly.length} hộ</Badge>
          </div>
          {!myElderly.length && (
            <div className="empty">
              <b>{currentStaff?.fullName}</b> hiện chưa có hộ gia đình nào trong ca trực đang mở.
              <div style={{ marginTop: 8 }}>
                <Link to="/staff/families" className="link">Xem tất cả hồ sơ gia đình →</Link>
              </div>
            </div>
          )}
          {myElderly.map((f) => {
            const hasAlert = openAlerts.some((a) => a.elderlyId === f.id);
            return (
              <div className="family" key={f.id}>
                <div className="row">
                  <Avatar src={f.avatar} letter={f.letter} tone={f.tone} />
                  <div className="grow">
                    <b>{f.name}</b>
                    <small>
                      {f.cam} · {f.bpm} bpm · SpO2 {f.spo2}% · Ca {f.activeShift.shiftStart}–{f.activeShift.shiftEnd}
                    </small>
                  </div>
                  <Badge tone={hasAlert ? 'red' : statusTone[f.status]}>
                    {hasAlert ? 'Có cảnh báo' : f.status}
                  </Badge>
                </div>
                <div className="row between">
                  <small>Người thân: {f.relative} · {f.phone}</small>
                  <div className="row tight">
                    <Button onClick={() => detail(f.id)}>Hồ sơ</Button>
                    <Button variant="tint" onClick={() => watch(f.id)}>Camera</Button>
                    <Button variant="primary" onClick={() => call(f.id)}>Gọi</Button>
                  </div>
                </div>
              </div>
            );
          })}
        </section>
      </div>
    </>
  );
}

export function StaffFamilies() {
  const { families, shifts, currentStaff, match } = useStore();
  const { detail, call, watch } = useFamilyActions();
  const [scopeTab, setScopeTab] = useState('mine'); // mine (UC-37 Assigned Elderly List) | all

  const assignedList = useMemo(
    () => getAssignedElderlyForStaff(currentStaff?.id, shifts, families),
    [currentStaff, shifts, families]
  );

  const sourceList = scopeTab === 'mine' ? assignedList : families;
  const list = sourceList.filter((f) => match(f.name, f.cam, f.phone, f.relative, f.address));
  const vital = { red: 'danger-text', orange: 'warn-text', blue: 'ok-text', green: 'ok-text' };

  return (
    <>
      <PageHead
        title="Danh sách Người cao tuổi được phân công"
        sub={`Hiển thị các hộ gia đình theo lịch ca trực của ${currentStaff?.fullName} (${currentStaff?.staffCode}). Chuyển Staff ở thanh trên cùng để kiểm tra phân quyền phạm vi ca trực.`}
      >
        <Tabs
          value={scopeTab}
          onChange={setScopeTab}
          items={[
            ['mine', `Được giao cho tôi (${assignedList.length})`],
            ['all', `Toàn bộ hệ thống (${families.length})`],
          ]}
        />
      </PageHead>

      <div className="card flush">
        <Table
          head={['Người cao tuổi & Địa chỉ', 'Người thân khẩn cấp', 'Camera & Đồng hồ AI', 'Ca trực phụ trách', 'Trạng thái', 'Thao tác']}
          empty={
            scopeTab === 'mine'
              ? `${currentStaff?.fullName} hiện chưa được phân công hộ gia đình nào trong ca ACTIVE/SCHEDULED.`
              : 'Không có hồ sơ phù hợp.'
          }
        >
          {list.map((f) => {
            const activeShift = f.activeShift || shifts.find((s) => (s.status === 'ACTIVE' || s.status === 'SCHEDULED') && s.elderlyIds.includes(f.id));
            const shMeta = activeShift ? SHIFT_TYPES[activeShift.shiftType] : null;
            return (
              <tr key={f.id}>
                <td>
                  <div className="row">
                    <Avatar src={f.avatar} letter={f.letter} tone={f.tone} />
                    <div>
                      <b>{f.name}</b>
                      <small>{f.address}</small>
                    </div>
                  </div>
                </td>
                <td>
                  <b>{f.relative} ({f.relation})</b>
                  <small>{f.phone}</small>
                </td>
                <td>
                  {f.cam} · {f.room}
                  <small className={vital[statusTone[f.status]]}>
                    {f.bpm} bpm · SpO2 {f.spo2}% · Pin {f.watchBattery}%
                  </small>
                </td>
                <td>
                  {activeShift ? (
                    <>
                      <Badge tone={shMeta?.tone || 'teal'}>{shMeta?.label || activeShift.shiftType}</Badge>
                      <small>{activeShift.shiftStart} – {activeShift.shiftEnd}</small>
                    </>
                  ) : (
                    <Badge tone="orange">Chưa phân ca</Badge>
                  )}
                </td>
                <td><Badge tone={statusTone[f.status]}>{f.status}</Badge></td>
                <td>
                  <div className="row tight right">
                    <Button onClick={() => detail(f.id)}>Hồ sơ</Button>
                    <Button variant="tint" onClick={() => watch(f.id)}>Camera</Button>
                    <Button variant="primary" onClick={() => call(f.id)}>Gọi người thân</Button>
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
