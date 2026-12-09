import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead } from '../components/ui.jsx';
import { ALERT_SOURCES, ALERT_STATUS_META, SEVERITY_META } from '../data/mock.js';
import { formatRelativeTime, formatTimeHHMM, getAlertById } from '../services/alertService.js';
import { USE_MOCK } from '../services/apiClient.js';
import { useStore } from '../store.jsx';
import cameraImg from '../assets/camera.jpg';

export function AlertDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const {
    alerts,
    families,
    staffs,
    currentStaff,
    acknowledgeAlert,
    resolveAlert,
    appendAlertNote,
    notify,
  } = useStore();

  const [note, setNote] = useState('');
  const [errMsg, setErrMsg] = useState('');
  const [detailAlert, setDetailAlert] = useState(null);
  const [detailLoading, setDetailLoading] = useState(!USE_MOCK);
  const [localNotes, setLocalNotes] = useState([]);

  const loadDetail = useCallback(async () => {
    if (USE_MOCK) return;
    setDetailLoading(true);
    try {
      const data = await getAlertById(id);
      setDetailAlert(data);
    } catch (err) {
      setDetailAlert(null);
      if (err?.status && err.status !== 404) {
        setErrMsg(err.message || 'Không tải được chi tiết cảnh báo từ máy chủ.');
      }
    } finally {
      setDetailLoading(false);
    }
  }, [id]);

  useEffect(() => {
    if (USE_MOCK) return undefined;
    let cancelled = false;
    const timer = setTimeout(() => {
      if (!cancelled) loadDetail();
    }, 0);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [loadDetail]);

  const storeAlert = alerts.find((a) => a.id === id);
  const alert = detailAlert
    ? {
        ...storeAlert,
        ...detailAlert,
        status: storeAlert?.status || detailAlert.status,
        occurrenceCount: Math.max(storeAlert?.occurrenceCount || 1, detailAlert.occurrenceCount || 1),
        acknowledgedBy: storeAlert?.acknowledgedBy || detailAlert.acknowledgedBy,
        acknowledgedById: storeAlert?.acknowledgedById || detailAlert.acknowledgedById,
        timeline: [...(detailAlert.timeline || []), ...localNotes],
      }
    : storeAlert;

  if (detailLoading && !alert) {
    return (
      <div className="card empty">
        <p>Đang tải chi tiết cảnh báo <b>{id}</b> từ hệ thống...</p>
      </div>
    );
  }

  if (!alert) {
    return (
      <div className="card empty">
        <p>Không tìm thấy cảnh báo mã <b>{id}</b>.</p>
        <div style={{ marginTop: 12 }}>
          <Button variant="primary" onClick={() => navigate('/staff')}>Quay lại danh sách cảnh báo</Button>
        </div>
      </div>
    );
  }

  const elder = alert.elderDetail || families.find((f) => f.id === alert.elderlyId);
  const assignedStaff = staffs.find((s) => s.id === alert.assignedStaffId);
  const assignedLabel = assignedStaff
    ? `${assignedStaff.fullName} (${assignedStaff.staffCode})`
    : (alert.assignedStaffName || 'Chưa gán');
  const srcMeta = ALERT_SOURCES[alert.sourceType] || ALERT_SOURCES.WATCH_SOS;
  const sevMeta = SEVERITY_META[alert.severity] || SEVERITY_META.HIGH;
  const stMeta = ALERT_STATUS_META[alert.status] || ALERT_STATUS_META.NEW;

  const isClosed = alert.status === 'RESOLVED' || alert.status === 'FALSE_ALARM';
  const lockedByOther =
    alert.status === 'ACKNOWLEDGED' &&
    alert.acknowledgedById &&
    currentStaff &&
    alert.acknowledgedById !== currentStaff.id;

  // Tiếp nhận xử lý sự cố và khóa cảnh báo cho nhân viên hiện tại
  const handleAck = async () => {
    setErrMsg('');
    try {
      await acknowledgeAlert(alert.id);
      if (!USE_MOCK) await loadDetail();
    } catch (err) {
      setErrMsg(err.message);
      notify(err.message);
    }
  };

  // Đóng cảnh báo (RESOLVED hoặc FALSE_ALARM) kèm ghi chú xác minh của nhân viên
  const handleResolve = async (nextStatus) => {
    setErrMsg('');
    try {
      await resolveAlert(alert.id, nextStatus, note.trim());
      setNote('');
      if (!USE_MOCK) await loadDetail();
    } catch (err) {
      setErrMsg(err.message);
    }
  };

  const addLocalTimelineEntry = async (text) => {
    if (USE_MOCK) {
      await appendAlertNote(alert.id, text);
      return;
    }
    const actorLabel = currentStaff
      ? `${currentStaff.fullName} (${currentStaff.staffCode})`
      : 'Nhân viên trực';
    setLocalNotes((prev) => [...prev, { at: new Date().toISOString(), actor: actorLabel, text }]);
  };

  // Ghi nhận cuộc gọi liên hệ người thân khẩn cấp vào nhật ký sự cố (Incident Timeline)
  const handleCallRelative = async () => {
    if (!elder) return;
    await addLocalTimelineEntry(
      `Gọi điện cho người thân: ${elder.relative} (${elder.relation}) · ${elder.phone}.`
    );
    notify(`Đang kết nối gọi ${elder.relative} · ${elder.phone}`);
  };

  // Mô phỏng khởi tạo cuộc gọi xác minh thoại 2 chiều qua đồng hồ (Preview Iteration 2)
  const handlePreviewVoice = async () => {
    await addLocalTimelineEntry(
      '[Mô phỏng] Khởi tạo cuộc gọi xác minh thoại tới Đồng hồ người cao tuổi.'
    );
    notify('Đã ghi nhận mô phỏng cuộc gọi xác minh thoại.');
  };

  // Mô phỏng an toàn bước điều phối cấp cứu 115 (chỉ ghi log, tuyệt đối không gọi thật)
  const handlePreview115 = async () => {
    if (!window.confirm('[MÔ PHỎNG AN TOÀN] Ghi nhận điều phối cấp cứu 115 vào nhật ký sự cố? (Không thực hiện cuộc gọi thật)')) {
      return;
    }
    await addLocalTimelineEntry(
      `[MÔ PHỎNG] Ghi nhận yêu cầu điều phối cấp cứu 115 tới địa chỉ: ${elder?.address || 'N/A'}.`
    );
    notify('Đã ghi nhận log điều phối 115 mô phỏng (không gọi thật).');
  };

  const vitals = alert.vitalsSnapshot || {
    bpm: elder?.bpm ?? '--',
    spo2: elder?.spo2 ?? '--',
    battery: elder?.watchBattery ?? '--',
    watchOnline: elder?.watchOnline ?? true,
  };

  const hrHigh = typeof vitals.bpm === 'number' && (vitals.bpm >= 105 || vitals.bpm <= 50);
  const spo2Low = typeof vitals.spo2 === 'number' && vitals.spo2 <= 93;

  return (
    <>
      <PageHead
        title={`Chi tiết Cảnh báo ${alert.id}`}
        sub={`${srcMeta.label} · Phát lúc ${formatTimeHHMM(alert.createdAt)} (${formatRelativeTime(alert.lastTriggeredAt)})`}
      >
        <div className="row wrap">
          <Button variant="outline" icon="arrow_back" className="lg" onClick={() => navigate('/staff')}>
            Danh sách cảnh báo
          </Button>
          {alert.status === 'NEW' && (
            <Button variant="primary" icon="how_to_reg" className="lg" onClick={handleAck}>
              Tiếp nhận xử lý (Acknowledge)
            </Button>
          )}
        </div>
      </PageHead>

      {errMsg && (
        <div className="alert-banner danger" role="alert">
          <Icon name="lock" size={18} />
          <span>{errMsg}</span>
        </div>
      )}

      {lockedByOther && (
        <div className="alert-banner warn" role="status">
          <Icon name="lock" size={18} />
          <span>
            Cảnh báo này đang được khóa bởi <b>{alert.acknowledgedBy}</b> từ lúc{' '}
            {formatTimeHHMM(alert.acknowledgedAt)}. Bạn đang xem dưới tư cách{' '}
            <b>{currentStaff?.fullName} ({currentStaff?.staffCode})</b> nên không thể nhận trùng.
          </span>
        </div>
      )}

      <div className="card">
        <div className="row between wrap">
          <div className="row wrap">
            <Badge tone={srcMeta.tone}>{srcMeta.short}</Badge>
            <Badge tone={sevMeta.tone}>Mức độ: {sevMeta.label}</Badge>
            <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
            {alert.occurrenceCount > 1 && (
              <Badge tone="purple">Lặp lại ×{alert.occurrenceCount} lần (Dedup 120s)</Badge>
            )}
            {alert.isSimulated && <Badge tone="orange">[SIMULATED]</Badge>}
          </div>
          <small className="strong">
            Phụ trách theo ca:{' '}
            <b className="dark">{assignedLabel}</b>
            {alert.acknowledgedBy && (
              <>
                {' '}· Đã tiếp nhận: <b className="ok-text">{alert.acknowledgedBy}</b>
              </>
            )}
          </small>
        </div>
        <h2 style={{ marginTop: 10, fontSize: 19 }}>{alert.title}</h2>
        <p style={{ color: 'var(--muted)', marginTop: 4 }}>{alert.description}</p>
      </div>

      <div className="detail-grid">
        <div className="stack">
          <section className="card">
            <div className="card-head">
              <h2><Icon name="videocam" size={20} />Ảnh chụp / Giám sát Camera AI</h2>
              <Badge tone="teal">
                {alert.cameraInfo?.camId || elder?.cam} · {alert.cameraInfo?.room || elder?.room}
              </Badge>
            </div>
            <div className="detail-cam">
              <img src={cameraImg} alt="Camera AI snapshot" />
              <span className="cam-id">
                {alert.cameraInfo?.camId || elder?.cam} · {alert.isSimulated ? 'SIMULATED' : 'AI SNAPSHOT'}
              </span>
              <span className="cam-time">{formatTimeHHMM(alert.lastTriggeredAt)}</span>
              {alert.cameraInfo?.confidence && (
                <span className="cam-caption">
                  Độ tin cậy nhận diện AI: {alert.cameraInfo.confidence}% · {alert.cameraInfo.room}
                </span>
              )}
            </div>
            <small style={{ marginTop: 8 }}>
              Lưu ý: Khung hình mô phỏng cho Iteration 1 (khi tích hợp AI Camera pipeline sẽ hiển thị snapshot/WebRTC trực tiếp).
            </small>
          </section>

          <section className="card">
            <div className="card-head">
              <h2><Icon name="monitor_heart" size={20} />Chỉ số Sinh tồn Đồng hồ AI mới nhất</h2>
              <Badge tone={vitals.watchOnline ? 'green' : 'red'}>
                {vitals.watchOnline ? 'Đồng hồ trực tuyến' : 'Mất kết nối'}
              </Badge>
            </div>
            <div className="grid-3">
              <div className={`vital-box ${hrHigh ? 'danger' : ''}`}>
                <small>Nhịp tim (HR)</small>
                <strong>{vitals.bpm} <span>bpm</span></strong>
                <small className={hrHigh ? 'danger-text' : 'ok-text'}>
                  {hrHigh ? 'Vượt ngưỡng an toàn' : 'Trong ngưỡng ổn định'}
                </small>
              </div>
              <div className={`vital-box ${spo2Low ? 'danger' : ''}`}>
                <small>Oxy máu (SpO2)</small>
                <strong>{vitals.spo2}<span>%</span></strong>
                <small className={spo2Low ? 'danger-text' : 'ok-text'}>
                  {spo2Low ? 'SpO2 thấp (<94%)' : 'Bình thường (≥95%)'}
                </small>
              </div>
              <div className="vital-box">
                <small>Pin Đồng hồ</small>
                <strong>{vitals.battery}<span>%</span></strong>
                <small>Cập nhật {formatTimeHHMM(vitals.measuredAt || alert.lastTriggeredAt)}</small>
              </div>
            </div>
          </section>

          <section className="card">
            <div className="card-head">
              <h2><Icon name="history" size={20} />Nhật ký xử lý sự cố (Incident Timeline)</h2>
              <Badge tone="teal">{alert.timeline.length} sự kiện</Badge>
            </div>
            <div className="timeline">
              {alert.timeline.map((item, idx) => (
                <div className="timeline-item" key={`${item.at}-${idx}`}>
                  <span className="timeline-dot" />
                  <div className="grow">
                    <div className="row between wrap">
                      <b>{item.actor}</b>
                      <small>{formatTimeHHMM(item.at)}</small>
                    </div>
                    <p>{item.text}</p>
                  </div>
                </div>
              ))}
            </div>
          </section>
        </div>

        <div className="stack">
          {elder && (
            <section className="card side-card">
              <div className="card-head" style={{ marginBottom: 4 }}>
                <h2><Icon name="elderly" size={20} />Hồ sơ Người cao tuổi</h2>
                {elder.age != null && <Badge tone="teal">{elder.age} tuổi</Badge>}
              </div>
              <div className="row">
                <Avatar src={elder.avatar} letter={elder.letter} tone={elder.tone} size={48} />
                <div>
                  <b>{elder.name}</b>
                  <small>{elder.address}</small>
                </div>
              </div>
              <div className="kv"><span>Người thân khẩn cấp</span><b>{elder.relative} ({elder.relation})</b></div>
              <div className="kv"><span>Số điện thoại</span><b>{elder.phone}</b></div>
              <div className="kv"><span>Thiết bị Camera</span><b>{elder.cam} · {elder.room}</b></div>
              <div className="info-box">
                <b>Tiền sử & Lưu ý y tế:</b>
                <div style={{ marginTop: 4 }}>{elder.medicalHistory}</div>
              </div>
              <Button variant="primary" icon="call" className="big block" onClick={handleCallRelative}>
                Gọi người thân ({elder.phone})
              </Button>
            </section>
          )}

          <section className="card side-card">
            <div className="card-head" style={{ marginBottom: 4 }}>
              <h2><Icon name="fact_check" size={20} />Thao tác xử lý</h2>
              <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
            </div>

            {alert.status === 'NEW' && (
              <Button variant="primary" icon="how_to_reg" className="big block" onClick={handleAck}>
                Tiếp nhận & Khóa xử lý (Acknowledge)
              </Button>
            )}

            {!isClosed && (
              <>
                <div className="form">
                  <label>
                    Ghi chú kết quả xử lý / xác minh
                    <input
                      placeholder="VD: Đã gọi xác minh với con gái, bác ổn định..."
                      value={note}
                      onChange={(e) => setNote(e.target.value)}
                      disabled={lockedByOther}
                    />
                  </label>
                </div>
                <div className="row">
                  <Button
                    variant="primary"
                    icon="check_circle"
                    className="lg grow"
                    disabled={lockedByOther}
                    onClick={() => handleResolve('RESOLVED')}
                  >
                    Xác nhận an toàn
                  </Button>
                  <Button
                    variant="outline"
                    icon="flag"
                    className="lg grow"
                    disabled={lockedByOther}
                    onClick={() => handleResolve('FALSE_ALARM')}
                  >
                    Báo động giả
                  </Button>
                </div>
              </>
            )}

            {isClosed && (
              <div className="info-box">
                Sự cố đã được đóng với trạng thái <b>{stMeta.label}</b>. Toàn bộ nhật ký được lưu để kiểm toán.
              </div>
            )}

            <div className="iter2-box">
              <div className="row between" style={{ marginBottom: 6 }}>
                <b>Công cụ nâng cao (Iteration 2)</b>
                <Badge tone="purple">Preview</Badge>
              </div>
              <small style={{ marginBottom: 8 }}>
                Tích hợp luồng xác minh thoại 2 chiều và điều phối cấp cứu 115.
              </small>
              <div className="row">
                <Button variant="tint" icon="record_voice_over" className="lg grow" onClick={handlePreviewVoice}>
                  Xác minh thoại
                </Button>
                <Button variant="danger-soft" icon="e911_emergency" className="lg grow" onClick={handlePreview115}>
                  Mô phỏng 115
                </Button>
              </div>
            </div>
          </section>
        </div>
      </div>
    </>
  );
}
