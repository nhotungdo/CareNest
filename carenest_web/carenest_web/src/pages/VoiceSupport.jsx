import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Tabs } from '../components/ui.jsx';
import { formatRelativeTime, formatTimeHHMM } from '../services/alertService.js';
import {
  QUICK_STAFF_REPLIES,
  VOICE_STATUS_META,
  acceptVoiceSupportSession,
  endVoiceSupportSession,
  escalateVoiceSupportSession,
  fetchVoiceAudioBlobUrl,
  getVoiceSupportSession,
  listVoiceSupportSessions,
  sendVoiceSupportAudio,
  sendVoiceSupportMessage,
} from '../services/voiceSupportService.js';
import { startWavVoiceRecorder } from '../services/voiceRecorder.js';
import { useStore } from '../store.jsx';

const WEEKDAYS_VI = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];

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

function shiftDateKey(offsetDays) {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  return toLocalDateKey(d);
}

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

function formatShortDateVi(iso) {
  const key = toLocalDateKey(iso);
  if (key === 'UNKNOWN') return '';
  const [y, m, d] = key.split('-');
  return `${d}/${m}/${y}`;
}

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
  const [ttsEnabled, setTtsEnabled] = useState(true);
  const [recording, setRecording] = useState(false);
  const [recordSeconds, setRecordSeconds] = useState(0);
  const [micLevel, setMicLevel] = useState(0);
  const [liveSubtitle, setLiveSubtitle] = useState('');
  const [audioUrls, setAudioUrls] = useState({});

  const recorderRef = useRef(null);
  const recordTimerRef = useRef(null);
  const recognitionRef = useRef(null);
  const liveSubtitleRef = useRef('');
  const spokenIdsRef = useRef(new Set());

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

  const handlePlayMessageAudio = async (messageId) => {
    try {
      let url = audioUrls[messageId];
      if (!url) {
        url = await fetchVoiceAudioBlobUrl(messageId);
        setAudioUrls((prev) => ({ ...prev, [messageId]: url }));
      }
      const audio = new Audio(url);
      await audio.play();
    } catch (err) {
      notify(err?.message || 'Không phát được bản ghi âm.');
    }
  };

  const handleToggleDirectVoice = async () => {
    if (!detail || busy) return;

    if (recording) {
      setRecording(false);
      clearInterval(recordTimerRef.current);
      setMicLevel(0);
      if (recognitionRef.current) {
        try {
          recognitionRef.current.stop();
        } catch {
          // ignore
        }
        recognitionRef.current = null;
      }

      const activeRec = recorderRef.current;
      recorderRef.current = null;
      if (!activeRec) return;

      setBusy(true);
      try {
        const { blob, durationSec } = await activeRec.stop();
        const subtitle = (liveSubtitleRef.current || messageInput).trim();
        const updated = await sendVoiceSupportAudio(detail.id, {
          audioBlob: blob,
          messageText: subtitle || undefined,
          audioDurationSec: durationSec,
        });
        setDetail(updated);
        setLiveSubtitle('');
        liveSubtitleRef.current = '';
        setMessageInput('');
        await loadSessions();
        notify(`Đã truyền giọng nói trực tiếp (${durationSec}s) tới Đồng hồ của ${updated.elderFullName}!`);
      } catch (err) {
        notify(err?.message || 'Không gửi được giọng nói tới Đồng hồ.');
      } finally {
        setBusy(false);
        setRecordSeconds(0);
      }
      return;
    }

    try {
      const rec = await startWavVoiceRecorder({
        onLevel: (lvl) => setMicLevel(lvl),
      });
      recorderRef.current = rec;
      setRecordSeconds(0);
      setLiveSubtitle('');
      liveSubtitleRef.current = '';
      setRecording(true);
      recordTimerRef.current = setInterval(() => {
        setRecordSeconds((s) => s + 1);
      }, 1000);

      const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
      if (SpeechRec) {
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
          speech.onerror = () => {};
          speech.start();
          recognitionRef.current = speech;
        } catch {
          // ignore STT error
        }
      }
    } catch (err) {
      notify(err?.message || 'Không mở được Micro trên trình duyệt.');
    }
  };

  const handleCancelRecording = async () => {
    setRecording(false);
    clearInterval(recordTimerRef.current);
    setRecordSeconds(0);
    setMicLevel(0);
    setLiveSubtitle('');
    liveSubtitleRef.current = '';
    if (recognitionRef.current) {
      try {
        recognitionRef.current.stop();
      } catch {
        // ignore
      }
      recognitionRef.current = null;
    }
    if (recorderRef.current) {
      await recorderRef.current.cancel();
      recorderRef.current = null;
    }
  };

  const handleEndSession = async () => {
    if (!detail || busy) return;
    setBusy(true);
    try {
      const updated = await endVoiceSupportSession(detail.id, {
        summaryNote: summaryNote.trim() || 'Đã hỗ trợ giọng nói ổn định cho người cao tuổi.',
      });
      setDetail(updated);
      setSummaryNote('');
      await loadSessions();
      notify(`Đã kết thúc phiên hỗ trợ giọng nói cho ${updated.elderFullName}.`);
    } catch (err) {
      notify(err?.message || 'Không thể kết thúc phiên hỗ trợ.');
    } finally {
      setBusy(false);
    }
  };

  const handleEscalate = async () => {
    if (!detail || busy) return;
    setBusy(true);
    try {
      const updated = await escalateVoiceSupportSession(detail.id, {
        summaryNote:
          summaryNote.trim() ||
          `Chuyển khẩn cấp từ phiên hỗ trợ giọng nói (${detail.elderFullName}): ${detail.requestReason || ''}`,
      });
      setDetail(updated);
      setSummaryNote('');
      await loadSessions();
      await refreshFromApi();
      notify('Đã chuyển thành Cảnh báo Khẩn cấp SOS! Đang mở trang xử lý sự cố...');
      if (updated.escalatedAlertId) {
        navigate(`/staff/alerts/${updated.escalatedAlertId}`);
      }
    } catch (err) {
      notify(err?.message || 'Không thể chuyển thành cảnh báo khẩn cấp.');
    } finally {
      setBusy(false);
    }
  };

  const getInitial = (name) => (name ? name.trim().slice(-1).toUpperCase() : 'N');

  return (
    <>
      <PageHead
        title="Hỗ trợ Giọng nói trực tiếp"
        sub="Quản lý các kênh thoại hai chiều giữa Nhân viên trực và Đồng hồ người cao tuổi theo thời gian thực"
      >
        <div className="row wrap">
          <Badge tone={liveConnected ? 'green' : 'orange'}>
            {liveConnected ? 'SSE Trực tiếp' : 'Đang kết nối SSE...'}
          </Badge>
          <Button
            variant={ttsEnabled ? 'tint' : 'outline'}
            icon={ttsEnabled ? 'volume_up' : 'volume_off'}
            className="lg"
            onClick={() => setTtsEnabled((v) => !v)}
          >
            {ttsEnabled ? 'Loa tự đọc: Bật' : 'Loa tự đọc: Tắt'}
          </Button>
          <Button variant="outline" icon="refresh" className="lg" onClick={loadSessions}>
            Làm mới
          </Button>
        </div>
      </PageHead>

      <div className="grid-3">
        <div className="card voice-kpi">
          <span className={`square lg ${waitingCount > 0 ? 'orange' : 'green'}`}>
            <Icon name="ring_volume" size={22} />
          </span>
          <div>
            <small>Đang chờ kết nối</small>
            <strong>{waitingCount}</strong>
            <small className={waitingCount > 0 ? 'warn-text' : 'ok-text'}>
              {waitingCount > 0 ? 'Có phiên thoại cần tiếp nhận' : 'Không có cuộc gọi chờ'}
            </small>
          </div>
        </div>
        <div className="card voice-kpi">
          <span className="square lg teal">
            <Icon name="record_voice_over" size={22} />
          </span>
          <div>
            <small>Phiên đang hoạt động</small>
            <strong>{openCount}</strong>
            <small>Sẵn sàng nói trực tiếp tới đồng hồ</small>
          </div>
        </div>
        <div className="card voice-kpi">
          <span className="square lg blue">
            <Icon name="history" size={22} />
          </span>
          <div>
            <small>Tổng phiên đã lưu</small>
            <strong>{sessions.length}</strong>
            <small>Lưu đầy đủ audio & lịch sử thoại</small>
          </div>
        </div>
      </div>

      <div className="voice-desk">
        {/* Cột trái: Hàng đợi phiên thoại */}
        <section className="card">
          <div className="card-head">
            <h2><Icon name="support_agent" size={20} />Phiên thoại</h2>
            <Tabs
              value={statusFilter}
              onChange={setStatusFilter}
              items={[
                ['OPEN', 'Đang mở'],
                ['CLOSED', 'Đã đóng'],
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
                Tất cả ngày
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
            <div className="empty">Đang tải danh sách phiên hỗ trợ...</div>
          ) : !groupedSessions.length ? (
            <div className="empty">
              {selectedDate
                ? `Chưa có phiên hỗ trợ giọng nói nào trong ngày ${formatDateKeyVi(selectedDate)}.`
                : 'Chưa có phiên hỗ trợ giọng nói nào trong mục này.'}
            </div>
          ) : (
            <div className="voice-queue-list">
              {groupedSessions.map((group) => (
                <div key={group.dateKey} className="voice-date-group">
                  <div className="voice-date-group-head">
                    <span>
                      <Icon name="calendar_today" size={14} />
                      {group.label}
                    </span>
                    <Badge tone="teal">{group.items.length} phiên</Badge>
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
                          onClick={() => setSelectedId(s.id)}
                        >
                          <div className="row between">
                            <div className="row tight">
                              <Avatar letter={getInitial(s.elderFullName)} tone={active ? 'teal' : 'blue'} />
                              <div>
                                <b style={{ display: 'block', fontSize: 13.5 }}>{s.elderFullName}</b>
                                <small>
                                  {formatTimeHHMM(s.requestedAt)} · {formatRelativeTime(s.requestedAt)}
                                </small>
                              </div>
                            </div>
                            <Badge tone={meta.tone}>{meta.label}</Badge>
                          </div>
                          <div className="voice-queue-reason">
                            {s.requestReason || 'Kênh hỗ trợ giọng nói trực tiếp'}
                          </div>
                          <div className="row between">
                            <small>Phụ trách: {s.handledByStaffName || s.assignedStaffName || 'Chưa gán'}</small>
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

        {/* Cột phải: Phòng Thoại Trực Tiếp */}
        <section className="card">
          {!detail ? (
            <div className="empty" style={{ padding: '56px 24px' }}>
              <Icon name="record_voice_over" size={44} />
              <h3 style={{ marginTop: 10 }}>Chọn một phiên hỗ trợ giọng nói</h3>
              <p style={{ marginTop: 6, color: 'var(--muted)' }}>
                Khi Staff bấm <b>Nói trực tiếp</b> trong chi tiết cảnh báo SOS hoặc người cao tuổi kết nối, phiên thoại hai chiều sẽ hiển thị tại đây.
              </p>
            </div>
          ) : (
            <div className="stack">
              {/* Header thông tin người cao tuổi */}
              <div className="row between wrap">
                <div className="row">
                  <Avatar letter={getInitial(detail.elderFullName)} tone="teal" />
                  <div>
                    <div className="row tight">
                      <h2 style={{ fontSize: 18 }}>{detail.elderFullName}</h2>
                      <Badge tone={(VOICE_STATUS_META[detail.sessionStatus] || VOICE_STATUS_META.REQUESTED).tone}>
                        {(VOICE_STATUS_META[detail.sessionStatus] || VOICE_STATUS_META.REQUESTED).label}
                      </Badge>
                    </div>
                    <small>
                      Mở lúc {formatTimeHHMM(detail.requestedAt)}
                      {formatShortDateVi(detail.requestedAt) ? ` · ${formatShortDateVi(detail.requestedAt)}` : ''} · Phụ trách:{' '}
                      <b>{detail.handledByStaffName || detail.assignedStaffName || 'Chưa nhận'}</b>
                    </small>
                  </div>
                </div>

                <div className="row wrap">
                  {detail.sessionStatus === 'REQUESTED' && (
                    <Button variant="primary" icon="call" className="lg" disabled={busy} onClick={() => handleAccept(detail.id)}>
                      Tiếp nhận phiên thoại
                    </Button>
                  )}
                  {detail.escalatedAlertId && (
                    <Button
                      variant="danger"
                      icon="emergency"
                      className="lg"
                      onClick={() => navigate(`/staff/alerts/${detail.escalatedAlertId}`)}
                    >
                      Mở Cảnh báo SOS
                    </Button>
                  )}
                </div>
              </div>

              {/* Dải thông tin nhanh */}
              <div className="voice-meta-strip">
                <span><Icon name="location_on" size={16} />{detail.elderHomeAddress || 'Chưa có địa chỉ'}</span>
                <span>
                  <Icon name="call" size={16} />
                  Người thân: <b>{detail.guardianFullName || 'N/A'}</b> ({detail.guardianPhone || 'N/A'})
                </span>
              </div>

              {detail.elderMedicalNotes && (
                <div className="voice-medical-note">
                  <Icon name="medical_information" size={18} />
                  <span><b>Tiền sử y tế:</b> {detail.elderMedicalNotes}</span>
                </div>
              )}

              {/* Luồng hội thoại hai chiều */}
              <div className="voice-feed">
                {(detail.messages || []).map((m) => {
                  const roleCls =
                    m.senderRole === 'STAFF' ? 'staff' : m.senderRole === 'ELDER' ? 'elder' : 'system';
                  return (
                    <div key={m.id} className={`voice-bubble ${roleCls}`}>
                      {roleCls !== 'system' && (
                        <div className="voice-bubble-head">
                          {roleCls === 'staff' ? `Staff · ${m.senderName}` : `Người cao tuổi · ${m.senderName}`} ·{' '}
                          {formatTimeHHMM(m.createdAt)}
                        </div>
                      )}
                      <div>{m.messageText}</div>
                      {m.hasAudio && (
                        <button
                          type="button"
                          className="voice-audio-pill"
                          onClick={() => handlePlayMessageAudio(m.id)}
                        >
                          <Icon name="play_arrow" size={16} />
                          Nghe lại giọng nói{m.audioDurationSec ? ` (${m.audioDurationSec}s)` : ''}
                        </button>
                      )}
                    </div>
                  );
                })}
              </div>

              {isOpen && !lockedByOther && (
                <>
                  {/* Bảng Bộ đàm nói trực tiếp WAV 16kHz */}
                  <div className={`voice-ptt-box ${recording ? 'recording' : ''}`}>
                    <div className="row between wrap">
                      <div className="row wrap">
                        <Button
                          variant={recording ? 'danger' : 'primary'}
                          icon={recording ? 'stop_circle' : 'mic'}
                          className="big"
                          disabled={busy}
                          onClick={handleToggleDirectVoice}
                        >
                          {recording ? (
                            <>
                              <span className="voice-rec-dot" />
                              Dừng &amp; Phát ra Đồng hồ ({recordSeconds}s)
                            </>
                          ) : (
                            'Nói trực tiếp tới Đồng hồ (Giọng thật)'
                          )}
                        </Button>
                        {recording && (
                          <Button variant="outline" icon="close" className="lg" onClick={handleCancelRecording}>
                            Hủy ghi
                          </Button>
                        )}
                      </div>
                      <small>
                        {recording
                          ? 'Đang thu WAV 16kHz — thả/dừng để phát thẳng ra loa đồng hồ'
                          : 'Giọng thật của Staff sẽ tự động phát trên loa Smartwatch'}
                      </small>
                    </div>

                    {recording && (
                      <div className="stack" style={{ gap: 6 }}>
                        <div className="voice-meter">
                          <div className="voice-meter-fill" style={{ width: `${Math.max(8, micLevel)}%` }} />
                        </div>
                        {liveSubtitle && (
                          <small className="danger-text">
                            <b>Phụ đề đang nhận diện:</b> {liveSubtitle}
                          </small>
                        )}
                      </div>
                    )}
                  </div>

                  {/* Câu trả lời nhanh (TTS) */}
                  <div className="voice-quick-pills">
                    {QUICK_STAFF_REPLIES.map((q) => (
                      <button
                        key={q}
                        type="button"
                        className="voice-quick-pill"
                        disabled={busy || recording}
                        onClick={() => handleSend(q)}
                      >
                        {q}
                      </button>
                    ))}
                  </div>

                  {/* Ô nhắn chữ (Đồng hồ đọc TTS) */}
                  <div className="voice-input-row">
                    <input
                      className="voice-text-input"
                      value={messageInput}
                      onChange={(e) => setMessageInput(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' && !e.shiftKey) {
                          e.preventDefault();
                          handleSend();
                        }
                      }}
                      placeholder="Hoặc nhập câu nhắn chữ để Đồng hồ tự đọc thành tiếng tiếng Việt..."
                    />
                    <Button
                      variant="tint"
                      icon="send"
                      className="lg"
                      disabled={busy || recording || !messageInput.trim()}
                      onClick={() => handleSend()}
                    >
                      Gửi chữ (TTS)
                    </Button>
                  </div>

                  {/* Thanh kết thúc / Chuyển SOS */}
                  <div className="card-actions between" style={{ flexDirection: 'column', alignItems: 'stretch', gap: 10 }}>
                    <input
                      className="voice-text-input"
                      value={summaryNote}
                      onChange={(e) => setSummaryNote(e.target.value)}
                      placeholder="Ghi chú tổng kết phiên hỗ trợ (hoặc lý do chuyển khẩn cấp SOS 115)..."
                    />
                    <div className="row between wrap">
                      <Button variant="danger-soft" icon="emergency" className="lg" disabled={busy} onClick={handleEscalate}>
                        Chuyển Cảnh báo SOS 115
                      </Button>
                      <Button variant="primary" icon="check_circle" className="lg" disabled={busy} onClick={handleEndSession}>
                        Hoàn tất &amp; Kết thúc phiên
                      </Button>
                    </div>
                  </div>
                </>
              )}

              {lockedByOther && isOpen && (
                <div className="voice-medical-note">
                  <Icon name="lock" size={18} />
                  <span>Phiên này đang được nhân viên <b>{detail.handledByStaffName}</b> trực tiếp hỗ trợ.</span>
                </div>
              )}

              {!isOpen && detail.summaryNote && (
                <div className="voice-meta-strip">
                  <span><Icon name="fact_check" size={16} /><b>Kết luận phiên:</b> {detail.summaryNote}</span>
                </div>
              )}
            </div>
          )}
        </section>
      </div>
    </>
  );
}
