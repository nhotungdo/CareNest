import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Tabs } from '../components/ui.jsx';
import PackageCancelRequestsPanel from '../components/PackageCancelRequestsPanel.jsx';
import { formatTimeHHMM } from '../services/alertService.js';
import {
  QUICK_STAFF_REPLIES,
  VOICE_STATUS_META,
  acceptVoiceSupportSession,
  endVoiceSupportSession,
  escalateVoiceSupportSession,
  getVoiceSupportSession,
  listVoiceSupportSessions,
  sendVoiceSupportMessage,
} from '../services/voiceSupportService.js';
import { useStore } from '../store.jsx';

const WEEKDAYS_VI = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];

// Chuyển chuỗi thời gian ISO sang khóa ngày YYYY-MM-DD theo múi giờ máy hiện tại
function toLocalDateKey(value) {
  if (!value) return 'UNKNOWN';
  const d = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(d.getTime())) {
    const raw = String(value);
    const match = raw.match(/^(\d{4}-\d{2}-\d{2})/);
    return match ? match[1] : 'UNKNOWN';
  }
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

// Tính khóa ngày lệch offsetDays so với hôm nay (0 = hôm nay, -1 = hôm qua)
function shiftDateKey(offsetDays) {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  return toLocalDateKey(d);
}

// Định dạng khóa ngày YYYY-MM-DD sang nhãn tiếng Việt (Hôm nay / Hôm qua / DD/MM/YYYY)
function formatDateKeyVi(dateKey) {
  if (!dateKey || dateKey === 'UNKNOWN') return 'Chưa rõ ngày';
  const [y, m, d] = dateKey.split('-').map(Number);
  if (!y || !m || !d) return dateKey;
  const dt = new Date(y, m - 1, d);
  const ddmm = `${String(d).padStart(2, '0')}/${String(m).padStart(2, '0')}/${y}`;
  const todayKey = shiftDateKey(0);
  const yesterdayKey = shiftDateKey(-1);
  if (dateKey === todayKey) return `Hôm nay · ${ddmm}`;
  if (dateKey === yesterdayKey) return `Hôm qua · ${ddmm}`;
  return `${WEEKDAYS_VI[dt.getDay()]}, ${ddmm}`;
}

// Định dạng nhanh ngày ngắn DD/MM từ chuỗi ISO để hiển thị gọn trên thẻ phiên
function formatShortDateVi(iso) {
  const key = toLocalDateKey(iso);
  if (key === 'UNKNOWN') return '';
  const [y, m, d] = key.split('-');
  return `${d}/${m}/${y}`;
}

