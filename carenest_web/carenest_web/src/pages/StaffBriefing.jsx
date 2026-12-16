import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Badge, Button, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import {
  ALERT_SOURCES,
  ALERT_STATUS_META,
  SEVERITY_META,
  SHIFT_TYPES,
  TODAY,
  addDays,
  formatDateVi,
} from '../data/constants.js';
import { formatRelativeTime, formatTimeHHMM } from '../services/alertService.js';
import {
  DEFAULT_HANDOVER_CHECKLIST,
  acknowledgeShiftHandover,
  createShiftHandover,
  getShiftBriefing,
} from '../services/handoverService.js';
import { useStore } from '../store.jsx';

const QUICK_SUMMARY_CHIPS = [
  {
    short: 'Ca ổn định',
    text: 'Ca trực ổn định, toàn bộ hệ thống Camera & Đồng hồ vận hành bình thường.',
  },
  {
    short: 'Đã xử lý hết cảnh báo',
    text: 'Đã kiểm tra và xử lý xong toàn bộ cảnh báo phát sinh trong ca, không có tồn đọng.',
  },
  {
    short: 'Đã nhắc sạc pin',
    text: 'Đã liên hệ người thân kiểm tra thiết bị và nhắc sạc pin đồng hồ cho các hộ pin yếu.',
  },
];

const QUICK_ACK_CHIPS = [
  'Đã nắm tình hình & tiếp quản hàng đợi trực.',
  'Đã nhận danh sách hộ cần theo sát trong ca.',
  'Đã kiểm tra thiết bị & sẵn sàng trực ca.',
];

// Xác định ca trực hiện tại (MORNING / AFTERNOON / NIGHT) dựa theo giờ hệ thống
function detectCurrentWorkShift() {
  const hr = new Date().getHours();
  if (hr >= 7 && hr < 15) return 'MORNING';
  if (hr >= 15 && hr < 23) return 'AFTERNOON';
  return 'NIGHT';
}

// Trích xuất các nhãn cảnh báo nhanh của hộ người cao tuổi (có sự cố mở, thiết bị offline...)
function getElderFlags(e) {
  const flags = [];
  if (e.hasOpenAlert) flags.push(['red', 'Đang có sự cố mở']);
  if (e.remeasureRequested) flags.push(['orange', 'Yêu cầu đo lại']);
  if (e.cameraStatus === 'OFFLINE') flags.push(['red', 'Camera offline']);
  if (e.watchConnected === false) flags.push(['red', 'Đồng hồ mất kết nối']);
  if (e.watchBatteryPercent != null && e.watchBatteryPercent < 25) {
    flags.push(['orange', `Pin yếu (${e.watchBatteryPercent}%)`]);
  }
  if (e.vitalViolated) flags.push(['red', 'Sinh tồn vượt ngưỡng']);
  return flags;
}

// Khối hiển thị ghi chú bàn giao có hỗ trợ thu gọn/mở rộng khi nội dung dài
function CollapsibleNoteBlock({ label, text, variant = 'note', maxLines = 3 }) {
  const [expanded, setExpanded] = useState(false);
  const lines = useMemo(
    () =>
      String(text || '')
        .split(/\r?\n/)
        .map((l) => l.trimEnd())
        .filter((l) => l.length > 0),
    [text]
  );

  if (!lines.length) return null;
  const hasMore = lines.length > maxLines;
  const shownText = expanded || !hasMore ? lines.join('\n') : lines.slice(0, maxLines).join('\n');

  return (
    <div className={variant === 'alert' ? 'briefing-handover-alert' : 'briefing-handover-note'}>
      <b>{label}</b>
      <pre>{shownText}</pre>
      {hasMore && (
        <button
          type="button"
          className="briefing-note-toggle"
          onClick={() => setExpanded((v) => !v)}
        >
          {expanded ? 'Thu gọn' : `Xem đầy đủ (+${lines.length - maxLines} dòng)`}
        </button>
      )}
    </div>
  );
}

