import { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead } from '../components/ui.jsx';
import { ALERT_SOURCES, ALERT_STATUS_META, SEVERITY_META } from '../data/constants.js';
import {
  FALSE_ALARM_REASONS,
  VERIFICATION_STATUS_META,
  dispatchEmergency,
  formatRelativeTime,
  formatTimeHHMM,
  getAlertById,
  replyVoiceVerification,
  sendVoiceVerification,
} from '../services/alertService.js';
import { listTemplates, normalizeTriggerSourceForApi } from '../services/templateService.js';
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
    lastAlertEvent,
    acknowledgeAlert,
    resolveAlert,
    notify,
  } = useStore();

  const [errMsg, setErrMsg] = useState('');
  const [detailAlert, setDetailAlert] = useState(null);
  const [detailLoading, setDetailLoading] = useState(true);
  const [localNotes, setLocalNotes] = useState([]);

  // Bước 1: Xác minh 1 lần qua Đồng hồ
  const [templates, setTemplates] = useState([]);
  const [selectedTemplateId, setSelectedTemplateId] = useState('');
  const [sendingVerify, setSendingVerify] = useState(false);

  // Bước 2: Điều phối 115 & Liên hệ Người giám hộ
  const [dispatchHotline, setDispatchHotline] = useState('115');
  const [dispatchUnit, setDispatchUnit] = useState('Trung tâm Cấp cứu 115');
  const [symptomsNote, setSymptomsNote] = useState('');
  const [guardianNotified, setGuardianNotified] = useState(true);
  const [dispatching, setDispatching] = useState(false);

  // Bước 3: Kết luận & Báo động giả
  const [falseAlarmReason, setFalseAlarmReason] = useState('');
  const [remeasureRequested, setRemeasureRequested] = useState(false);
  const [note, setNote] = useState('');
  const [resolving, setResolving] = useState(false);

  const loadDetail = useCallback(async () => {
    setDetailLoading(true);
    try {
      const data = await getAlertById(id);
      setDetailAlert(data);
      if (data?.elderDetail?.localEmergencyPhone) {
        setDispatchHotline(data.elderDetail.localEmergencyPhone);
      }
    } catch (err) {
      setDetailAlert(null);
      if (err?.status && err.status !== 404) {
        setErrMsg(err.message || 'Không tải được chi tiết cảnh báo từ máy chủ.');
      }
    } finally {
      setDetailLoading(false);
    }
  }, [id]);

  // Tải chi tiết sự cố và bộ mẫu câu hỏi xác minh đang kích hoạt từ MySQL
  useEffect(() => {
    let cancelled = false;
    const timer = setTimeout(async () => {
      if (!cancelled) {
        await loadDetail();
      }
      try {
        const list = await listTemplates({ activeOnly: true });
        if (!cancelled) setTemplates(list);
      } catch {
        // Không chặn giao diện nếu không tải được danh sách mẫu
      }
    }, 0);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [loadDetail]);

  // Tự động tải lại chi tiết khi nhận sự kiện SSE khớp với cảnh báo đang mở (VD: đồng hồ phản hồi TÔI ỔN / CẦN GIÚP)
  useEffect(() => {
    if (!lastAlertEvent || lastAlertEvent.alertId !== id) return undefined;
    const timer = setTimeout(() => {
      loadDetail();
    }, 0);
    return () => clearTimeout(timer);
  }, [lastAlertEvent, id, loadDetail]);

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

  const alertSourceType = detailAlert?.sourceType || storeAlert?.sourceType || null;

  // Ưu tiên hiển thị mẫu câu hỏi khớp loại tình huống lên đầu
  const sortedTemplates = !alertSourceType
    ? templates
    : [...templates].sort((a, b) => {
        const apiSrc = normalizeTriggerSourceForApi(alertSourceType);
        const aMatch = a.triggerSource === apiSrc ? 0 : 1;
        const bMatch = b.triggerSource === apiSrc ? 0 : 1;
        if (aMatch !== bMatch) return aMatch - bMatch;
        return (a.sortOrder || 0) - (b.sortOrder || 0);
      });

  const activeTemplate = sortedTemplates.length
    ? (selectedTemplateId
        ? sortedTemplates.find((t) => t.id === selectedTemplateId) || sortedTemplates[0]
        : sortedTemplates[0])
    : null;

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

  const verification = alert.activeVerification || null;
  const verificationMeta = verification
    ? VERIFICATION_STATUS_META[verification.verificationStatus] || VERIFICATION_STATUS_META.PENDING
    : null;
  const dispatchLogs = Array.isArray(alert.dispatchLogs) ? alert.dispatchLogs : [];

  const handleAck = async () => {
    setErrMsg('');
    try {
      await acknowledgeAlert(alert.id);
      await loadDetail();
    } catch (err) {
      setErrMsg(err.message);
      notify(err.message);
    }
  };

  const handleSendVerification = async () => {
    setErrMsg('');
    setSendingVerify(true);
    try {
      await sendVoiceVerification(alert.id, {
        templateId: activeTemplate?.id || null,
        questions: activeTemplate?.questions || null,
      });
      notify('Đã gửi câu hỏi xác minh 1 lần tới Đồng hồ người cao tuổi!');
      await loadDetail();
    } catch (err) {
      setErrMsg(err.message || 'Không gửi được câu hỏi xác minh.');
      notify(err.message || 'Không gửi được câu hỏi xác minh.');
    } finally {
      setSendingVerify(false);
    }
  };

  const handleMarkNoReply = async () => {
    setErrMsg('');
    setSendingVerify(true);
    try {
      await replyVoiceVerification(alert.id, {
        outcome: 'NO_REPLY',
        replyText: 'Quá thời gian chờ — không nhận được phản hồi từ đồng hồ.',
      });
      notify('Đã ghi nhận trạng thái Không phản hồi từ đồng hồ.');
      await loadDetail();
    } catch (err) {
      setErrMsg(err.message || 'Không cập nhật được trạng thái phản hồi.');
    } finally {
      setSendingVerify(false);
    }
  };

  const handleDispatch115 = async (e) => {
    e.preventDefault();
    setErrMsg('');
    if (
      !window.confirm(
        `Xác nhận ghi nhận điều phối cấp cứu (${dispatchHotline || '115'}) tới địa chỉ: ${elder?.address || 'N/A'}?`
      )
    ) {
      return;
    }
    setDispatching(true);
    try {
      await dispatchEmergency(alert.id, {
        dispatchHotline: dispatchHotline.trim() || '115',
        dispatchUnit: dispatchUnit.trim() || 'Trung tâm Cấp cứu 115',
        symptomsNote: symptomsNote.trim(),
        guardianNotified,
      });
      setSymptomsNote('');
      notify('Đã ghi nhận điều phối cấp cứu 115 và thông báo người giám hộ.');
      await loadDetail();
    } catch (err) {
      setErrMsg(err.message || 'Không ghi nhận được điều phối cấp cứu.');
      notify(err.message || 'Không ghi nhận được điều phối cấp cứu.');
    } finally {
      setDispatching(false);
    }
  };

  const handleResolve = async (nextStatus) => {
    setErrMsg('');
    if (nextStatus === 'FALSE_ALARM') {
      if (!falseAlarmReason && !note.trim()) {
        setErrMsg('Vui lòng chọn lý do báo động giả hoặc nhập ghi chú xác minh trước khi đóng.');
        return;
      }
      if (falseAlarmReason === 'OTHER' && !note.trim()) {
        setErrMsg('Vui lòng nhập ghi chú cụ thể khi chọn "Lý do khác".');
        return;
      }
    }
    setResolving(true);
    try {
      await resolveAlert(alert.id, nextStatus, note.trim(), {
        falseAlarmReason: nextStatus === 'FALSE_ALARM' ? falseAlarmReason || null : null,
        remeasureRequested,
        emergencyDispatched: dispatchLogs.length > 0,
        familyContacted: dispatchLogs.some((l) => l.guardianNotified),
        actionTaken:
          nextStatus === 'FALSE_ALARM'
            ? 'FALSE_ALARM'
            : dispatchLogs.length > 0
              ? 'DISPATCH_AMBULANCE'
              : 'VERIFYING',
      });
      setNote('');
      setFalseAlarmReason('');
      setRemeasureRequested(false);
      await loadDetail();
    } catch (err) {
      setErrMsg(err.message || 'Không đóng được sự cố.');
    } finally {
      setResolving(false);
    }
  };

  const addLocalTimelineEntry = async (text) => {
    const actorLabel = currentStaff
      ? `${currentStaff.fullName} (${currentStaff.staffCode})`
      : 'Nhân viên trực';
    setLocalNotes((prev) => [...prev, { at: new Date().toISOString(), actor: actorLabel, text }]);
  };

  const handleCallRelative = async () => {
    if (!elder) return;
    await addLocalTimelineEntry(
      `Gọi điện cho người giám hộ: ${elder.relative} (${elder.relation}) · ${elder.phone}.`
    );
    notify(`Đang kết nối gọi ${elder.relative} · ${elder.phone}`);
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
            {dispatchLogs.length > 0 && <Badge tone="red">Đã điều phối 115</Badge>}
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
              <div className="kv"><span>Người giám hộ</span><b>{elder.relative} ({elder.relation})</b></div>
              <div className="kv"><span>SĐT người giám hộ</span><b>{elder.phone}</b></div>
              <div className="kv"><span>Đầu số cấp cứu khu vực</span><b>{elder.localEmergencyPhone || '115'}</b></div>
              <div className="kv"><span>Thiết bị Camera</span><b>{elder.cam} · {elder.room}</b></div>
              <div className="info-box">
                <b>Tiền sử & Lưu ý y tế:</b>
                <div style={{ marginTop: 4 }}>{elder.medicalHistory}</div>
              </div>
              <Button variant="primary" icon="call" className="big block" onClick={handleCallRelative}>
                Gọi người giám hộ ({elder.phone})
              </Button>
            </section>
          )}

          {/* BƯỚC 1: Xác minh 1 lần qua Đồng hồ (Confirm 1x) */}
          <section className="card side-card">
            <div className="card-head" style={{ marginBottom: 6 }}>
              <h2><Icon name="record_voice_over" size={20} />1. Xác minh 1 lần qua Đồng hồ</h2>
              <Badge tone={verification ? verificationMeta.tone : 'teal'}>
                {verification ? 'Đã gửi (1/1)' : 'Chưa gửi'}
              </Badge>
            </div>

            {!verification ? (
              <div className="form">
                <label>
                  Chọn bộ câu hỏi xác minh
                  <select
                    value={activeTemplate?.id || ''}
                    onChange={(e) => setSelectedTemplateId(e.target.value)}
                    disabled={isClosed || lockedByOther || sendingVerify}
                  >
                    {sortedTemplates.length === 0 && (
                      <option value="">Chưa có mẫu câu hỏi đang bật</option>
                    )}
                    {sortedTemplates.map((tpl) => (
                      <option key={tpl.id} value={tpl.id}>
                        {tpl.title} ({tpl.questions?.length || 0} câu)
                      </option>
                    ))}
                  </select>
                </label>

                {activeTemplate?.questions?.length > 0 && (
                  <div className="info-box">
                    <b>Nội dung hiển thị trên Đồng hồ người cao tuổi:</b>
                    <ol style={{ margin: '6px 0 0 18px', padding: 0, fontSize: 13 }}>
                      {activeTemplate.questions.map((q, i) => (
                        <li key={i} style={{ marginBottom: 2 }}>{q}</li>
                      ))}
                    </ol>
                  </div>
                )}

                <Button
                  variant="primary"
                  icon="send"
                  className="big block"
                  disabled={isClosed || lockedByOther || sendingVerify || !activeTemplate}
                  onClick={handleSendVerification}
                >
                  {sendingVerify ? 'Đang gửi tới Đồng hồ...' : 'Gửi xác minh 1 lần tới Đồng hồ'}
                </Button>
              </div>
            ) : (
              <div className="stack" style={{ gap: 8 }}>
                <div className={`alert-banner ${verification.verificationStatus === 'REPLIED_NEED_HELP' ? 'danger' : verification.verificationStatus === 'REPLIED_SAFE' ? 'ok' : 'warn'}`}>
                  <Icon name={verificationMeta.icon} size={18} />
                  <span>
                    <b>{verificationMeta.label}</b>
                    {verification.verificationSentAt && (
                      <> · Gửi lúc {formatTimeHHMM(verification.verificationSentAt)}</>
                    )}
                  </span>
                </div>

                {verification.questions?.length > 0 && (
                  <div className="info-box">
                    <b>Câu hỏi đã gửi:</b>
                    <ol style={{ margin: '4px 0 0 18px', padding: 0, fontSize: 13 }}>
                      {verification.questions.map((q, i) => (
                        <li key={i}>{q}</li>
                      ))}
                    </ol>
                  </div>
                )}

                {verification.elderConfirmReply && (
                  <div className="kv">
                    <span>Phản hồi từ đồng hồ</span>
                    <b>
                      {verification.elderConfirmReply}
                      {verification.verificationRepliedAt && ` (${formatTimeHHMM(verification.verificationRepliedAt)})`}
                    </b>
                  </div>
                )}

                {verification.verificationStatus === 'PENDING' && !isClosed && !lockedByOther && (
                  <Button
                    variant="outline"
                    icon="phone_missed"
                    className="block"
                    disabled={sendingVerify}
                    onClick={handleMarkNoReply}
                  >
                    Đánh dấu Không phản hồi (Quá giờ)
                  </Button>
                )}
              </div>
            )}
          </section>

          {/* BƯỚC 2: Điều phối cấp cứu 115 & Thông báo người giám hộ */}
          <section className="card side-card">
            <div className="card-head" style={{ marginBottom: 6 }}>
              <h2><Icon name="e911_emergency" size={20} />2. Điều phối Cấp cứu 115</h2>
              <Badge tone={dispatchLogs.length > 0 ? 'red' : 'teal'}>
                {dispatchLogs.length > 0 ? `${dispatchLogs.length} lượt điều phối` : 'Sẵn sàng'}
              </Badge>
            </div>

            {!isClosed && (
              <form className="form" onSubmit={handleDispatch115}>
                <div className="grid-2">
                  <label>
                    Đầu số cấp cứu
                    <input
                      value={dispatchHotline}
                      onChange={(e) => setDispatchHotline(e.target.value)}
                      placeholder="115"
                      disabled={lockedByOther || dispatching}
                    />
                  </label>
                  <label>
                    Đơn vị tiếp nhận
                    <input
                      value={dispatchUnit}
                      onChange={(e) => setDispatchUnit(e.target.value)}
                      placeholder="Trung tâm Cấp cứu 115"
                      disabled={lockedByOther || dispatching}
                    />
                  </label>
                </div>

                <label>
                  Tình trạng hiện trường / Triệu chứng
                  <input
                    value={symptomsNote}
                    onChange={(e) => setSymptomsNote(e.target.value)}
                    placeholder="VD: Bác ngã tại phòng khách, đau chân trái, tỉnh táo..."
                    disabled={lockedByOther || dispatching}
                  />
                </label>

                <label className="row tight" style={{ flexDirection: 'row', alignItems: 'center' }}>
                  <input
                    type="checkbox"
                    checked={guardianNotified}
                    onChange={(e) => setGuardianNotified(e.target.checked)}
                    disabled={lockedByOther || dispatching}
                    style={{ width: 16, height: 16 }}
                  />
                  <span>
                    Đồng thời gửi thông báo cho Người giám hộ ({elder?.relative || 'Người thân'} · {elder?.phone || 'N/A'})
                  </span>
                </label>

                <Button
                  type="submit"
                  variant="danger-soft"
                  icon="ambulance"
                  className="big block"
                  disabled={lockedByOther || dispatching}
                >
                  {dispatching ? 'Đang ghi nhận điều phối...' : `Ghi nhận điều phối ${dispatchHotline || '115'} & Báo người giám hộ`}
                </Button>
              </form>
            )}

            {dispatchLogs.length > 0 && (
              <div className="stack" style={{ gap: 8, marginTop: 8 }}>
                {dispatchLogs.map((log) => (
                  <div className="info-box" key={log.id}>
                    <div className="row between wrap" style={{ marginBottom: 4 }}>
                      <b>{log.dispatchUnit || 'Trung tâm 115'} ({log.dispatchHotline})</b>
                      <Badge tone="red">{formatTimeHHMM(log.dispatchedAt)}</Badge>
                    </div>
                    <div style={{ fontSize: 13 }}>
                      Địa chỉ: <b>{log.elderAddressSnapshot || 'N/A'}</b>
                    </div>
                    {log.symptomsNote && (
                      <div style={{ fontSize: 13, marginTop: 2 }}>Triệu chứng: {log.symptomsNote}</div>
                    )}
                    <div style={{ fontSize: 12, color: 'var(--muted)', marginTop: 4 }}>
                      Người giám hộ: {log.guardianName || 'N/A'} ({log.guardianPhone || 'N/A'}) ·{' '}
                      {log.guardianNotified ? 'Đã thông báo' : 'Chưa thông báo'}
                    </div>
                  </div>
                ))}
              </div>
            )}
          </section>

          {/* BƯỚC 3: Kết luận & Đóng sự cố / Báo động giả */}
          <section className="card side-card">
            <div className="card-head" style={{ marginBottom: 4 }}>
              <h2><Icon name="fact_check" size={20} />3. Kết luận & Đóng sự cố</h2>
              <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
            </div>

            {alert.status === 'NEW' && (
              <Button variant="primary" icon="how_to_reg" className="big block" onClick={handleAck}>
                Tiếp nhận & Khóa xử lý (Acknowledge)
              </Button>
            )}

            {!isClosed ? (
              <>
                <div className="form">
                  <label>
                    Lý do báo động giả (bắt buộc khi đánh dấu Báo động giả)
                    <select
                      value={falseAlarmReason}
                      onChange={(e) => setFalseAlarmReason(e.target.value)}
                      disabled={lockedByOther || resolving}
                    >
                      <option value="">-- Chọn lý do báo động giả --</option>
                      {FALSE_ALARM_REASONS.map((r) => (
                        <option key={r.value} value={r.value}>{r.label}</option>
                      ))}
                    </select>
                  </label>

                  <label className="row tight" style={{ flexDirection: 'row', alignItems: 'center' }}>
                    <input
                      type="checkbox"
                      checked={remeasureRequested}
                      onChange={(e) => setRemeasureRequested(e.target.checked)}
                      disabled={lockedByOther || resolving}
                      style={{ width: 16, height: 16 }}
                    />
                    <span>Yêu cầu kiểm tra / đo lại chỉ số thiết bị sau sự cố</span>
                  </label>

                  <label>
                    Ghi chú kết quả xử lý chi tiết
                    <input
                      placeholder="VD: Bác bấm nhầm nút SOS, đã xác minh bác khỏe mạnh..."
                      value={note}
                      onChange={(e) => setNote(e.target.value)}
                      disabled={lockedByOther || resolving}
                    />
                  </label>
                </div>

                <div className="row">
                  <Button
                    variant="primary"
                    icon="check_circle"
                    className="lg grow"
                    disabled={lockedByOther || resolving}
                    onClick={() => handleResolve('RESOLVED')}
                  >
                    Hoàn tất & Đóng sự cố
                  </Button>
                  <Button
                    variant="outline"
                    icon="flag"
                    className="lg grow"
                    disabled={lockedByOther || resolving}
                    onClick={() => handleResolve('FALSE_ALARM')}
                  >
                    Báo động giả
                  </Button>
                </div>
              </>
            ) : (
              <div className="info-box">
                Sự cố đã được đóng với trạng thái <b>{stMeta.label}</b>. Toàn bộ nhật ký xác minh, điều phối và kết luận đã được lưu.
              </div>
            )}
          </section>
        </div>
      </div>
    </>
  );
}