// Trang Hỗ trợ Giọng nói Trực tiếp 2 chiều giữa Web Staff và Đồng hồ Wear OS (UC-23)
export function VoiceSupport() {
  const navigate = useNavigate();
  const {
    currentStaff,
    lastVoiceEvent,
    liveConnected,
    match,
    notify,
    refreshFromApi,
    setVoiceSessions,
  } = useStore();

  const [sessions, setSessions] = useState([]);
  const [selectedId, setSelectedId] = useState('');
  const [detail, setDetail] = useState(null);
  const [statusFilter, setStatusFilter] = useState('OPEN'); // OPEN | CLOSED | ALL
  const [selectedDate, setSelectedDate] = useState(''); // '' = Tất cả ngày | YYYY-MM-DD
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const [messageInput, setMessageInput] = useState('');
  const [summaryNote, setSummaryNote] = useState('');
  const [showElderInfo, setShowElderInfo] = useState(false);
  const [showQuickReplies, setShowQuickReplies] = useState(false);
  const [pendingAction, setPendingAction] = useState(null); // null | 'END' | 'ESCALATE'
  const [ttsEnabled, setTtsEnabled] = useState(false);
  const [recording, setRecording] = useState(false);
  const [recordSeconds, setRecordSeconds] = useState(0);
  const [liveSubtitle, setLiveSubtitle] = useState('');

  const recordTimerRef = useRef(null);
  const recordStartedAtRef = useRef(0);
  const recognitionRef = useRef(null);
  const liveSubtitleRef = useRef('');
  const spokenIdsRef = useRef(new Set());

  // Tải danh sách tất cả phiên hỗ trợ giọng nói từ Backend (GET /api/v1/voice-support)
  const loadSessions = useCallback(async () => {
    try {
      const list = await listVoiceSupportSessions();
      setSessions(list);
      setVoiceSessions(list);
      setSelectedId((prev) => {
        if (prev && list.some((s) => s.id === prev)) return prev;
        const firstOpen = list.find(
          (s) => s.sessionStatus === 'REQUESTED' || s.sessionStatus === 'CONNECTED'
        );
        return firstOpen?.id || list[0]?.id || '';
      });
    } catch (err) {
      notify(err?.message || 'Không tải được danh sách phiên hỗ trợ giọng nói.');
    } finally {
      setLoading(false);
    }
  }, [notify, setVoiceSessions]);

  // Tải chi tiết nội dung hội thoại text của một phiên cụ thể (GET /api/v1/voice-support/{id})
  const loadDetail = useCallback(async (id) => {
    if (!id) {
      setDetail(null);
      return;
    }
    try {
      const data = await getVoiceSupportSession(id);
      setDetail(data);
    } catch {
      setDetail(null);
    }
  }, []);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadSessions();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadSessions]);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadDetail(selectedId);
    }, 0);
    return () => clearTimeout(timer);
  }, [selectedId, loadDetail]);

  useEffect(() => {
    if (!lastVoiceEvent) return undefined;
    const timer = setTimeout(() => {
      loadSessions();
      if (lastVoiceEvent.sessionId && lastVoiceEvent.sessionId === selectedId) {
        loadDetail(selectedId);
      }
    }, 0);
    return () => clearTimeout(timer);
  }, [lastVoiceEvent, selectedId, loadSessions, loadDetail]);

  useEffect(() => {
    if (!ttsEnabled || !detail?.messages?.length || typeof window === 'undefined' || !window.speechSynthesis) {
      return;
    }
    const elderMsgs = detail.messages.filter((m) => m.senderRole === 'ELDER');
    const latest = elderMsgs[elderMsgs.length - 1];
    if (!latest || spokenIdsRef.current.has(latest.id)) return;
    spokenIdsRef.current.add(latest.id);
    if (detail.sessionStatus !== 'CONNECTED') return;
    try {
      window.speechSynthesis.cancel();
      const utter = new SpeechSynthesisUtterance(latest.messageText);
      utter.lang = 'vi-VN';
      utter.rate = 0.98;
      window.speechSynthesis.speak(utter);
    } catch {
      // ignore speech autoplay error
    }
  }, [detail, ttsEnabled]);

  const todayKey = shiftDateKey(0);
  const yesterdayKey = shiftDateKey(-1);

  const filteredSessions = useMemo(() => {
    return sessions
      .filter((s) => {
        if (statusFilter === 'OPEN' && !['REQUESTED', 'CONNECTED'].includes(s.sessionStatus)) return false;
        if (statusFilter === 'CLOSED' && ['REQUESTED', 'CONNECTED'].includes(s.sessionStatus)) return false;
        if (selectedDate && toLocalDateKey(s.requestedAt) !== selectedDate) return false;
        return match(
          s.elderFullName,
          s.requestReason,
          s.handledByStaffName,
          s.assignedStaffName,
          s.guardianPhone
        );
      })
      .sort((a, b) => new Date(b.requestedAt || 0).getTime() - new Date(a.requestedAt || 0).getTime());
  }, [sessions, statusFilter, selectedDate, match]);

  const groupedSessions = useMemo(() => {
    const groups = new Map();
    for (const s of filteredSessions) {
      const key = toLocalDateKey(s.requestedAt);
      if (!groups.has(key)) {
        groups.set(key, []);
      }
      groups.get(key).push(s);
    }
    return Array.from(groups.entries())
      .sort(([a], [b]) => (a === 'UNKNOWN' ? 1 : b === 'UNKNOWN' ? -1 : b.localeCompare(a)))
      .map(([dateKey, items]) => ({
        dateKey,
        label: formatDateKeyVi(dateKey),
        items,
      }));
  }, [filteredSessions]);

  const openCount = sessions.filter((s) => s.sessionStatus === 'REQUESTED' || s.sessionStatus === 'CONNECTED').length;
  const waitingCount = sessions.filter((s) => s.sessionStatus === 'REQUESTED').length;

  const isOpen = detail && ['REQUESTED', 'CONNECTED'].includes(detail.sessionStatus);
  const lockedByOther =
    detail?.handledByStaffId && currentStaff?.id && detail.handledByStaffId !== currentStaff.id;

  // Tiếp nhận phiên hỗ trợ giọng nói từ đồng hồ người cao tuổi (PATCH /api/v1/voice-support/{id}/accept)
  const handleAccept = async (sessionId) => {
    setBusy(true);
    try {
      const updated = await acceptVoiceSupportSession(sessionId);
      setDetail(updated);
      await loadSessions();
      notify(`Đã kết nối kênh giọng nói với ${updated.elderFullName}.`);
    } catch (err) {
      notify(err?.message || 'Không thể tiếp nhận phiên hỗ trợ.');
    } finally {
      setBusy(false);
    }
  };

  // Gửi nội dung tin nhắn dạng text (lưu MySQL) để đồng hồ Wear OS phát 1 giọng TTS hệ thống (POST /{id}/messages)
  const handleSend = async (textOverride) => {
    const content = (textOverride ?? messageInput).trim();
    if (!content || !detail || busy) return;
    setBusy(true);
    try {
      const updated = await sendVoiceSupportMessage(detail.id, {
        messageText: content,
        audioDurationSec: Math.max(2, Math.round(content.length / 12)),
      });
      setDetail(updated);
      if (textOverride === undefined) setMessageInput('');
      await loadSessions();
    } catch (err) {
      notify(err?.message || 'Không gửi được lời thoại.');
    } finally {
      setBusy(false);
    }
  };

  // Dừng Web Speech Recognition và lấy đoạn text cuối cùng vừa nhận diện được
  const stopRecognitionAndFlush = () =>
    new Promise((resolve) => {
      const speech = recognitionRef.current;
      recognitionRef.current = null;
      if (!speech) {
        resolve();
        return;
      }
      let settled = false;
      const done = () => {
        if (settled) return;
        settled = true;
        resolve();
      };
      const timer = setTimeout(done, 600);
      speech.onend = () => {
        clearTimeout(timer);
        done();
      };
      try {
        speech.stop();
      } catch {
        clearTimeout(timer);
        done();
      }
    });

  // Bật/tắt micro trình duyệt (Web Speech STT) để chuyển giọng nói Staff thành text gửi trực tiếp về đồng hồ
  const handleToggleDirectVoice = async () => {
    if (!detail || busy) return;

    if (recording) {
      setRecording(false);
      clearInterval(recordTimerRef.current);
      setBusy(true);
      try {
        await stopRecognitionAndFlush();
        const durationSec = Math.max(
          1,
          Math.round((Date.now() - (recordStartedAtRef.current || Date.now())) / 1000)
        );
        const subtitle = (liveSubtitleRef.current || messageInput).trim();
        if (!subtitle) {
          notify('Chưa nhận diện được lời nói — vui lòng nói rõ hơn hoặc nhập chữ ở ô bên dưới.');
          return;
        }
        const updated = await sendVoiceSupportMessage(detail.id, {
          messageText: subtitle,
          audioDurationSec: durationSec,
        });
        setDetail(updated);
        setLiveSubtitle('');
        liveSubtitleRef.current = '';
        setMessageInput('');
        await loadSessions();
        notify(`Đã gửi lời thoại tới Đồng hồ của ${updated.elderFullName}!`);
      } catch (err) {
        notify(err?.message || 'Không gửi được lời thoại tới Đồng hồ.');
      } finally {
        setBusy(false);
        setRecordSeconds(0);
      }
      return;
    }

    const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRec) {
      notify('Trình duyệt không hỗ trợ nhận diện giọng nói — vui lòng dùng Chrome/Edge hoặc nhập chữ ở ô bên dưới.');
      return;
    }

    try {
      const speech = new SpeechRec();
      speech.lang = 'vi-VN';
      speech.continuous = true;
      speech.interimResults = true;
      speech.onresult = (e) => {
        let fullText = '';
        for (let i = 0; i < e.results.length; i += 1) {
          fullText += e.results[i][0].transcript;
        }
        liveSubtitleRef.current = fullText.trim();
        setLiveSubtitle(fullText.trim());
      };
      speech.onerror = (e) => {
        if (e?.error === 'not-allowed' || e?.error === 'service-not-allowed') {
          notify('Trình duyệt chưa được cấp quyền Micro. Hãy cho phép Micro hoặc nhập chữ gửi trực tiếp.');
        } else if (e?.error === 'audio-capture') {
          notify('Không tìm thấy Micro trên máy tính.');
        } else if (e?.error === 'network') {
          notify('Lỗi mạng nhận diện giọng nói — vui lòng nhập chữ ở ô bên dưới để gửi ngay.');
        }
      };
      speech.start();
      recognitionRef.current = speech;
      recordStartedAtRef.current = Date.now();
      setRecordSeconds(0);
      setLiveSubtitle('');
      liveSubtitleRef.current = '';
      setRecording(true);
      recordTimerRef.current = setInterval(() => {
        setRecordSeconds((s) => s + 1);
      }, 1000);
    } catch (err) {
      notify(err?.message || 'Không mở được Micro trên trình duyệt.');
    }
  };

  // Hủy bản ghi âm/nhận diện giọng nói đang dở mà không gửi đi
  const handleCancelRecording = async () => {
    setRecording(false);
    clearInterval(recordTimerRef.current);
    setRecordSeconds(0);
    setLiveSubtitle('');
    liveSubtitleRef.current = '';
    if (recognitionRef.current) {
      try {
        recognitionRef.current.abort();
      } catch {
        // ignore
      }
      recognitionRef.current = null;
    }
  };

  // Kết thúc phiên hỗ trợ giọng nói khi người cao tuổi đã ổn định (PATCH /api/v1/voice-support/{id}/end)
  const handleEndSession = async () => {
    if (!detail || busy) return;
    setBusy(true);
    try {
      const updated = await endVoiceSupportSession(detail.id, {
        summaryNote: summaryNote.trim() || 'Đã hỗ trợ giọng nói ổn định cho người cao tuổi.',
      });
      setDetail(updated);
      setSummaryNote('');
      setPendingAction(null);
      await loadSessions();
      notify(`Đã kết thúc phiên hỗ trợ cho ${updated.elderFullName}.`);
    } catch (err) {
      notify(err?.message || 'Không thể kết thúc phiên hỗ trợ.');
    } finally {
      setBusy(false);
    }
  };

  // Nâng cấp phiên thoại thành cảnh báo SOS khẩn cấp để điều phối 115 (POST /api/v1/voice-support/{id}/escalate)
  const handleEscalate = async () => {
    if (!detail || busy) return;
    setBusy(true);
    try {
      const updated = await escalateVoiceSupportSession(detail.id, {
        summaryNote:
          summaryNote.trim() ||
          `Chuyển khẩn cấp từ phiên hỗ trợ giọng nói (${detail.elderFullName}).`,
      });
      setDetail(updated);
      setSummaryNote('');
      setPendingAction(null);
      await loadSessions();
      await refreshFromApi();
      notify('Đã chuyển thành Cảnh báo Khẩn cấp SOS!');
      if (updated.escalatedAlertId) {
        navigate(`/staff/alerts/${updated.escalatedAlertId}`);
      }
    } catch (err) {
      notify(err?.message || 'Không thể chuyển thành cảnh báo khẩn cấp.');
    } finally {
      setBusy(false);
    }
  };

  // Lấy chữ cái đầu tên người cao tuổi để hiển thị trong avatar tròn
  const getInitial = (name) => (name ? name.trim().slice(-1).toUpperCase() : 'N');

  const chatMessages = useMemo(
    () => (detail?.messages || []).filter((m) => m.senderRole !== 'SYSTEM'),
    [detail]
  );

  return (
    <>
      <PageHead title="Hỗ trợ Giọng nói">
        <div className="row wrap">
          {waitingCount > 0 && <Badge tone="orange">Chờ: {waitingCount}</Badge>}
          <Badge tone="teal">Đang mở: {openCount}</Badge>
          <Badge tone={liveConnected ? 'green' : 'orange'}>
            {liveConnected ? 'SSE' : 'Đang nối...'}
          </Badge>
          <Button
            variant={ttsEnabled ? 'tint' : 'outline'}
            icon={ttsEnabled ? 'volume_up' : 'volume_off'}
            onClick={() => setTtsEnabled((v) => !v)}
          >
            Loa: {ttsEnabled ? 'Bật' : 'Tắt'}
          </Button>
        </div>
      </PageHead>

      <div style={{ marginBottom: 14 }}>
        <PackageCancelRequestsPanel onlyPending />
      </div>

      <div className="voice-desk">
        {/* Cột trái: Hàng đợi phiên theo ngày (gọn 2 dòng/phiên) */}
        <section className="card">
          <div className="card-head">
            <h2><Icon name="support_agent" size={19} />Phiên ({sessions.length})</h2>
            <Tabs
              value={statusFilter}
              onChange={setStatusFilter}
              items={[
                ['OPEN', 'Mở'],
                ['CLOSED', 'Đóng'],
                ['ALL', 'Tất cả'],
              ]}
            />
          </div>

          <div className="voice-date-bar">
            <div className="row tight wrap">
              <button
                type="button"
                className={`voice-date-chip ${selectedDate === '' ? 'active' : ''}`}
                onClick={() => setSelectedDate('')}
              >
                Tất cả
              </button>
              <button
                type="button"
                className={`voice-date-chip ${selectedDate === todayKey ? 'active' : ''}`}
                onClick={() => setSelectedDate(todayKey)}
              >
                Hôm nay
              </button>
              <button
                type="button"
                className={`voice-date-chip ${selectedDate === yesterdayKey ? 'active' : ''}`}
                onClick={() => setSelectedDate(yesterdayKey)}
              >
                Hôm qua
              </button>
            </div>
            <input
              type="date"
              className="voice-date-input"
              aria-label="Lọc phiên thoại theo ngày"
              value={selectedDate}
              onChange={(e) => setSelectedDate(e.target.value)}
            />
          </div>

          {loading ? (
            <div className="empty">Đang tải...</div>
          ) : !groupedSessions.length ? (
            <div className="empty">
              {selectedDate ? `Không có phiên ngày ${formatDateKeyVi(selectedDate)}.` : 'Chưa có phiên thoại nào.'}
            </div>
          ) : (
            <div className="voice-queue-list">
              {groupedSessions.map((group) => (
                <div key={group.dateKey} className="voice-date-group">
                  <div className="voice-date-group-head">
                    <span>
                      <Icon name="calendar_today" size={13} />
                      {group.label}
                    </span>
                    <Badge tone="teal">{group.items.length}</Badge>
                  </div>
                  <div className="voice-date-group-items">
                    {group.items.map((s) => {
                      const meta = VOICE_STATUS_META[s.sessionStatus] || VOICE_STATUS_META.REQUESTED;
                      const active = s.id === selectedId;
                      return (
                        <button
                          key={s.id}
                          type="button"
                          className={`voice-queue-item ${active ? 'active' : ''} ${s.sessionStatus === 'REQUESTED' ? 'waiting' : ''}`}
                          onClick={() => {
                            setSelectedId(s.id);
                            setPendingAction(null);
                          }}
                        >
                          <div className="row between tight">
                            <div className="row tight" style={{ minWidth: 0 }}>
                              <Avatar letter={getInitial(s.elderFullName)} tone={active ? 'teal' : 'blue'} size={34} />
                              <b style={{ fontSize: 13.5, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                                {s.elderFullName}
                              </b>
                            </div>
                            <Badge tone={meta.tone}>{meta.label}</Badge>
                          </div>
                          <div className="row between tight">
                            <small>
                              {formatTimeHHMM(s.requestedAt)} · {s.handledByStaffName || s.assignedStaffName || 'Chưa gán'}
                            </small>
                            {s.escalatedAlertId && <Badge tone="red">SOS</Badge>}
                          </div>
                        </button>
                      );
                    })}
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>

        {/* Cột phải: Phòng Thoại tinh gọn */}
        <section className="card">
          {!detail ? (
            <div className="empty" style={{ padding: '64px 24px' }}>
              <Icon name="record_voice_over" size={40} />
              <h3 style={{ marginTop: 10 }}>Chọn một phiên thoại</h3>
            </div>
          ) : (
            <div className="stack" style={{ gap: 12 }}>
              {/* Header 1 hàng gọn */}
              <div className="row between wrap" style={{ gap: 10 }}>
                <div className="row tight">
                  <Avatar letter={getInitial(detail.elderFullName)} tone="teal" size={40} />
                  <div>
                    <div className="row tight wrap">
                      <h2 style={{ fontSize: 17 }}>{detail.elderFullName}</h2>
                      <Badge tone={(VOICE_STATUS_META[detail.sessionStatus] || VOICE_STATUS_META.REQUESTED).tone}>
                        {(VOICE_STATUS_META[detail.sessionStatus] || VOICE_STATUS_META.REQUESTED).label}
                      </Badge>
                    </div>
                    <small>
                      {formatTimeHHMM(detail.requestedAt)}
                      {formatShortDateVi(detail.requestedAt) ? ` · ${formatShortDateVi(detail.requestedAt)}` : ''}
                      {detail.guardianPhone ? ` · Người thân: ${detail.guardianPhone}` : ''}
                    </small>
                  </div>
                </div>

                <div className="row tight wrap">
                  <Button
                    variant={showElderInfo ? 'tint' : 'outline'}
                    icon="info"
                    onClick={() => setShowElderInfo((v) => !v)}
                  >
                    Hồ sơ
                  </Button>
                  {detail.sessionStatus === 'REQUESTED' && (
                    <Button variant="primary" icon="call" disabled={busy} onClick={() => handleAccept(detail.id)}>
                      Tiếp nhận
                    </Button>
                  )}
                  {detail.escalatedAlertId && (
                    <Button
                      variant="danger"
                      icon="emergency"
                      onClick={() => navigate(`/staff/alerts/${detail.escalatedAlertId}`)}
                    >
                      Mở SOS
                    </Button>
                  )}
                  {isOpen && !lockedByOther && (
                    <>
                      <Button
                        variant="danger-soft"
                        icon="emergency"
                        disabled={busy}
                        onClick={() => setPendingAction((v) => (v === 'ESCALATE' ? null : 'ESCALATE'))}
                      >
                        Chuyển SOS
                      </Button>
                      <Button
                        variant="primary"
                        icon="check_circle"
                        disabled={busy}
                        onClick={() => setPendingAction((v) => (v === 'END' ? null : 'END'))}
                      >
                        Kết thúc
                      </Button>
                    </>
                  )}
                </div>
              </div>

              {/* Ngăn Hồ sơ thu gọn (chỉ mở khi bấm nút Hồ sơ) */}
              {showElderInfo && (
                <div className="voice-info-drawer">
                  <span><Icon name="location_on" size={15} />{detail.elderHomeAddress || 'Chưa có địa chỉ'}</span>
                  <span>
                    <Icon name="call" size={15} />
                    {detail.guardianFullName || 'Người thân'} · <b>{detail.guardianPhone || 'N/A'}</b>
                  </span>
                  {detail.elderMedicalNotes && (
                    <span><Icon name="medical_information" size={15} />{detail.elderMedicalNotes}</span>
                  )}
                </div>
              )}

              {/* Thanh xác nhận gọn khi bấm Kết thúc / Chuyển SOS */}
              {pendingAction && isOpen && !lockedByOther && (
                <div className={`voice-action-confirm ${pendingAction === 'ESCALATE' ? 'danger' : ''}`}>
                  <input
                    className="voice-text-input"
                    value={summaryNote}
                    onChange={(e) => setSummaryNote(e.target.value)}
                    placeholder={
                      pendingAction === 'ESCALATE'
                        ? 'Lý do chuyển khẩn cấp SOS 115 (tùy chọn)...'
                        : 'Ghi chú kết thúc phiên (tùy chọn)...'
                    }
                  />
                  <Button
                    variant={pendingAction === 'ESCALATE' ? 'danger' : 'primary'}
                    disabled={busy}
                    onClick={pendingAction === 'ESCALATE' ? handleEscalate : handleEndSession}
                  >
                    {pendingAction === 'ESCALATE' ? 'Xác nhận SOS' : 'Xác nhận đóng'}
                  </Button>
                  <Button variant="outline" onClick={() => setPendingAction(null)}>
                    Hủy
                  </Button>
                </div>
              )}

              {/* Khung hội thoại rộng rãi */}
              <div className="voice-feed">
                {!chatMessages.length ? (
                  <div className="empty" style={{ margin: 'auto', padding: '24px 12px' }}>
                    Chưa có lời thoại — bấm <b>Nói</b> hoặc nhập tin nhắn bên dưới.
                  </div>
                ) : (
                  chatMessages.map((m) => {
                    const roleCls = m.senderRole === 'STAFF' ? 'staff' : 'elder';
                    return (
                      <div key={m.id} className={`voice-bubble ${roleCls}`}>
                        <div className="voice-bubble-head">
                          {roleCls === 'staff' ? 'Staff' : 'Bác'} · {formatTimeHHMM(m.createdAt)}
                        </div>
                        <div>{m.messageText}</div>
                      </div>
                    );
                  })
                )}
              </div>

              {isOpen && !lockedByOther && (
                <>
                  {recording && (
                    <div className="voice-live-bar">
                      <span className="voice-rec-dot" style={{ background: 'var(--danger)' }} />
                      <span className="grow">
                        {liveSubtitle || 'Đang nghe giọng nói tiếng Việt...'}
                      </span>
                      <small className="danger-text"><b>{recordSeconds}s</b></small>
                    </div>
                  )}

                  {showQuickReplies && (
                    <div className="voice-quick-pills">
                      {QUICK_STAFF_REPLIES.map((q) => (
                        <button
                          key={q}
                          type="button"
                          className="voice-quick-pill"
                          disabled={busy || recording}
                          onClick={() => {
                            handleSend(q);
                            setShowQuickReplies(false);
                          }}
                        >
                          {q}
                        </button>
                      ))}
                    </div>
                  )}

                  {/* Thanh thao tác hợp nhất 1 hàng: Mic + Mẫu nhanh + Ô nhập + Gửi */}
                  <div className={`voice-composer-bar ${recording ? 'recording' : ''}`}>
                    <Button
                      variant={recording ? 'danger' : 'primary'}
                      icon={recording ? 'stop_circle' : 'mic'}
                      disabled={busy}
                      onClick={handleToggleDirectVoice}
                    >
                      {recording ? `Gửi (${recordSeconds}s)` : 'Nói'}
                    </Button>
                    {recording && (
                      <Button variant="outline" icon="close" onClick={handleCancelRecording}>
                        Hủy
                      </Button>
                    )}
                    <Button
                      variant={showQuickReplies ? 'tint' : 'outline'}
                      icon="bolt"
                      disabled={busy || recording}
                      onClick={() => setShowQuickReplies((v) => !v)}
                    >
                      Mẫu nhanh
                    </Button>
                    <input
                      className="voice-text-input"
                      value={messageInput}
                      disabled={recording || busy}
                      onChange={(e) => setMessageInput(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' && !e.shiftKey) {
                          e.preventDefault();
                          handleSend();
                        }
                      }}
                      placeholder="Nhập lời nhắn gửi đồng hồ..."
                    />
                    <Button
                      variant="tint"
                      icon="send"
                      disabled={busy || recording || !messageInput.trim()}
                      onClick={() => handleSend()}
                    >
                      Gửi
                    </Button>
                  </div>
                </>
              )}

              {lockedByOther && isOpen && (
                <div className="voice-medical-note">
                  <Icon name="lock" size={16} />
                  <span>Đang do <b>{detail.handledByStaffName}</b> phụ trách.</span>
                </div>
              )}

              {!isOpen && detail.summaryNote && (
                <div className="voice-meta-strip">
                  <span><Icon name="fact_check" size={15} /><b>Kết luận:</b> {detail.summaryNote}</span>
                </div>
              )}
            </div>
          )}
        </section>
      </div>
    </>
  );
}