// Trang Họp ca & Bàn giao ca trực (UC-20)
export function StaffBriefing() {
  const { currentStaff, shifts, match, notify } = useStore();
  const yesterday = addDays(TODAY, -1);
  const currentShiftCode = detectCurrentWorkShift();

  const [selectedDate, setSelectedDate] = useState(TODAY);
  const [shiftFilter, setShiftFilter] = useState('ALL');
  const [leftTab, setLeftTab] = useState('ALERTS'); // ALERTS | ELDERS | DISPATCH
  const [elderFilter, setElderFilter] = useState('ATTENTION'); // ATTENTION | ALL
  const [alertRecencyFilter, setAlertRecencyFilter] = useState('ALL'); // ALL | LAST_1H | TODAY | NEW_ONLY
  const [alertPage, setAlertPage] = useState(1);
  const [alertPageSize, setAlertPageSize] = useState(5);
  const [refNowMs, setRefNowMs] = useState(() => Date.now());
  const [briefing, setBriefing] = useState(null);
  const [, setLoading] = useState(true);
  const [errMsg, setErrMsg] = useState('');

  // Drawer lập biên bản bàn giao ca
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [saving, setSaving] = useState(false);
  const [formErr, setFormErr] = useState('');
  const [form, setForm] = useState(() => ({
    shiftId: null,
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

  // Tải dữ liệu tổng hợp họp ca theo ngày và ca trực đang chọn (GET /api/v1/shift-handovers/briefing)
  const loadBriefing = useCallback(async () => {
    setLoading(true);
    setErrMsg('');
    try {
      const data = await getShiftBriefing({
        date: selectedDate,
        workShift: shiftFilter,
      });
      setBriefing(data);
      setRefNowMs(Date.now());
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

  const kpi = useMemo(
    () =>
      briefing?.kpi || {
        openAlertsCount: 0,
        resolvedTodayCount: 0,
        dispatched115Count: 0,
        falseAlarmCount: 0,
        deviceAttentionCount: 0,
        remeasureRequestedCount: 0,
        pendingHandoversCount: 0,
        acknowledgedHandoversCount: 0,
      },
    [briefing]
  );

  const openAlerts = useMemo(
    () =>
      (briefing?.openAlerts || [])
        .filter((a) =>
          match(a.elderFullName, a.triggerSource, a.description, a.assignedStaffName, a.acknowledgedByStaffName)
        )
        .sort(
          (a, b) =>
            new Date(b.lastTriggeredAt || b.createdAt || 0).getTime() -
            new Date(a.lastTriggeredAt || a.createdAt || 0).getTime()
        ),
    [briefing, match]
  );

  const filteredOpenAlerts = useMemo(() => {
    const oneHourAgo = refNowMs - 60 * 60 * 1000;
    return openAlerts.filter((a) => {
      const ts = new Date(a.lastTriggeredAt || a.createdAt || 0).getTime();
      if (alertRecencyFilter === 'LAST_1H') {
        return Number.isFinite(ts) && ts >= oneHourAgo;
      }
      if (alertRecencyFilter === 'TODAY') {
        if (!Number.isFinite(ts)) return false;
        const d = new Date(ts);
        const key = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
        return key === TODAY;
      }
      if (alertRecencyFilter === 'NEW_ONLY') {
        return a.alertStatus === 'NEW';
      }
      return true;
    });
  }, [openAlerts, alertRecencyFilter, refNowMs]);

  const alertTotalPages = Math.max(1, Math.ceil(filteredOpenAlerts.length / alertPageSize));
  const safeAlertPage = Math.min(alertPage, alertTotalPages);
  const pagedOpenAlerts = filteredOpenAlerts.slice(
    (safeAlertPage - 1) * alertPageSize,
    safeAlertPage * alertPageSize
  );

  const recentDispatches = useMemo(() => briefing?.recentDispatches || [], [briefing]);

  const allElders = useMemo(() => {
    const raw = (briefing?.elderHealthList || []).filter((e) =>
      match(e.fullName, e.homeAddress, e.guardianName, e.guardianPhone, e.cameraSerialNumber)
    );
    return raw
      .map((e) => {
        const flags = getElderFlags(e);
        return { ...e, _flags: flags, _needsAttention: Boolean(e.needsAttention || flags.length > 0) };
      })
      .sort((a, b) => Number(b._needsAttention) - Number(a._needsAttention));
  }, [briefing, match]);

  const attentionElders = useMemo(() => allElders.filter((e) => e._needsAttention), [allElders]);
  const visibleElders = elderFilter === 'ATTENTION' && attentionElders.length > 0 ? attentionElders : allElders;

  const handovers = useMemo(
    () =>
      (briefing?.handovers || []).filter((h) =>
        match(h.handedOverByStaffName, h.receivedByStaffName, h.summaryNote, h.urgentCasesNote, h.deviceIssuesNote)
      ),
    [briefing, match]
  );

  // Biên bản của Staff khác đang chờ mình xác nhận nhận ca
  const pendingForMe = useMemo(
    () =>
      handovers.filter(
        (h) => h.handoverStatus !== 'ACKNOWLEDGED' && (!currentStaff || h.handedOverByStaffId !== currentStaff.id)
      ),
    [handovers, currentStaff]
  );

  // Trạng thái 3 ca trực trong ngày dựa trên danh sách biên bản
  const shiftCards = useMemo(() => {
    return Object.values(SHIFT_TYPES).map((sh) => {
      const shHandovers = (briefing?.handovers || []).filter((h) => h.workShift === sh.code);
      const hasAck = shHandovers.some((h) => h.handoverStatus === 'ACKNOWLEDGED');
      const hasPending = shHandovers.some((h) => h.handoverStatus !== 'ACKNOWLEDGED');
      let statusLabel = 'Chưa lập biên bản';
      let statusTone = 'neutral';
      if (hasPending) {
        statusLabel = 'Chờ xác nhận';
        statusTone = 'orange';
      } else if (hasAck) {
        statusLabel = 'Đã xác nhận';
        statusTone = 'green';
      }
      return {
        ...sh,
        count: shHandovers.length,
        statusLabel,
        statusTone,
        isNow: selectedDate === TODAY && sh.code === currentShiftCode,
      };
    });
  }, [briefing, selectedDate, currentShiftCode]);

  // Sinh nội dung tự động từ dữ liệu thật của ca
  const buildAutoFillNotes = useCallback(
    (workShiftCode) => {
      const shMeta = SHIFT_TYPES[workShiftCode] || SHIFT_TYPES.AFTERNOON;
      const summaryParts = [
        `${shMeta.label} (${shMeta.start}–${shMeta.end}) ngày ${formatDateVi(selectedDate)}: đã xử lý ${kpi.resolvedTodayCount} sự cố`,
      ];
      if (kpi.dispatched115Count > 0) summaryParts.push(`điều phối 115: ${kpi.dispatched115Count} ca`);
      if (kpi.falseAlarmCount > 0) summaryParts.push(`báo động giả: ${kpi.falseAlarmCount} ca`);
      if (openAlerts.length > 0) {
        summaryParts.push(`còn ${openAlerts.length} cảnh báo đang mở cần bàn giao`);
      } else {
        summaryParts.push('hàng đợi cảnh báo sạch, an toàn');
      }

      const urgentByElder = new Map();
      for (const a of openAlerts) {
        const name = a.elderFullName || 'Người cao tuổi';
        if (!urgentByElder.has(name)) {
          urgentByElder.set(name, { count: 0, latest: a });
        }
        urgentByElder.get(name).count += 1;
      }
      const urgentLines = [];
      for (const [name, info] of urgentByElder.entries()) {
        const srcKey = info.latest.triggerSource === 'WATCH_VITAL_VIOLATION' ? 'WATCH_VITAL' : info.latest.triggerSource;
        const srcLabel = ALERT_SOURCES[srcKey]?.short || 'Cảnh báo';
        const timeStr = formatTimeHHMM(info.latest.lastTriggeredAt);
        urgentLines.push(
          info.count > 1
            ? `- ${name}: ${info.count} cảnh báo đang mở (mới nhất: ${srcLabel} lúc ${timeStr})`
            : `- ${name}: ${srcLabel} lúc ${timeStr} (${info.latest.description || 'cần theo sát'})`
        );
      }
      for (const e of allElders) {
        if (e.vitalViolated && !e.hasOpenAlert) {
          urgentLines.push(`- ${e.fullName}: Sinh tồn vượt ngưỡng (${e.heartRate ?? '--'} bpm / SpO2 ${e.spo2 ?? '--'}%)`);
        }
      }

      const deviceLines = [];
      for (const e of allElders) {
        const issues = [];
        if (e.cameraStatus === 'OFFLINE') issues.push(`Camera ${e.cameraSerialNumber || ''} offline`.trim());
        if (e.watchConnected === false) issues.push('Đồng hồ mất kết nối');
        if (e.watchBatteryPercent != null && e.watchBatteryPercent < 25) {
          issues.push(`Pin yếu ${e.watchBatteryPercent}%`);
        }
        if (e.remeasureRequested) issues.push('Cần đo lại sinh tồn');
        if (issues.length > 0) {
          deviceLines.push(`- ${e.fullName}: ${issues.join(', ')}`);
        }
      }

      return {
        summaryNote: `${summaryParts.join(', ')}.`,
        urgentCasesNote: urgentLines.join('\n'),
        deviceIssuesNote: deviceLines.join('\n'),
      };
    },
    [selectedDate, kpi, openAlerts, allElders]
  );

  // Mở Drawer lập biên bản bàn giao ca mới và điền sẵn ca trực hiện tại
  const openCreateDrawer = (presetWorkShift, extraNote) => {
    const targetShift =
      presetWorkShift || (shiftFilter !== 'ALL' ? shiftFilter : currentShiftCode);
    const matchingShift = shifts.find(
      (s) => s.shiftDate === selectedDate && s.shiftType === targetShift
    );
    const auto = buildAutoFillNotes(targetShift);
    setForm({
      shiftId: matchingShift?.id || null,
      shiftDate: selectedDate,
      workShift: targetShift,
      summaryNote: auto.summaryNote,
      urgentCasesNote: extraNote
        ? [auto.urgentCasesNote, extraNote].filter(Boolean).join('\n')
        : auto.urgentCasesNote,
      deviceIssuesNote: auto.deviceIssuesNote,
      checklist: DEFAULT_HANDOVER_CHECKLIST.map((c) => ({ ...c })),
    });
    setFormErr('');
    setDrawerOpen(true);
  };

  // Tự động tổng hợp các sự cố đang mở và thiết bị cần lưu ý trong ca vào form biên bản
  const handleAutoFillInDrawer = () => {
    const auto = buildAutoFillNotes(form.workShift);
    setForm((prev) => ({
      ...prev,
      summaryNote: auto.summaryNote,
      urgentCasesNote: auto.urgentCasesNote,
      deviceIssuesNote: auto.deviceIssuesNote,
    }));
    notify('Đã tự động tổng hợp dữ liệu thật của ca vào biên bản!');
  };

  // Bật/tắt từng mục trong danh sách kiểm tra (checklist) bàn giao ca
  const toggleChecklistItem = (idx) => {
    setForm((prev) => ({
      ...prev,
      checklist: prev.checklist.map((item, i) =>
        i === idx ? { ...item, checked: !item.checked } : item
      ),
    }));
  };

  const allChecked = form.checklist.length > 0 && form.checklist.every((c) => c.checked);
  const checkedCount = form.checklist.filter((c) => c.checked).length;

  // Đánh dấu hoặc bỏ chọn toàn bộ checklist bàn giao ca trong 1 chạm
  const toggleAllChecklist = () => {
    const nextVal = !allChecked;
    setForm((prev) => ({
      ...prev,
      checklist: prev.checklist.map((item) => ({ ...item, checked: nextVal })),
    }));
  };

  // Lưu biên bản họp ca & bàn giao ca mới ở trạng thái chờ ca sau xác nhận (POST /api/v1/shift-handovers)
  const handleSubmitHandover = async (e) => {
    e.preventDefault();
    setFormErr('');
    setSaving(true);
    try {
      await createShiftHandover(form);
      notify('Đã gửi biên bản họp ca & bàn giao thành công!');
      setDrawerOpen(false);
      await loadBriefing();
    } catch (err) {
      setFormErr(err.message || 'Không lưu được biên bản bàn giao ca.');
    } finally {
      setSaving(false);
    }
  };

  // Staff ca sau ký xác nhận đã tiếp nhận biên bản bàn giao từ ca trước (PATCH /api/v1/shift-handovers/{id}/acknowledge)
  const handleAcknowledge = async (handoverId, quickNote) => {
    setAckingId(handoverId);
    try {
      const note = quickNote !== undefined ? quickNote : (ackNotes[handoverId] || '');
      await acknowledgeShiftHandover(handoverId, note);
      notify('Đã xác nhận tiếp nhận bàn giao ca!');
      setAckNotes((prev) => ({ ...prev, [handoverId]: '' }));
      await loadBriefing();
    } catch (err) {
      notify(err.message || 'Không xác nhận được biên bản bàn giao.');
    } finally {
      setAckingId('');
    }
  };

  // Sao chép nhanh nội dung tóm tắt biên bản bàn giao ca vào clipboard
  const handleCopyHandover = async (h) => {
    const shMeta = SHIFT_TYPES[h.workShift] || SHIFT_TYPES.AFTERNOON;
    const text = [
      `[BÀN GIAO CA CARENEST] ${shMeta.label} (${shMeta.start}–${shMeta.end}) · ${formatDateVi(selectedDate)}`,
      `Người giao: ${h.handedOverByStaffName} (${h.handedOverByStaffCode || 'STF'}) lúc ${formatTimeHHMM(h.createdAt)}`,
      `Tồn lúc giao: ${h.openAlertsSnapshot} sự cố mở · 115: ${h.dispatched115Snapshot}`,
      `Tóm tắt: ${h.summaryNote}`,
      h.urgentCasesNote ? `Cần theo sát:\n${h.urgentCasesNote}` : '',
      h.deviceIssuesNote ? `Thiết bị:\n${h.deviceIssuesNote}` : '',
    ]
      .filter(Boolean)
      .join('\n');
    try {
      await navigator.clipboard.writeText(text);
      notify('Đã sao chép tóm tắt bàn giao ca vào bộ nhớ tạm!');
    } catch {
      notify('Trình duyệt không cho phép sao chép tự động.');
    }
  };

  return (
    <>
      <PageHead title="Họp ca & Bàn giao">
        <div className="row wrap">
          <Button variant="primary" icon="assignment_turned_in" onClick={() => openCreateDrawer()}>
            + Lập biên bản ca
          </Button>
        </div>
      </PageHead>

      {/* Banner nhắc ký nhận ca (chỉ hiện khi có biên bản từ ca trước chờ mình xác nhận) */}
      {pendingForMe.length > 0 && (
        <div className="briefing-action-banner" role="status">
          <div className="row tight">
            <span className="square orange">
              <Icon name="assignment_late" size={20} />
            </span>
            <div>
              <b style={{ fontSize: 13.8 }}>
                Có {pendingForMe.length} biên bản ca trước chờ bạn xác nhận
              </b>
              <small style={{ display: 'block', color: 'var(--muted)' }}>
                Giao bởi <b>{pendingForMe[0].handedOverByStaffName}</b> lúc {formatTimeHHMM(pendingForMe[0].createdAt)} ·{' '}
                Tồn: <b>{pendingForMe[0].openAlertsSnapshot} sự cố mở</b>
              </small>
            </div>
          </div>
          <Button
            variant="primary"
            icon="how_to_reg"
            disabled={ackingId === pendingForMe[0].id}
            onClick={() => handleAcknowledge(pendingForMe[0].id, 'Đã nắm tình hình & tiếp quản hàng đợi trực.')}
          >
            {ackingId === pendingForMe[0].id ? 'Đang xác nhận...' : 'Xác nhận nhận ca ngay'}
          </Button>
        </div>
      )}

      {/* Thanh lọc 1 hàng: Ngày (Trái) + 4 Pill Ca trực (Phải) */}
      <div className="card briefing-toolbar">
        <div className="row tight wrap">
          <Button variant="outline" icon="chevron_left" onClick={() => setSelectedDate(addDays(selectedDate, -1))} aria-label="Ngày trước" />
          <Button variant={selectedDate === yesterday ? 'primary' : 'soft'} onClick={() => setSelectedDate(yesterday)}>
            Hôm qua
          </Button>
          <Button variant={selectedDate === TODAY ? 'primary' : 'soft'} onClick={() => setSelectedDate(TODAY)}>
            Hôm nay
          </Button>
          <input
            type="date"
            className="voice-date-input"
            value={selectedDate}
            onChange={(e) => e.target.value && setSelectedDate(e.target.value)}
            aria-label="Chọn ngày họp ca"
          />
          <Button variant="outline" icon="chevron_right" onClick={() => setSelectedDate(addDays(selectedDate, 1))} aria-label="Ngày sau" />
        </div>

        <div className="row tight wrap">
          <button
            type="button"
            className={`briefing-shift-pill ${shiftFilter === 'ALL' ? 'active' : ''}`}
            onClick={() => setShiftFilter('ALL')}
          >
            Tất cả ({(briefing?.handovers || []).length})
          </button>
          {shiftCards.map((sh) => (
            <button
              key={sh.code}
              type="button"
              className={`briefing-shift-pill ${shiftFilter === sh.code ? 'active' : ''}`}
              onClick={() => setShiftFilter(sh.code)}
              title={`${sh.label} (${sh.start}–${sh.end}) · ${sh.statusLabel}`}
            >
              {sh.isNow && <span className="briefing-now-dot" />}
              <span>{sh.label}</span>
              {sh.statusTone !== 'neutral' && (
                <span className={`briefing-status-dot ${sh.statusTone}`} />
              )}
            </button>
          ))}
        </div>
      </div>

      {errMsg && (
        <div className="alert-banner danger" role="alert">
          <Icon name="error" size={18} />
          <span>{errMsg}</span>
        </div>
      )}

      {/* Dải 4 chỉ số mảnh 1 hàng (bấm để nhảy nhanh sang tab tương ứng) */}
      <div className="briefing-kpi-strip">
        <button
          type="button"
          className={`briefing-kpi-pill ${leftTab === 'ALERTS' ? 'active' : ''}`}
          onClick={() => setLeftTab('ALERTS')}
        >
          <Icon name="notifications_active" size={18} />
          <div>
            <small>Sự cố mở</small>
            <b className={kpi.openAlertsCount > 0 ? 'danger-text' : 'ok-text'}>{kpi.openAlertsCount}</b>
          </div>
        </button>

        <button
          type="button"
          className={`briefing-kpi-pill ${leftTab === 'DISPATCH' ? 'active' : ''}`}
          onClick={() => setLeftTab('DISPATCH')}
        >
          <Icon name="e911_emergency" size={18} />
          <div>
            <small>Xử lý / 115</small>
            <b>
              {kpi.resolvedTodayCount} <span className="danger-text" style={{ fontSize: 12 }}>({kpi.dispatched115Count} ca 115)</span>
            </b>
          </div>
        </button>

        <button
          type="button"
          className={`briefing-kpi-pill ${leftTab === 'ELDERS' ? 'active' : ''}`}
          onClick={() => setLeftTab('ELDERS')}
        >
          <Icon name="watch" size={18} />
          <div>
            <small>Hộ &amp; Thiết bị lưu ý</small>
            <b className={attentionElders.length > 0 ? 'warn-text' : 'ok-text'}>{attentionElders.length}</b>
          </div>
        </button>

        <div className="briefing-kpi-pill static">
          <Icon name="menu_book" size={18} />
          <div>
            <small>Biên bản ({formatDateVi(selectedDate).split(',')[0]})</small>
            <b>
              {handovers.length}{' '}
              <span className={kpi.pendingHandoversCount > 0 ? 'warn-text' : 'ok-text'} style={{ fontSize: 12 }}>
                ({kpi.pendingHandoversCount > 0 ? `${kpi.pendingHandoversCount} chờ ký` : 'đã ký'})
              </span>
            </b>
          </div>
        </div>
      </div>

      {/* BỐ CỤC 2 CỘT: Trái 58% (1 khung 3 tab) | Phải 42% (Sổ bàn giao ca gọn có Thu gọn/Xem thêm) */}
      <div className="briefing-workspace briefing-workspace-v2">
        <section className="card flush">
          <div className="card-head pad">
            <Tabs
              value={leftTab}
              onChange={setLeftTab}
              items={[
                ['ALERTS', `Sự cố mở (${openAlerts.length})`],
                ['ELDERS', `Hộ & Thiết bị (${attentionElders.length}/${allElders.length})`],
                ['DISPATCH', `Điều phối 115 (${recentDispatches.length})`],
              ]}
            />

            {leftTab === 'ALERTS' && openAlerts.length > 0 && (
              <div className="row tight wrap">
                {[
                  ['ALL', 'Mới nhất'],
                  ['LAST_1H', '1 giờ'],
                  ['TODAY', 'Hôm nay'],
                  ['NEW_ONLY', 'Chờ nhận'],
                ].map(([code, label]) => (
                  <button
                    key={code}
                    type="button"
                    className={`voice-date-chip ${alertRecencyFilter === code ? 'active' : ''}`}
                    onClick={() => {
                      setRefNowMs(Date.now());
                      setAlertRecencyFilter(code);
                      setAlertPage(1);
                    }}
                  >
                    {label}
                  </button>
                ))}
              </div>
            )}

            {leftTab === 'ELDERS' && (
              <div className="row tight wrap">
                <button
                  type="button"
                  className={`voice-date-chip ${elderFilter === 'ATTENTION' && attentionElders.length > 0 ? 'active' : ''}`}
                  disabled={attentionElders.length === 0}
                  onClick={() => setElderFilter('ATTENTION')}
                >
                  Cần lưu ý ({attentionElders.length})
                </button>
                <button
                  type="button"
                  className={`voice-date-chip ${elderFilter === 'ALL' || attentionElders.length === 0 ? 'active' : ''}`}
                  onClick={() => setElderFilter('ALL')}
                >
                  Tất cả ({allElders.length})
                </button>
              </div>
            )}
          </div>

          {leftTab === 'ALERTS' && (
            openAlerts.length === 0 ? (
              <div className="empty" style={{ padding: '40px 20px' }}>
                <Icon name="verified" size={34} />
                <p style={{ marginTop: 8 }}>Không có sự cố tồn đọng cần bàn giao.</p>
              </div>
            ) : (
              <>
                <Table
                  head={['Người cao tuổi', 'Nguồn & Trạng thái', 'Giờ', '']}
                  empty="Không có sự cố khớp bộ lọc."
                >
                  {pagedOpenAlerts.map((a) => {
                    const srcKey = a.triggerSource === 'WATCH_VITAL_VIOLATION' ? 'WATCH_VITAL' : a.triggerSource;
                    const srcMeta = ALERT_SOURCES[srcKey] || ALERT_SOURCES.WATCH_SOS;
                    const stKey = a.alertStatus === 'PROCESSING' ? 'ACKNOWLEDGED' : a.alertStatus;
                    const stMeta = ALERT_STATUS_META[stKey] || ALERT_STATUS_META.NEW;
                    return (
                      <tr key={a.id}>
                        <td>
                          <b>{a.elderFullName}</b>
                          <small>{a.description || 'Cảnh báo khẩn cấp CareNest'}</small>
                        </td>
                        <td>
                          <div className="row tight wrap">
                            <Badge tone={srcMeta.tone}>{srcMeta.short}</Badge>
                            <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
                          </div>
                          <small>
                            {a.acknowledgedByStaffName
                              ? `Khóa: ${a.acknowledgedByStaffName}`
                              : `Phụ trách: ${a.assignedStaffName || 'Chưa gán'}`}
                          </small>
                        </td>
                        <td>
                          <b>{formatTimeHHMM(a.lastTriggeredAt)}</b>
                          <small>{formatRelativeTime(a.lastTriggeredAt)}</small>
                        </td>
                        <td className="right">
                          <Link to={`/staff/alerts/${a.id}`} className="btn primary">
                            <Icon name="open_in_new" size={14} />
                            Xử lý
                          </Link>
                        </td>
                      </tr>
                    );
                  })}
                </Table>
                <Pagination
                  page={safeAlertPage}
                  pageSize={alertPageSize}
                  totalItems={filteredOpenAlerts.length}
                  onPageChange={setAlertPage}
                  onPageSizeChange={(sz) => {
                    setAlertPageSize(sz);
                    setAlertPage(1);
                  }}
                  pageSizeOptions={[5, 10, 20]}
                  label="sự cố"
                />
              </>
            )
          )}

          {leftTab === 'ELDERS' && (
            <Table
              head={['Người cao tuổi', 'Thiết bị & Sinh tồn', 'Trạng thái', '']}
              empty="Chưa có dữ liệu hộ giám sát."
            >
              {visibleElders.map((e) => (
                <tr key={e.elderId} className={e._needsAttention ? 'row-editing' : ''}>
                  <td>
                    <b>{e.fullName}</b>
                    <small>{e.guardianName || 'Người thân'} · {e.guardianPhone || '115'}</small>
                  </td>
                  <td>
                    <div className="row tight wrap">
                      <Badge tone={e.cameraStatus === 'OFFLINE' ? 'red' : 'teal'}>
                        {e.cameraSerialNumber || 'Chưa có Cam'}
                      </Badge>
                      <Badge
                        tone={
                          e.watchConnected === false
                            ? 'red'
                            : e.watchBatteryPercent != null && e.watchBatteryPercent < 25
                              ? 'orange'
                              : 'green'
                        }
                      >
                        {e.watchConnected === false ? 'Mất kết nối' : `Pin ${e.watchBatteryPercent ?? '--'}%`}
                      </Badge>
                    </div>
                    <small>{e.heartRate ?? '--'} bpm · SpO2 {e.spo2 ?? '--'}%</small>
                  </td>
                  <td>
                    {e._flags.length ? (
                      <div className="row tight wrap">
                        {e._flags.map(([tone, label]) => (
                          <Badge key={label} tone={tone}>{label}</Badge>
                        ))}
                      </div>
                    ) : (
                      <Badge tone="green">Ổn định</Badge>
                    )}
                  </td>
                  <td className="right">
                    <Button
                      variant="ghost"
                      icon="note_add"
                      onClick={() =>
                        openCreateDrawer(
                          undefined,
                          `- Theo sát ${e.fullName} (${e._flags.map((f) => f[1]).join(', ') || 'kiểm tra định kỳ'}).`
                        )
                      }
                    >
                      Ghi chú
                    </Button>
                  </td>
                </tr>
              ))}
            </Table>
          )}

          {leftTab === 'DISPATCH' && (
            <Table
              head={['Đơn vị & Staff', 'Địa chỉ & Triệu chứng', 'Người giám hộ', 'Giờ']}
              empty="Chưa có lượt điều phối cấp cứu 115 nào trong ngày."
            >
              {recentDispatches.map((d) => (
                <tr key={d.id}>
                  <td>
                    <b>{d.dispatchUnit || 'Trung tâm 115'}</b>
                    <small>Đầu số {d.dispatchHotline} · {d.staffName}</small>
                  </td>
                  <td>
                    <b>{d.elderAddressSnapshot || 'Chưa cập nhật'}</b>
                    <small>{d.symptomsNote || '—'}</small>
                  </td>
                  <td>
                    <b>{d.guardianName || 'Người giám hộ'}</b>
                    <small>{d.guardianPhone || 'N/A'}</small>
                  </td>
                  <td><b>{formatTimeHHMM(d.dispatchedAt)}</b></td>
                </tr>
              ))}
            </Table>
          )}
        </section>

        {/* CỘT PHẢI (42%): Sổ biên bản bàn giao gọn gàng có Thu gọn / Xem đầy đủ */}
        <aside className="stack">
          <section className="card">
            <div className="card-head">
              <h2><Icon name="menu_book" size={19} />Sổ bàn giao ({handovers.length})</h2>
              <Button variant="tint" icon="add" onClick={() => openCreateDrawer()}>
                Lập mới
              </Button>
            </div>

            {!handovers.length ? (
              <div className="empty" style={{ padding: '32px 16px' }}>
                <Icon name="assignment" size={34} />
                <p style={{ marginTop: 8 }}>
                  Chưa có biên bản ngày <b>{formatDateVi(selectedDate)}</b>.
                </p>
                <div style={{ marginTop: 12 }}>
                  <Button variant="primary" icon="assignment_turned_in" onClick={() => openCreateDrawer()}>
                    Lập biên bản tự động
                  </Button>
                </div>
              </div>
            ) : (
              <div className="stack" style={{ gap: 12 }}>
                {handovers.map((h) => {
                  const shMeta = SHIFT_TYPES[h.workShift] || SHIFT_TYPES.AFTERNOON;
                  const isAck = h.handoverStatus === 'ACKNOWLEDGED';
                  const isMine = currentStaff && h.handedOverByStaffId === currentStaff.id;
                  const doneItems = (h.checklist || []).filter((c) => c.checked).length;
                  const totalItems = (h.checklist || []).length;

                  return (
                    <article className={`briefing-handover-card ${isAck ? 'acked' : 'pending'}`} key={h.id}>
                      <div className="row between wrap" style={{ gap: 6 }}>
                        <div className="row tight wrap">
                          <Badge tone={shMeta.tone}>{shMeta.label}</Badge>
                          <Badge tone={isAck ? 'green' : 'orange'}>
                            {isAck ? 'Đã nhận ca' : 'Chờ xác nhận'}
                          </Badge>
                        </div>
                        <Button variant="ghost" icon="content_copy" onClick={() => handleCopyHandover(h)}>
                          Chép
                        </Button>
                      </div>

                      <div className="briefing-handover-meta">
                        <span>
                          <Icon name="person" size={14} />
                          <b>{h.handedOverByStaffName}</b> ({formatTimeHHMM(h.createdAt)})
                        </span>
                        <span>
                          Tồn: <b>{h.openAlertsSnapshot}</b> · 115: <b>{h.dispatched115Snapshot}</b>
                          {totalItems > 0 ? ` · Check: ${doneItems}/${totalItems}` : ''}
                        </span>
                      </div>

                      <div className="briefing-handover-note">
                        <p style={{ marginTop: 0 }}>{h.summaryNote}</p>
                      </div>

                      <CollapsibleNoteBlock label="Cần theo sát:" text={h.urgentCasesNote} variant="alert" maxLines={3} />
                      <CollapsibleNoteBlock label="Thiết bị lưu ý:" text={h.deviceIssuesNote} variant="note" maxLines={3} />

                      {isAck ? (
                        <div className="alert-banner ok" style={{ padding: '7px 10px', fontSize: 12.2 }}>
                          <Icon name="verified" size={15} />
                          <div>
                            <b>{h.receivedByStaffName}</b> đã nhận lúc {formatTimeHHMM(h.acknowledgedAt)}
                            {h.receiverNote && <div>{h.receiverNote}</div>}
                          </div>
                        </div>
                      ) : !isMine ? (
                        <div className="briefing-ack-box">
                          <div className="voice-quick-pills">
                            {QUICK_ACK_CHIPS.map((chip) => (
                              <button
                                key={chip}
                                type="button"
                                className="voice-quick-pill"
                                onClick={() => setAckNotes((prev) => ({ ...prev, [h.id]: chip }))}
                              >
                                {chip}
                              </button>
                            ))}
                          </div>
                          <div className="row tight">
                            <input
                              className="voice-text-input"
                              placeholder="Ghi chú nhận ca (tùy chọn)..."
                              value={ackNotes[h.id] || ''}
                              onChange={(e) => setAckNotes((prev) => ({ ...prev, [h.id]: e.target.value }))}
                            />
                            <Button
                              variant="primary"
                              icon="how_to_reg"
                              disabled={ackingId === h.id}
                              onClick={() => handleAcknowledge(h.id)}
                            >
                              {ackingId === h.id ? 'Đang ký...' : 'Xác nhận'}
                            </Button>
                          </div>
                        </div>
                      ) : (
                        <small style={{ color: 'var(--muted)' }}>
                          Đang chờ nhân viên ca kế tiếp ký nhận ca.
                        </small>
                      )}
                    </article>
                  );
                })}
              </div>
            )}
          </section>
        </aside>
      </div>

      {/* MODAL 2 CỘT RỘNG: Lập biên bản họp ca & bàn giao gọn gàng, nhìn rõ toàn bộ nội dung */}
      {drawerOpen && (
        <div className="drawer-overlay briefing-modal-overlay" onClick={() => setDrawerOpen(false)}>
          <aside className="briefing-modal" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-head">
              <div className="row tight wrap">
                <h2>
                  <Icon name="assignment_turned_in" size={20} />
                  Lập biên bản bàn giao ca
                </h2>
                <Badge tone="teal">{formatDateVi(form.shiftDate)}</Badge>
              </div>
              <div className="row tight">
                <Button type="button" variant="tint" icon="auto_awesome" onClick={handleAutoFillInDrawer}>
                  Tự động điền từ dữ liệu ca
                </Button>
                <Button variant="ghost" icon="close" onClick={() => setDrawerOpen(false)}>Đóng</Button>
              </div>
            </div>

            <form className="briefing-modal-body" id="handover-form" onSubmit={handleSubmitHandover}>
              {formErr && (
                <div className="alert-banner danger" role="alert" style={{ gridColumn: '1 / -1' }}>
                  <Icon name="error" size={18} />
                  <span>{formErr}</span>
                </div>
              )}

              {/* CỘT TRÁI: Thông tin ca, Snapshot & Checklist */}
              <div className="briefing-modal-col form">
                <div className="briefing-snapshot-strip">
                  <div>
                    <small>Sự cố mở</small>
                    <b className={kpi.openAlertsCount > 0 ? 'danger-text' : 'ok-text'}>{kpi.openAlertsCount}</b>
                  </div>
                  <div>
                    <small>Gọi 115</small>
                    <b>{kpi.dispatched115Count}</b>
                  </div>
                  <div>
                    <small>Hộ lưu ý</small>
                    <b className={attentionElders.length > 0 ? 'warn-text' : 'ok-text'}>{attentionElders.length}</b>
                  </div>
                </div>

                <div className="briefing-date-shift-grid">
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
                      className="briefing-shift-select"
                      value={form.workShift}
                      onChange={(e) => setForm((p) => ({ ...p, workShift: e.target.value }))}
                    >
                      {Object.values(SHIFT_TYPES).map((sh) => (
                        <option key={sh.code} value={sh.code}>{sh.label} ({sh.start}–{sh.end})</option>
                      ))}
                    </select>
                  </label>
                </div>

                <div className="picker-box" style={{ flex: 1 }}>
                  <div className="row between" style={{ marginBottom: 6 }}>
                    <span className="field-label" style={{ margin: 0 }}>
                      Checklist giao ca ({checkedCount}/{form.checklist.length})
                    </span>
                    <button type="button" className="voice-date-chip" onClick={toggleAllChecklist}>
                      {allChecked ? 'Bỏ chọn tất cả' : 'Tick tất cả'}
                    </button>
                  </div>
                  <div className="briefing-progress" style={{ marginBottom: 8 }}>
                    <div
                      className="briefing-progress-fill"
                      style={{ width: `${form.checklist.length ? Math.round((checkedCount / form.checklist.length) * 100) : 0}%` }}
                    />
                  </div>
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
                        <span style={{ fontSize: 12.5, lineHeight: 1.35 }}>{item.label}</span>
                      </label>
                    ))}
                  </div>
                </div>
              </div>

              {/* CỘT PHẢI: 3 nội dung bàn giao rõ ràng, rộng rãi */}
              <div className="briefing-modal-col form">
                <label>
                  Tóm tắt diễn biến chính trong ca *
                  <textarea
                    rows={3}
                    required
                    placeholder="Nhập tóm tắt diễn biến ca trực..."
                    value={form.summaryNote}
                    onChange={(e) => setForm((p) => ({ ...p, summaryNote: e.target.value }))}
                  />
                </label>

                <div className="voice-quick-pills" style={{ marginTop: -6 }}>
                  {QUICK_SUMMARY_CHIPS.map((chip) => (
                    <button
                      key={chip.short}
                      type="button"
                      className="voice-quick-pill"
                      onClick={() =>
                        setForm((p) => ({
                          ...p,
                          summaryNote: p.summaryNote ? `${p.summaryNote} ${chip.text}` : chip.text,
                        }))
                      }
                    >
                      + {chip.short}
                    </button>
                  ))}
                </div>

                <label>
                  Hộ nguy cơ cao / Sự cố cần ca sau theo sát
                  <textarea
                    rows={4}
                    placeholder="Tự động gom nhóm theo từng Người cao tuổi (không lặp dòng)..."
                    value={form.urgentCasesNote}
                    onChange={(e) => setForm((p) => ({ ...p, urgentCasesNote: e.target.value }))}
                  />
                </label>

                <label>
                  Vấn đề Thiết bị (Camera offline / Đồng hồ pin yếu)
                  <textarea
                    rows={4}
                    placeholder="Tự động liệt kê Camera offline, đồng hồ mất kết nối hoặc pin dưới 25%..."
                    value={form.deviceIssuesNote}
                    onChange={(e) => setForm((p) => ({ ...p, deviceIssuesNote: e.target.value }))}
                  />
                </label>
              </div>
            </form>

            <div className="drawer-foot">
              <Button variant="outline" onClick={() => setDrawerOpen(false)}>Hủy</Button>
              <Button variant="primary" icon="send" type="submit" form="handover-form" disabled={saving}>
                {saving ? 'Đang gửi biên bản...' : 'Gửi biên bản bàn giao ca'}
              </Button>
            </div>
          </aside>
        </div>
      )}
    </>
  );
}
