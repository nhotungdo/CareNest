import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import {
  ALERT_SOURCES,
  ALERT_STATUS_META,
  SEVERITY_META,
  SHIFT_TYPES,
  TODAY,
  addDays,
  formatDateVi,
} from '../data/constants.js';
import { formatTimeHHMM } from '../services/alertService.js';
import {
  DEFAULT_HANDOVER_CHECKLIST,
  acknowledgeShiftHandover,
  createShiftHandover,
  getShiftBriefing,
} from '../services/handoverService.js';
import { useStore } from '../store.jsx';

function detectCurrentWorkShift() {
  const hr = new Date().getHours();
  if (hr >= 7 && hr < 15) return 'MORNING';
  if (hr >= 15 && hr < 23) return 'AFTERNOON';
  return 'NIGHT';
}

export function StaffBriefing() {
  const { currentStaff, shifts, match, notify } = useStore();
  const yesterday = addDays(TODAY, -1);

  const [selectedDate, setSelectedDate] = useState(TODAY);
  const [shiftFilter, setShiftFilter] = useState('ALL');
  const [activeTab, setActiveTab] = useState('overview'); // overview | handovers
  const [briefing, setBriefing] = useState(null);
  const [loading, setLoading] = useState(true);
  const [errMsg, setErrMsg] = useState('');

  // Drawer lập biên bản bàn giao ca
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [saving, setSaving] = useState(false);
  const [formErr, setFormErr] = useState('');
  const [form, setForm] = useState(() => ({
    shiftDate: TODAY,
    workShift: detectCurrentWorkShift(),
    summaryNote: '',
    urgentCasesNote: '',
    deviceIssuesNote: '',
    checklist: DEFAULT_HANDOVER_CHECKLIST.map((c) => ({ ...c })),
  }));

  // Ghi chú phản hồi khi Staff ca sau xác nhận nhận ca
  const [ackNotes, setAckNotes] = useState({});
  const [ackingId, setAckingId] = useState('');

  const loadBriefing = useCallback(async () => {
    setLoading(true);
    setErrMsg('');
    try {
      const data = await getShiftBriefing({
        date: selectedDate,
        workShift: shiftFilter,
      });
      setBriefing(data);
    } catch (err) {
      setErrMsg(err.message || 'Không tải được dữ liệu họp ca từ cơ sở dữ liệu.');
    } finally {
      setLoading(false);
    }
  }, [selectedDate, shiftFilter]);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadBriefing();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadBriefing]);

  const kpi = briefing?.kpi || {
    openAlertsCount: 0,
    resolvedTodayCount: 0,
    dispatched115Count: 0,
    falseAlarmCount: 0,
    deviceAttentionCount: 0,
    remeasureRequestedCount: 0,
    pendingHandoversCount: 0,
    acknowledgedHandoversCount: 0,
  };

  const openAlerts = (briefing?.openAlerts || []).filter((a) =>
    match(a.elderFullName, a.triggerSource, a.description, a.assignedStaffName, a.acknowledgedByStaffName)
  );
  const recentDispatches = briefing?.recentDispatches || [];
  const elderHealthList = (briefing?.elderHealthList || []).filter((e) =>
    match(e.fullName, e.homeAddress, e.guardianName, e.guardianPhone, e.cameraSerialNumber)
  );
  const handovers = (briefing?.handovers || []).filter((h) =>
    match(h.handedOverByStaffName, h.receivedByStaffName, h.summaryNote, h.urgentCasesNote, h.deviceIssuesNote)
  );

  const openCreateDrawer = () => {
    const matchingShift = shifts.find(
      (s) => s.shiftDate === selectedDate && (shiftFilter === 'ALL' || s.shiftType === shiftFilter)
    );
    setForm({
      shiftId: matchingShift?.id || null,
      shiftDate: selectedDate,
      workShift: shiftFilter !== 'ALL' ? shiftFilter : (matchingShift?.shiftType || detectCurrentWorkShift()),
      summaryNote: '',
      urgentCasesNote: openAlerts.length
        ? `Còn ${openAlerts.length} cảnh báo đang mở cần ca sau tiếp nhận/theo sát.`
        : '',
      deviceIssuesNote: '',
      checklist: DEFAULT_HANDOVER_CHECKLIST.map((c) => ({ ...c })),
    });
    setFormErr('');
    setDrawerOpen(true);
  };

  const toggleChecklistItem = (idx) => {
    setForm((prev) => ({
      ...prev,
      checklist: prev.checklist.map((item, i) =>
        i === idx ? { ...item, checked: !item.checked } : item
      ),
    }));
  };

  const handleSubmitHandover = async (e) => {
    e.preventDefault();
    setFormErr('');
    setSaving(true);
    try {
      await createShiftHandover(form);
      notify('Đã gửi biên bản họp ca & bàn giao thành công!');
      setDrawerOpen(false);
      setActiveTab('handovers');
      await loadBriefing();
    } catch (err) {
      setFormErr(err.message || 'Không lưu được biên bản bàn giao ca.');
    } finally {
      setSaving(false);
    }
  };

  const handleAcknowledge = async (handoverId) => {
    setAckingId(handoverId);
    try {
      await acknowledgeShiftHandover(handoverId, ackNotes[handoverId] || '');
      notify('Đã xác nhận tiếp nhận bàn giao ca!');
      setAckNotes((prev) => ({ ...prev, [handoverId]: '' }));
      await loadBriefing();
    } catch (err) {
      notify(err.message || 'Không xác nhận được biên bản bàn giao.');
    } finally {
      setAckingId('');
    }
  };

  return (
    <>
      <PageHead
        title="Dashboard Họp ca & Bàn giao ca"
        sub="Tổng hợp realtime từ cơ sở dữ liệu: sự cố tồn đọng, điều phối 115, sức khỏe thiết bị và biên bản giao nhận giữa 3 ca trực"
      >
        <div className="row wrap">
          <Button variant="outline" icon="refresh" className="lg" onClick={loadBriefing} disabled={loading}>
            {loading ? 'Đang tải...' : 'Làm mới'}
          </Button>
          <Button variant="primary" icon="assignment_turned_in" className="lg" onClick={openCreateDrawer}>
            Lập biên bản bàn giao ca
          </Button>
        </div>
      </PageHead>

      {/* Thanh chọn Ngày & Ca họp */}
      <div className="card date-nav-bar">
        <div className="row wrap" style={{ gap: 8 }}>
          <Button
            variant="outline"
            icon="chevron_left"
            onClick={() => setSelectedDate(addDays(selectedDate, -1))}
          >
            Ngày trước
          </Button>
          <Button
            variant={selectedDate === yesterday ? 'primary' : 'soft'}
            onClick={() => setSelectedDate(yesterday)}
          >
            Hôm qua
          </Button>
          <Button
            variant={selectedDate === TODAY ? 'primary' : 'soft'}
            onClick={() => setSelectedDate(TODAY)}
          >
            Hôm nay
          </Button>
          <input
            type="date"
            className="date-input"
            value={selectedDate}
            onChange={(e) => e.target.value && setSelectedDate(e.target.value)}
            aria-label="Chọn ngày họp ca"
          />
          <Button
            variant="outline"
            icon="chevron_right"
            onClick={() => setSelectedDate(addDays(selectedDate, 1))}
          >
            Ngày sau
          </Button>
        </div>

        <div className="row tight wrap">
          <b style={{ fontSize: 13.5 }}>{formatDateVi(selectedDate)}</b>
          <Tabs
            value={shiftFilter}
            onChange={setShiftFilter}
            items={[
              ['ALL', 'Tất cả ca'],
              ['MORNING', 'Ca sáng'],
              ['AFTERNOON', 'Ca chiều'],
              ['NIGHT', 'Ca đêm'],
            ]}
          />
        </div>
      </div>

      {errMsg && (
        <div className="alert-banner danger" role="alert">
          <Icon name="error" size={18} />
          <span>{errMsg}</span>
        </div>
      )}

      {/* 4 KPI tổng hợp thật từ MySQL */}
      <div className="grid-4">
        <div className="card stat clickable" onClick={() => setActiveTab('overview')}>
          <div>
            <small>Sự cố đang mở cần bàn giao</small>
            <strong>{kpi.openAlertsCount}</strong>
            <small className={kpi.openAlertsCount > 0 ? 'danger-text' : 'ok-text'}>
              {kpi.openAlertsCount > 0 ? 'Cần ca sau tiếp nhận ngay' : 'Hàng đợi sạch, an toàn'}
            </small>
          </div>
          <span className={`square lg ${kpi.openAlertsCount > 0 ? 'red' : 'green'}`}>
            <Icon name="notifications_active" size={22} />
          </span>
        </div>

        <div className="card stat clickable" onClick={() => setActiveTab('overview')}>
          <div>
            <small>Đã xử lý trong ngày</small>
            <strong>{kpi.resolvedTodayCount}</strong>
            <small>
              115: <b>{kpi.dispatched115Count}</b> · Báo giả: <b>{kpi.falseAlarmCount}</b>
            </small>
          </div>
          <span className="square lg teal"><Icon name="e911_emergency" size={22} /></span>
        </div>

        <div className="card stat clickable" onClick={() => setActiveTab('overview')}>
          <div>
            <small>Hộ & Thiết bị cần lưu ý</small>
            <strong>{kpi.deviceAttentionCount}</strong>
            <small className={kpi.deviceAttentionCount > 0 ? 'warn-text' : 'ok-text'}>
              Yêu cầu đo lại: {kpi.remeasureRequestedCount} hộ
            </small>
          </div>
          <span className={`square lg ${kpi.deviceAttentionCount > 0 ? 'orange' : 'teal'}`}>
            <Icon name="watch" size={22} />
          </span>
        </div>

        <div className="card stat clickable" onClick={() => setActiveTab('handovers')}>
          <div>
            <small>Biên bản bàn giao ca</small>
            <strong>{handovers.length}</strong>
            <small className={kpi.pendingHandoversCount > 0 ? 'warn-text' : 'ok-text'}>
              {kpi.pendingHandoversCount > 0
                ? `${kpi.pendingHandoversCount} chờ ca sau xác nhận`
                : `${kpi.acknowledgedHandoversCount} đã xác nhận nhận ca`}
            </small>
          </div>
          <span className="square lg purple"><Icon name="groups" size={22} /></span>
        </div>
      </div>

      {/* Chuyển 2 tab toàn chiều rộng */}
      <div className="view-bar">
        <Tabs
          value={activeTab}
          onChange={setActiveTab}
          items={[
            ['overview', `Tổng hợp tình hình ca (${openAlerts.length} sự cố mở · ${elderHealthList.length} hộ)`],
            ['handovers', `Sổ biên bản bàn giao (${handovers.length})`],
          ]}
        />
        <small>
          {activeTab === 'overview'
            ? 'Dữ liệu tổng hợp trực tiếp từ cảnh báo, nhật ký 115, camera và đồng hồ trong MySQL.'
            : 'Ca trước lập biên bản kèm checklist → Ca sau bấm Xác nhận nhận ca để lưu kiểm toán.'}
        </small>
      </div>

      {/* TAB 1: Tổng hợp tình hình ca (Tự động từ DB) */}
      {activeTab === 'overview' && (
        <div className="stack">
          <section className="card flush">
            <div className="card-head pad">
              <h2><Icon name="warning" size={20} />Sự cố đang mở cần bàn giao gấp</h2>
              <Badge tone={openAlerts.length > 0 ? 'red' : 'green'}>
                {openAlerts.length > 0 ? `${openAlerts.length} sự cố đang mở` : 'Không có sự cố tồn đọng'}
              </Badge>
            </div>
            <Table
              head={['Người cao tuổi', 'Nguồn & Mức độ', 'Trạng thái & Người giữ khóa', 'Thời điểm', 'Thao tác']}
              empty="Không có sự cố nào còn mở. Hàng đợi đang an toàn!"
            >
              {openAlerts.map((a) => {
                const srcKey = a.triggerSource === 'WATCH_VITAL_VIOLATION' ? 'WATCH_VITAL' : a.triggerSource;
                const srcMeta = ALERT_SOURCES[srcKey] || ALERT_SOURCES.WATCH_SOS;
                const sevMeta = SEVERITY_META[a.severity] || SEVERITY_META.CRITICAL;
                const stKey = a.alertStatus === 'PROCESSING' ? 'ACKNOWLEDGED' : a.alertStatus;
                const stMeta = ALERT_STATUS_META[stKey] || ALERT_STATUS_META.NEW;
                return (
                  <tr key={a.id}>
                    <td>
                      <b>{a.elderFullName}</b>
                      <small>{a.description || 'Cảnh báo khẩn cấp từ hệ thống CareNest'}</small>
                    </td>
                    <td>
                      <div className="row tight wrap">
                        <Badge tone={srcMeta.tone}>{srcMeta.short}</Badge>
                        <Badge tone={sevMeta.tone}>{sevMeta.label}</Badge>
                        {a.occurrenceCount > 1 && <Badge tone="purple">×{a.occurrenceCount}</Badge>}
                      </div>
                    </td>
                    <td>
                      <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
                      <small>
                        {a.acknowledgedByStaffName
                          ? `Đang khóa: ${a.acknowledgedByStaffName}`
                          : `Phụ trách: ${a.assignedStaffName || 'Chưa gán'}`}
                      </small>
                    </td>
                    <td><b>{formatTimeHHMM(a.lastTriggeredAt)}</b></td>
                    <td className="right">
                      <Link to={`/staff/alerts/${a.id}`} className="btn primary">
                        <Icon name="open_in_new" size={15} />
                        Mở xử lý
                      </Link>
                    </td>
                  </tr>
                );
              })}
            </Table>
          </section>

          {recentDispatches.length > 0 && (
            <section className="card flush">
              <div className="card-head pad">
                <h2><Icon name="e911_emergency" size={20} />Các ca đã điều phối Cấp cứu 115 trong ngày</h2>
                <Badge tone="red">{recentDispatches.length} lượt điều phối</Badge>
              </div>
              <Table
                head={['Đơn vị & Đầu số', 'Địa chỉ người cao tuổi', 'Triệu chứng / Ghi chú', 'Người giám hộ', 'Giờ điều phối']}
                empty="Chưa có lượt điều phối cấp cứu 115 nào trong ngày."
              >
                {recentDispatches.map((d) => (
                  <tr key={d.id}>
                    <td>
                      <b>{d.dispatchUnit || 'Trung tâm Cấp cứu 115'}</b>
                      <small>Đầu số: {d.dispatchHotline} · Staff: {d.staffName}</small>
                    </td>
                    <td>{d.elderAddressSnapshot || 'Chưa cập nhật'}</td>
                    <td>{d.symptomsNote || '—'}</td>
                    <td>
                      <b>{d.guardianName || 'Người giám hộ'}</b>
                      <small>{d.guardianPhone || 'N/A'} · {d.guardianNotified ? 'Đã thông báo' : 'Chưa báo'}</small>
                    </td>
                    <td><b>{formatTimeHHMM(d.dispatchedAt)}</b></td>
                  </tr>
                ))}
              </Table>
            </section>
          )}

          <section className="card flush">
            <div className="card-head pad">
              <h2><Icon name="monitor_heart" size={20} />Tình trạng Thiết bị & Sinh tồn các hộ trực</h2>
              <Badge tone="teal">{elderHealthList.length} hộ giám sát</Badge>
            </div>
            <Table
              head={['Người cao tuổi & Người giám hộ', 'Camera AI', 'Đồng hồ & Pin', 'Sinh tồn mới nhất', 'Cần lưu ý khi giao ca']}
              empty="Chưa có dữ liệu hộ giám sát cho ngày này."
            >
              {elderHealthList.map((e) => {
                const flags = [];
                if (e.hasOpenAlert) flags.push(['red', 'Đang có sự cố mở']);
                if (e.remeasureRequested) flags.push(['orange', 'Yêu cầu đo lại thiết bị']);
                if (e.cameraStatus === 'OFFLINE') flags.push(['red', 'Camera offline']);
                if (e.watchConnected === false) flags.push(['red', 'Đồng hồ mất kết nối']);
                if (e.watchBatteryPercent != null && e.watchBatteryPercent < 25) {
                  flags.push(['orange', `Pin yếu (${e.watchBatteryPercent}%)`]);
                }
                if (e.vitalViolated) flags.push(['red', 'Sinh tồn vượt ngưỡng']);

                return (
                  <tr key={e.elderId} className={e.needsAttention ? 'row-editing' : ''}>
                    <td>
                      <b>{e.fullName}</b>
                      <small>{e.guardianName || 'Người giám hộ'} · {e.guardianPhone || '115'}</small>
                    </td>
                    <td>
                      <b>{e.cameraSerialNumber || 'Chưa gán'}</b>
                      <small>{e.cameraRoomName || '—'} · {e.cameraStatus || 'N/A'}</small>
                    </td>
                    <td>
                      <Badge tone={e.watchConnected === false ? 'red' : (e.watchBatteryPercent != null && e.watchBatteryPercent < 25 ? 'orange' : 'green')}>
                        {e.watchConnected === false ? 'Mất kết nối' : `Pin ${e.watchBatteryPercent ?? '--'}%`}
                      </Badge>
                    </td>
                    <td>
                      <b>{e.heartRate ?? '--'} bpm</b>
                      <small>SpO2: {e.spo2 ?? '--'}%</small>
                    </td>
                    <td>
                      {flags.length ? (
                        <div className="row tight wrap">
                          {flags.map(([tone, label]) => (
                            <Badge key={label} tone={tone}>{label}</Badge>
                          ))}
                        </div>
                      ) : (
                        <Badge tone="green">Ổn định</Badge>
                      )}
                    </td>
                  </tr>
                );
              })}
            </Table>
          </section>
        </div>
      )}

      {/* TAB 2: Sổ biên bản họp ca & bàn giao ca */}
      {activeTab === 'handovers' && (
        <div className="stack">
          {!handovers.length && (
            <div className="card empty">
              <p>Chưa có biên bản họp ca nào cho ngày <b>{formatDateVi(selectedDate)}</b>.</p>
              <div style={{ marginTop: 12 }}>
                <Button variant="primary" icon="assignment_turned_in" onClick={openCreateDrawer}>
                  Lập biên bản bàn giao ca đầu tiên
                </Button>
              </div>
            </div>
          )}

          {handovers.map((h) => {
            const shMeta = SHIFT_TYPES[h.workShift] || SHIFT_TYPES.AFTERNOON;
            const isAck = h.handoverStatus === 'ACKNOWLEDGED';
            const isMine = currentStaff && h.handedOverByStaffId === currentStaff.id;
            return (
              <article className="card" key={h.id}>
                <div className="row between wrap" style={{ marginBottom: 10 }}>
                  <div className="row tight wrap">
                    <Badge tone={shMeta.tone}>{shMeta.label} ({shMeta.start}–{shMeta.end})</Badge>
                    <Badge tone={isAck ? 'green' : 'orange'}>
                      {isAck ? 'Đã xác nhận nhận ca' : 'Chờ ca sau xác nhận'}
                    </Badge>
                    <Badge tone="teal">Tồn lúc giao: {h.openAlertsSnapshot} SOS</Badge>
                    {h.dispatched115Snapshot > 0 && (
                      <Badge tone="red">115 trong ngày: {h.dispatched115Snapshot}</Badge>
                    )}
                  </div>
                  <small className="strong">
                    Người giao: <b className="dark">{h.handedOverByStaffName} ({h.handedOverByStaffCode || 'STF'})</b> ·{' '}
                    {formatTimeHHMM(h.createdAt)}
                  </small>
                </div>

                <div className="grid-2" style={{ gap: 14 }}>
                  <div className="stack" style={{ gap: 8 }}>
                    <div className="info-box">
                      <b>Tóm tắt diễn biến ca trực:</b>
                      <div style={{ marginTop: 4 }}>{h.summaryNote}</div>
                    </div>
                    {h.urgentCasesNote && (
                      <div className="alert-banner warn">
                        <Icon name="priority_high" size={18} />
                        <div>
                          <b>Hộ nguy cơ cao / Sự cố cần theo sát:</b>
                          <div>{h.urgentCasesNote}</div>
                        </div>
                      </div>
                    )}
                    {h.deviceIssuesNote && (
                      <div className="info-box">
                        <b>Vấn đề Thiết bị (Camera / Đồng hồ):</b>
                        <div style={{ marginTop: 4 }}>{h.deviceIssuesNote}</div>
                      </div>
                    )}
                  </div>

                  <div className="stack" style={{ gap: 8 }}>
                    {h.checklist?.length > 0 && (
                      <div className="info-box">
                        <b>Checklist bàn giao ({h.checklist.filter((c) => c.checked).length}/{h.checklist.length} đạt):</b>
                        <div className="stack" style={{ gap: 4, marginTop: 6 }}>
                          {h.checklist.map((item, idx) => (
                            <div className="row tight" key={idx} style={{ fontSize: 13 }}>
                              <Icon
                                name={item.checked ? 'check_circle' : 'radio_button_unchecked'}
                                size={16}
                                className={item.checked ? 'ok-text' : ''}
                              />
                              <span>{item.label}</span>
                            </div>
                          ))}
                        </div>
                      </div>
                    )}

                    {isAck ? (
                      <div className="alert-banner ok">
                        <Icon name="verified" size={18} />
                        <div>
                          <b>Đã nhận bàn giao bởi {h.receivedByStaffName}</b> lúc {formatTimeHHMM(h.acknowledgedAt)}
                          {h.receiverNote && <div style={{ marginTop: 2 }}>Phản hồi: {h.receiverNote}</div>}
                        </div>
                      </div>
                    ) : !isMine ? (
                      <div className="form" style={{ background: 'var(--soft)', padding: 12, borderRadius: 10 }}>
                        <label>
                          Ghi chú tiếp nhận ca (tuỳ chọn)
                          <input
                            placeholder="VD: Đã nắm tình hình, tiếp quản hàng đợi trực..."
                            value={ackNotes[h.id] || ''}
                            onChange={(e) => setAckNotes((prev) => ({ ...prev, [h.id]: e.target.value }))}
                          />
                        </label>
                        <Button
                          variant="primary"
                          icon="how_to_reg"
                          className="block"
                          disabled={ackingId === h.id}
                          onClick={() => handleAcknowledge(h.id)}
                        >
                          {ackingId === h.id ? 'Đang xác nhận...' : 'Xác nhận đã nhận bàn giao ca'}
                        </Button>
                      </div>
                    ) : (
                      <small style={{ color: 'var(--muted)' }}>
                        Đang chờ nhân viên ca kế tiếp đăng nhập và bấm xác nhận nhận bàn giao.
                      </small>
                    )}
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}

      {/* SLIDE-OVER DRAWER: Lập biên bản họp ca & bàn giao */}
      {drawerOpen && (
        <div className="drawer-overlay" onClick={() => setDrawerOpen(false)}>
          <aside className="drawer" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-head">
              <h2>
                <Icon name="assignment_turned_in" size={20} />
                Lập biên bản bàn giao ca
              </h2>
              <Button variant="ghost" icon="close" onClick={() => setDrawerOpen(false)}>Đóng</Button>
            </div>

            <form className="drawer-body form" id="handover-form" onSubmit={handleSubmitHandover}>
              <p>
                Hệ thống sẽ tự động chụp snapshot số cảnh báo đang mở (<b>{kpi.openAlertsCount}</b>) và số lượt điều phối 115 (<b>{kpi.dispatched115Count}</b>) tại thời điểm bàn giao.
              </p>

              {formErr && (
                <div className="alert-banner danger" role="alert">
                  <Icon name="error" size={18} />
                  <span>{formErr}</span>
                </div>
              )}

              <div className="grid-2">
                <label>
                  Ngày trực *
                  <input
                    type="date"
                    value={form.shiftDate}
                    onChange={(e) => setForm((p) => ({ ...p, shiftDate: e.target.value }))}
                    required
                  />
                </label>
                <label>
                  Ca bàn giao *
                  <select
                    value={form.workShift}
                    onChange={(e) => setForm((p) => ({ ...p, workShift: e.target.value }))}
                  >
                    {Object.values(SHIFT_TYPES).map((sh) => (
                      <option key={sh.code} value={sh.code}>{sh.label} ({sh.start}–{sh.end})</option>
                    ))}
                  </select>
                </label>
              </div>

              <div className="picker-box">
                <span className="field-label">Checklist họp giao ca ({form.checklist.filter((c) => c.checked).length}/{form.checklist.length})</span>
                <div className="stack" style={{ gap: 6 }}>
                  {form.checklist.map((item, idx) => (
                    <label
                      key={idx}
                      className={`elder-pick ${item.checked ? 'picked' : ''}`}
                    >
                      <input
                        type="checkbox"
                        checked={item.checked}
                        onChange={() => toggleChecklistItem(idx)}
                      />
                      <span style={{ fontSize: 13 }}>{item.label}</span>
                    </label>
                  ))}
                </div>
              </div>

              <label>
                Tóm tắt diễn biến chính trong ca *
                <textarea
                  rows={3}
                  required
                  placeholder="VD: Ca sáng ổn định, đã xác minh 1 SOS bấm nhầm của bác An, không phát sinh sự cố nghiêm trọng..."
                  value={form.summaryNote}
                  onChange={(e) => setForm((p) => ({ ...p, summaryNote: e.target.value }))}
                />
              </label>

              <label>
                Hộ nguy cơ cao / Sự cố cần ca sau theo sát
                <textarea
                  rows={2}
                  placeholder="VD: Theo dõi thêm chỉ số nhịp tim của bác Nguyễn Văn An lúc 15:00..."
                  value={form.urgentCasesNote}
                  onChange={(e) => setForm((p) => ({ ...p, urgentCasesNote: e.target.value }))}
                />
              </label>

              <label>
                Sự cố thiết bị (Camera offline / Đồng hồ pin yếu)
                <textarea
                  rows={2}
                  placeholder="VD: Đã nhắn người giám hộ sạc đồng hồ cho bác..."
                  value={form.deviceIssuesNote}
                  onChange={(e) => setForm((p) => ({ ...p, deviceIssuesNote: e.target.value }))}
                />
              </label>
            </form>

            <div className="drawer-foot">
              <Button variant="outline" className="lg" onClick={() => setDrawerOpen(false)}>Hủy</Button>
              <Button type="submit" form="handover-form" variant="primary" icon="send" className="lg" disabled={saving}>
                {saving ? 'Đang gửi biên bản...' : 'Gửi biên bản bàn giao ca'}
              </Button>
            </div>
          </aside>
        </div>
      )}
    </>
  );
}
