import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import {
  ALERT_SOURCES,
  ALERT_STATUS_META,
  SEVERITY_META,
  SHIFT_TYPES,
  statusTone,
} from '../data/mock.js';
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

function WatchSimulatorPanel() {
  const { families, triggerEmergencyEvent, notify } = useStore();
  const [open, setOpen] = useState(true);
  const [selectedElderlyId, setSelectedElderlyId] = useState(families[0]?.id || 'lan');
  const [timeoutSec, setTimeoutSec] = useState(15);
  const [countdown, setCountdown] = useState(null); // { elderlyId, secondsLeft, total }

  useEffect(() => {
    if (!countdown) return undefined;
    if (countdown.secondsLeft <= 0) {
      const targetId = countdown.elderlyId;
      const total = countdown.total;
      setCountdown(null);
      triggerEmergencyEvent({
        elderlyId: targetId,
        sourceType: 'NO_RESPONSE',
        isSimulated: true,
        note: `Camera Check hỏi thăm sau ${total} giây nhưng người cao tuổi không bấm "Tôi ổn" (auto-fire NO_RESPONSE).`,
      });
      return undefined;
    }
    const timer = setTimeout(() => {
      setCountdown((prev) => (prev ? { ...prev, secondsLeft: prev.secondsLeft - 1 } : null));
    }, 1000);
    return () => clearTimeout(timer);
  }, [countdown, triggerEmergencyEvent]);

  const elderForCountdown = countdown ? families.find((f) => f.id === countdown.elderlyId) : null;

  // Gửi sự kiện cảnh báo giả lập (WATCH_SOS, CAMERA_STROKE, WATCH_VITAL) thẳng lên trạm trực realtime
  const fire = (sourceType, customVitals = null) => {
    triggerEmergencyEvent({
      elderlyId: selectedElderlyId,
      sourceType,
      isSimulated: true,
      customVitals,
    });
  };

  // Bắt đầu đếm ngược Camera Check: nếu hết giờ không bấm "Tôi ổn" sẽ tự động bắn cảnh báo NO_RESPONSE
  const startNoResponseTest = () => {
    setCountdown({ elderlyId: selectedElderlyId, secondsLeft: timeoutSec, total: timeoutSec });
    const elder = families.find((f) => f.id === selectedElderlyId);
    notify(`Đã gửi Camera Check tới Đồng hồ của ${elder?.name}. Đếm ngược ${timeoutSec}s...`);
  };

  // Mô phỏng người cao tuổi bấm xác nhận "Tôi ổn" trên đồng hồ để hủy đếm ngược No-Response
  const confirmImOkay = () => {
    const elder = families.find((f) => f.id === countdown?.elderlyId);
    setCountdown(null);
    notify(`${elder?.name || 'Người cao tuổi'} đã bấm "Tôi ổn" → Hủy cảnh báo NO_RESPONSE.`);
  };

  return (
    <section className="card sim-panel">
      <div className="card-head" style={{ marginBottom: open ? 12 : 0 }}>
        <div className="row wrap">
          <h2><Icon name="science" size={20} />Bộ giả lập Đồng hồ & Camera AI</h2>
          <Badge tone="orange">[MOCK / SIMULATED]</Badge>
        </div>
        <Button variant="outline" icon={open ? 'expand_less' : 'expand_more'} onClick={() => setOpen((v) => !v)}>
          {open ? 'Thu gọn' : 'Mở giả lập'}
        </Button>
      </div>

      {open && (
        <div className="sim-body">
          <div className="sim-controls">
            <label className="sim-field">
              <span>Chọn Người cao tuổi giả lập</span>
              <select value={selectedElderlyId} onChange={(e) => setSelectedElderlyId(e.target.value)}>
                {families.map((f) => (
                  <option key={f.id} value={f.id}>
                    {f.name} ({f.cam})
                  </option>
                ))}
              </select>
            </label>

            <label className="sim-field sm">
              <span>Thời gian chờ No-Response</span>
              <select value={timeoutSec} onChange={(e) => setTimeoutSec(Number(e.target.value))}>
                <option value={10}>10 giây (Test nhanh)</option>
                <option value={15}>15 giây</option>
                <option value={30}>30 giây (Mặc định)</option>
              </select>
            </label>

            <div className="sim-buttons">
              <Button variant="danger" icon="sos" className="lg" onClick={() => fire('WATCH_SOS')}>
                Bắn SOS (Test Dedup 120s)
              </Button>
              <Button
                variant="warn"
                icon="timer"
                className="lg"
                disabled={Boolean(countdown)}
                onClick={startNoResponseTest}
              >
                Camera Check → No-Response
              </Button>
              <Button variant="danger-soft" icon="videocam" className="lg" onClick={() => fire('CAMERA_STROKE')}>
                Fixture Đột quỵ (Camera)
              </Button>
              <Button
                variant="tint"
                icon="monitor_heart"
                className="lg"
                onClick={() => fire('WATCH_VITAL', { bpm: 132, spo2: 88, battery: 72, watchOnline: true })}
              >
                Fixture Sinh tồn (132 bpm)
              </Button>
            </div>
          </div>

          {countdown && (
            <div className="watch-prompt" role="status">
              <div className="row">
                <span className="countdown-ring">{countdown.secondsLeft}s</span>
                <div>
                  <b>Đồng hồ đang rung hỏi thăm: "{elderForCountdown?.name}, bác có ổn không?"</b>
                  <small>
                    Nếu hết {countdown.total} giây không phản hồi, hệ thống sẽ tự động bắn cảnh báo{' '}
                    <b>NO_RESPONSE (CRITICAL)</b> lên trạm trực Staff.
                  </small>
                </div>
              </div>
              <Button variant="primary" icon="thumb_up" className="lg" onClick={confirmImOkay}>
                Người già bấm: "Tôi ổn"
              </Button>
            </div>
          )}

          <small>
            Mẹo kiểm thử: Bấm <b>"Bắn SOS"</b> 2–3 lần liên tiếp cho cùng một người trong vòng 120 giây để xem cơ chế chống trùng lặp tăng badge <b>×N lần</b> thay vì tạo cảnh báo rác.
          </small>
        </div>
      )}
    </section>
  );
}

export function StaffAlerts() {
  const {
    alerts,
    families,
    staffs,
    shifts,
    currentStaff,
    acknowledgeAlert,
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
        sub="Tiếp nhận & kiểm tra cảnh báo từ 4 nguồn: Camera Đột quỵ, Đồng hồ Sinh tồn, Đồng hồ SOS và Không phản hồi (No-Response)"
      >
        <div className="row wrap">
          <Badge tone={newCount > 0 ? 'red' : 'green'}>
            {newCount > 0 ? `${newCount} cảnh báo chờ tiếp nhận` : 'Không có cảnh báo mới'}
          </Badge>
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

      <WatchSimulatorPanel />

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
              Không có cảnh báo nào khớp bộ lọc hiện tại. Thử dùng <b>Bộ giả lập</b> phía trên để bắn thử cảnh báo!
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
                      <span className="cam-caption">{elder?.room} · {a.vitalsSnapshot?.bpm} bpm / SpO2 {a.vitalsSnapshot?.spo2}%</span>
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
                      {elder?.name || a.elderlyId} — <span className="alert-sub">{a.title}</span>
                    </h3>
                    <p>{a.description}</p>

                    <div className="row between wrap" style={{ marginTop: 6 }}>
                      <small className="strong">
                        Phụ trách: <b className="dark">{assigned ? `${assigned.fullName} (${assigned.staffCode})` : 'Chưa gán'}</b>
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
