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
        ['Đồng hồ', `${f.bpm} bpm · SpO2 ${f.spo2}% · Pin ${f.watchBattery}%`],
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
          <img src={camera} alt="Xem trực tiếp Camera" />
          <small>Hình ảnh Camera giám sát ({f.cam || 'N/A'}) đọc trực tiếp từ hệ thống.</small>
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
  const [statusFilter, setStatusFilter] = useState('OPEN');
  const [ackingId, setAckingId] = useState(null);

  const myElderly = useMemo(
    () => getAssignedElderlyForStaff(currentStaff?.id, shifts, families),
    [currentStaff, shifts, families]
  );

  const openAlerts = alerts.filter((a) => a.status === 'NEW' || a.status === 'ACKNOWLEDGED');
  const newCount = alerts.filter((a) => a.status === 'NEW').length;
  const ackCount = alerts.filter((a) => a.status === 'ACKNOWLEDGED').length;
  const closedCount = alerts.filter((a) => a.status === 'RESOLVED' || a.status === 'FALSE_ALARM').length;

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

  const handleAck = async (alertId) => {
    if (ackingId) return;
    setAckingId(alertId);
    try {
      await acknowledgeAlert(alertId);
      navigate(`/staff/alerts/${alertId}`);
    } catch (err) {
      notify(err?.message || 'Không thể tiếp nhận xử lý cảnh báo.');
      await refreshFromApi();
    } finally {
      setAckingId(null);
    }
  };

  return (
    <>
      <PageHead
        title="Cảnh báo & SOS Thời gian thực"
        sub="Tiếp nhận tín hiệu SOS, sinh tồn và theo dõi Camera gia đình trực tiếp theo ca trực"
      >
        <div className="row wrap">
          <Badge tone={liveConnected ? 'green' : 'orange'}>
            {liveConnected ? 'Trực tuyến (SSE)' : 'Đang kết nối lại...'}
          </Badge>
          <Button variant="outline" icon="refresh" className="lg" onClick={() => refreshFromApi()}>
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
            <option value="ACKNOWLEDGED">Đang xử lý ({ackCount})</option>
            <option value="CLOSED">Đã đóng ({closedCount})</option>
            <option value="ALL">Tất cả ({alerts.length})</option>
          </select>
        </div>
      </PageHead>

      {/* Dải 4 KPI bấm lọc nhanh */}
      <div className="grid-4">
        <button
          type="button"
          className={`card voice-kpi kpi-btn ${statusFilter === 'NEW' ? 'active' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'NEW' ? 'OPEN' : 'NEW')}
        >
          <span className={`square lg ${newCount > 0 ? 'red' : 'green'}`}>
            <Icon name="notifications_active" size={22} />
          </span>
          <div>
            <small>Chờ tiếp nhận</small>
            <strong>{newCount}</strong>
            <small className={newCount > 0 ? 'danger-text' : 'ok-text'}>
              {newCount > 0 ? 'Cần nhận xử lý ngay' : 'Không có cảnh báo mới'}
            </small>
          </div>
        </button>

        <button
          type="button"
          className={`card voice-kpi kpi-btn ${statusFilter === 'ACKNOWLEDGED' ? 'active' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'ACKNOWLEDGED' ? 'OPEN' : 'ACKNOWLEDGED')}
        >
          <span className="square lg orange">
            <Icon name="pending_actions" size={22} />
          </span>
          <div>
            <small>Đang xử lý</small>
            <strong>{ackCount}</strong>
            <small>Đã khóa bởi Staff trực</small>
          </div>
        </button>

        <button
          type="button"
          className={`card voice-kpi kpi-btn ${statusFilter === 'CLOSED' ? 'active' : ''}`}
          onClick={() => setStatusFilter(statusFilter === 'CLOSED' ? 'OPEN' : 'CLOSED')}
        >
          <span className="square lg green">
            <Icon name="task_alt" size={22} />
          </span>
          <div>
            <small>Đã xử lý / Đóng</small>
            <strong>{closedCount}</strong>
            <small>Hoàn tất hoặc báo động giả</small>
          </div>
        </button>

        <Link to="/staff/families" className="card voice-kpi kpi-btn">
          <span className="square lg teal">
            <Icon name="family_restroom" size={22} />
          </span>
          <div>
            <small>Hộ trong ca {currentStaff?.staffCode || ''}</small>
            <strong>{myElderly.length}</strong>
            <small>Đang giám sát Camera &amp; Đồng hồ</small>
          </div>
        </Link>
      </div>

      {/* Thanh lọc nguồn cảnh báo */}
      <div className="row between wrap">
        <Tabs
          value={sourceTab}
          onChange={setSourceTab}
          items={[
            ['ALL', `Tất cả nguồn (${alerts.length})`],
            ['WATCH_SOS', 'SOS Đồng hồ'],
            ['WATCH_VITAL', 'Sinh tồn Đồng hồ'],
            ['CAMERA_STROKE', 'Camera'],
            ['NO_RESPONSE', 'Không phản hồi'],
          ]}
        />
        <small className="strong">
          Ưu tiên: <b className="danger-text">Chờ tiếp nhận &amp; SOS Khẩn cấp</b> luôn ghim trên cùng
        </small>
      </div>

      <div className="alert-grid">
        <div className="stack">
          {!list.length && (
            <div className="card empty" style={{ padding: '44px 24px' }}>
              <Icon name="verified_user" size={40} />
              <h3 style={{ marginTop: 8 }}>Chưa có cảnh báo nào khớp bộ lọc</h3>
              <p style={{ marginTop: 4, color: 'var(--muted)' }}>
                Trạm trực đang kết nối realtime (SSE). Khi người cao tuổi bấm <b>SOS trên Đồng hồ</b>, cảnh báo sẽ tự xuất hiện ngay tại đây.
              </p>
            </div>
          )}

          {list.map((a) => {
            const elder = families.find((x) => x.id === a.elderlyId);
            const assigned = staffs.find((s) => s.id === a.assignedStaffId);
            const srcMeta = ALERT_SOURCES[a.sourceType] || ALERT_SOURCES.WATCH_SOS;
            const sevMeta = SEVERITY_META[a.severity] || SEVERITY_META.HIGH;
            const stMeta = ALERT_STATUS_META[a.status] || ALERT_STATUS_META.NEW;
            const isClosed = a.status === 'RESOLVED' || a.status === 'FALSE_ALARM';
            const isCriticalOpen = a.severity === 'CRITICAL' && a.status === 'NEW';
            const lockedByOther =
              a.status === 'ACKNOWLEDGED' &&
              a.acknowledgedById &&
              currentStaff &&
              a.acknowledgedById !== currentStaff.id;
            const cardToneClass = isClosed
              ? 'sev-closed'
              : a.severity === 'CRITICAL'
                ? 'sev-critical'
                : 'sev-high';

            return (
              <article className={`card alert-card alert-card-v2 ${cardToneClass} ${isCriticalOpen ? 'sos' : ''}`} key={a.id}>
                <div className={isCriticalOpen ? 'sos-top' : 'alert-row'}>
                  {isCriticalOpen ? (
                    <button
                      type="button"
                      className="snapshot"
                      onClick={() => navigate(`/staff/alerts/${a.id}`)}
                      aria-label={`Xem chi tiết cảnh báo ${a.id}`}
                    >
                      <img src={camera} alt={elder?.room || 'Camera giám sát'} />
                      <span className="cam-id">{elder?.cam || 'CAM'} · {srcMeta.short}</span>
                      <span className="cam-time">{formatTimeHHMM(a.lastTriggeredAt)}</span>
                      <span className="cam-caption">
                        {elder?.room || 'Camera phòng'}
                        {(a.vitalsSnapshot?.bpm ?? elder?.bpm) != null
                          ? ` · ${a.vitalsSnapshot?.bpm ?? elder?.bpm} bpm / SpO2 ${a.vitalsSnapshot?.spo2 ?? elder?.spo2}%`
                          : ''}
                      </span>
                    </button>
                  ) : (
                    <span className={`square lg ${srcMeta.tone}`}>
                      <Icon name={srcMeta.icon} size={22} />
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
                        {a.isSimulated && <Badge tone="orange">Mô phỏng</Badge>}
                      </div>
                      <small className="strong">
                        {formatTimeHHMM(a.lastTriggeredAt)} · {formatRelativeTime(a.lastTriggeredAt)}
                      </small>
                    </div>

                    <h3 style={{ marginTop: 6, fontSize: 16 }}>
                      {elder?.name || a.elderFullName || a.elderlyId}{' '}
                      <span className="alert-sub">— {a.title}</span>
                    </h3>
                    <p style={{ marginTop: 3, color: 'var(--muted)' }}>{a.description}</p>

                    <div className="alert-meta-bar">
                      <span>
                        <Icon name="badge" size={15} />
                        Phụ trách: <b className="dark">{assigned ? `${assigned.fullName} (${assigned.staffCode})` : (a.assignedStaffName || 'Chưa gán')}</b>
                      </span>
                      {elder && (
                        <span>
                          <Icon name="call" size={15} />
                          Người thân: <b className="dark">{elder.relative}</b> ({elder.phone})
                        </span>
                      )}
                      {a.acknowledgedBy && (
                        <span className={lockedByOther ? 'warn-text' : 'ok-text'}>
                          <Icon name="lock" size={14} />
                          Đã tiếp nhận: <b>{a.acknowledgedBy}</b>
                        </span>
                      )}
                    </div>
                  </div>
                </div>

                <div className="card-actions between">
                  <div className="row tight wrap">
                    {a.status === 'NEW' ? (
                      <Button
                        variant="primary"
                        icon="how_to_reg"
                        className="lg"
                        disabled={ackingId === a.id}
                        onClick={() => handleAck(a.id)}
                      >
                        {ackingId === a.id ? 'Đang tiếp nhận...' : 'Tiếp nhận xử lý'}
                      </Button>
                    ) : lockedByOther ? (
                      <Button variant="ghost" icon="lock" className="lg" disabled>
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
                      <Button variant="tint" icon="person" className="lg" onClick={() => detail(elder.id)}>
                        Hồ sơ nhanh
                      </Button>
                    )}
                    <Link to={`/staff/alerts/${a.id}`} className="btn primary lg">
                      <Icon name="open_in_new" size={16} />
                      Mở xử lý chi tiết
                    </Link>
                  </div>
                </div>
              </article>
            );
          })}
        </div>

        {/* Cột phải: Hộ đang giao cho Staff */}
        <section className="card flush">
          <div className="card-head line">
            <h2><Icon name="family_restroom" size={20} />Hộ đang trực ({currentStaff?.staffCode})</h2>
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
              <div className={`family ${hasAlert ? 'alert-highlight' : ''}`} key={f.id}>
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
                    <Button variant="outline" onClick={() => detail(f.id)}>Hồ sơ</Button>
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
  const [scopeTab, setScopeTab] = useState('mine');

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
        sub={`Hiển thị các hộ gia đình theo lịch ca trực của ${currentStaff?.fullName} (${currentStaff?.staffCode}).`}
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
          head={['Người cao tuổi & Địa chỉ', 'Người thân khẩn cấp', 'Camera & Đồng hồ', 'Ca trực phụ trách', 'Trạng thái', 'Thao tác']}
          empty={
            scopeTab === 'mine'
              ? `${currentStaff?.fullName} hiện chưa được phân công hộ gia đình nào trong ca đang mở.`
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
                    <Button variant="outline" onClick={() => detail(f.id)}>Hồ sơ</Button>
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
