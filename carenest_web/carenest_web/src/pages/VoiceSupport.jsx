import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Badge, Button, Icon, PageHead } from '../components/ui.jsx';
import { formatRelativeTime, formatTimeHHMM } from '../services/alertService.js';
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
  const [statusFilter, setStatusFilter] = useState('OPEN'); // OPEN | ALL | CLOSED
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const [messageInput, setMessageInput] = useState('');
  const [summaryNote, setSummaryNote] = useState('');
  const [ttsEnabled, setTtsEnabled] = useState(true);
  const [listening, setListening] = useState(false);
  const recognitionRef = useRef(null);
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

  // Đồng bộ realtime khi có sự kiện SSE voice.* từ Spring Boot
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

  // Tự động đọc giọng nói tin nhắn mới từ Người cao tuổi (nếu bật TTS)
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
      // Bỏ qua nếu trình duyệt chặn autoplay speech
    }
  }, [detail, ttsEnabled]);

  const filteredSessions = useMemo(() => {
    return sessions.filter((s) => {
      if (statusFilter === 'OPEN' && !['REQUESTED', 'CONNECTED'].includes(s.sessionStatus)) return false;
      if (statusFilter === 'CLOSED' && ['REQUESTED', 'CONNECTED'].includes(s.sessionStatus)) return false;
      return match(
        s.elderFullName,
        s.requestReason,
        s.handledByStaffName,
        s.assignedStaffName,
        s.guardianPhone
      );
    });
  }, [sessions, statusFilter, match]);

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

  const handleToggleMic = () => {
    const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRec) {
      notify('Trình duyệt không hỗ trợ nhận diện giọng nói Web Speech; vui lòng nhập nội dung hoặc chọn câu nhanh.');
      return;
    }
    if (listening && recognitionRef.current) {
      recognitionRef.current.stop();
      setListening(false);
      return;
    }
    const rec = new SpeechRec();
    rec.lang = 'vi-VN';
    rec.interimResults = false;
    rec.onresult = (e) => {
      const transcript = e.results?.[0]?.[0]?.transcript || '';
      if (transcript) {
        setMessageInput((prev) => (prev ? `${prev} ${transcript}` : transcript));
      }
    };
    rec.onerror = () => setListening(false);
    rec.onend = () => setListening(false);
    recognitionRef.current = rec;
    setListening(true);
    rec.start();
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

  return (
    <>
      <PageHead
        title="Hỗ trợ Giọng nói trực tiếp"
        sub="Tiếp nhận yêu cầu gọi hỗ trợ giọng nói từ Đồng hồ người cao tuổi, trao đổi hai chiều theo thời gian thực và chuyển khẩn cấp nếu cần"
      >
        <div className="row wrap">
          <Badge tone={liveConnected ? 'ok' : 'warn'}>
            {liveConnected ? 'SSE Trực tiếp' : 'Đang kết nối SSE...'}
          </Badge>
          <Button
            variant={ttsEnabled ? 'soft' : 'ghost'}
            icon={ttsEnabled ? 'volume_up' : 'volume_off'}
            onClick={() => setTtsEnabled((v) => !v)}
          >
            {ttsEnabled ? 'Đang bật loa TTS' : 'Tắt loa TTS'}
          </Button>
          <Button variant="ghost" icon="refresh" onClick={loadSessions}>
            Làm mới
          </Button>
        </div>
      </PageHead>

      <div className="grid g3 mb">
        <div className="card stat">
          <small>Chờ tiếp nhận</small>
          <strong>{waitingCount}</strong>
          <small className={waitingCount > 0 ? 'warn-text' : 'ok-text'}>
            {waitingCount > 0 ? 'Người cao tuổi đang gọi từ Đồng hồ' : 'Không có cuộc gọi chờ'}
          </small>
        </div>
        <div className="card stat">
          <small>Phiên đang mở</small>
          <strong>{openCount}</strong>
          <small>Đang kết nối & chờ nhận</small>
        </div>
        <div className="card stat">
          <small>Tổng lịch sử phiên</small>
          <strong>{sessions.length}</strong>
          <small>Đồng bộ trực tiếp MySQL</small>
        </div>
      </div>

      <div className="grid" style={{ gridTemplateColumns: 'minmax(280px, 360px) 1fr', gap: 16, alignItems: 'start' }}>
        {/* Hàng đợi yêu cầu hỗ trợ giọng nói */}
        <div className="card">
          <div className="row spread mb">
            <strong>Hàng đợi gọi hỗ trợ</strong>
            <div className="row" style={{ gap: 6 }}>
              {[
                ['OPEN', 'Đang mở'],
                ['CLOSED', 'Đã đóng'],
                ['ALL', 'Tất cả'],
              ].map(([k, lbl]) => (
                <button
                  key={k}
                  type="button"
                  className={`chip ${statusFilter === k ? 'on' : ''}`}
                  onClick={() => setStatusFilter(k)}
                >
                  {lbl}
                </button>
              ))}
            </div>
          </div>

          {loading ? (
            <p className="muted">Đang tải danh sách phiên hỗ trợ...</p>
          ) : !filteredSessions.length ? (
            <p className="muted">Chưa có yêu cầu hỗ trợ giọng nói nào trong mục này.</p>
          ) : (
            <div className="stack" style={{ gap: 10 }}>
              {filteredSessions.map((s) => {
                const meta = VOICE_STATUS_META[s.sessionStatus] || VOICE_STATUS_META.REQUESTED;
                const active = s.id === selectedId;
                return (
                  <div
                    key={s.id}
                    onClick={() => setSelectedId(s.id)}
                    style={{
                      padding: 12,
                      borderRadius: 12,
                      cursor: 'pointer',
                      border: active ? '2px solid var(--teal)' : '1px solid var(--line)',
                      background: active ? 'rgba(13, 148, 136, 0.06)' : 'var(--card)',
                    }}
                  >
                    <div className="row spread" style={{ marginBottom: 4 }}>
                      <strong>{s.elderFullName}</strong>
                      <Badge tone={meta.tone}>{meta.label}</Badge>
                    </div>
                    <p className="muted" style={{ fontSize: 13, margin: '4px 0' }}>
                      {s.requestReason || 'Yêu cầu hỗ trợ giọng nói'}
                    </p>
                    <div className="row spread" style={{ fontSize: 12, color: 'var(--muted)' }}>
                      <span>{formatRelativeTime(s.requestedAt)}</span>
                      <span>{s.handledByStaffName || s.assignedStaffName || 'Chưa gán Staff'}</span>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {/* Khung phiên hỗ trợ giọng nói hai chiều */}
        <div className="card">
          {!detail ? (
            <div style={{ padding: '40px 16px', textAlign: 'center' }}>
              <Icon name="support_agent" size={44} />
              <h3>Chọn một yêu cầu hỗ trợ giọng nói</h3>
              <p className="muted">
                Khi người cao tuổi bấm "Gọi Staff hỗ trợ" trên Đồng hồ, yêu cầu sẽ xuất hiện tức thì tại đây qua SSE.
              </p>
            </div>
          ) : (
            <div className="stack" style={{ gap: 14 }}>
              <div className="row spread wrap" style={{ borderBottom: '1px solid var(--line)', paddingBottom: 12 }}>
                <div>
                  <div className="row" style={{ gap: 8, alignItems: 'center' }}>
                    <h3 style={{ margin: 0 }}>{detail.elderFullName}</h3>
                    <Badge tone={(VOICE_STATUS_META[detail.sessionStatus] || VOICE_STATUS_META.REQUESTED).tone}>
                      {(VOICE_STATUS_META[detail.sessionStatus] || VOICE_STATUS_META.REQUESTED).label}
                    </Badge>
                  </div>
                  <small className="muted">
                    Địa chỉ: {detail.elderHomeAddress || 'Chưa cập nhật'} · Người thân:{' '}
                    {detail.guardianFullName || 'N/A'} ({detail.guardianPhone || 'N/A'})
                  </small>
                  {detail.elderMedicalNotes && (
                    <div style={{ fontSize: 12.5, marginTop: 4, color: '#b45309' }}>
                      Tiền sử y tế: {detail.elderMedicalNotes}
                    </div>
                  )}
                </div>

                <div className="row wrap" style={{ gap: 8 }}>
                  {detail.sessionStatus === 'REQUESTED' && (
                    <Button
                      variant="primary"
                      icon="call"
                      disabled={busy}
                      onClick={() => handleAccept(detail.id)}
                    >
                      Nhận cuộc gọi hỗ trợ
                    </Button>
                  )}
                  {detail.escalatedAlertId && (
                    <Button
                      variant="danger"
                      icon="emergency"
                      onClick={() => navigate(`/staff/alerts/${detail.escalatedAlertId}`)}
                    >
                      Mở Cảnh báo SOS đã chuyển
                    </Button>
                  )}
                </div>
              </div>

              {/* Luồng lời thoại hai chiều */}
              <div
                style={{
                  minHeight: 240,
                  maxHeight: 360,
                  overflowY: 'auto',
                  padding: 12,
                  borderRadius: 12,
                  background: '#f8fafc',
                  border: '1px solid var(--line)',
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 10,
                }}
              >
                {(detail.messages || []).map((m) => {
                  const isStaff = m.senderRole === 'STAFF';
                  const isSystem = m.senderRole === 'SYSTEM';
                  return (
                    <div
                      key={m.id}
                      style={{
                        alignSelf: isSystem ? 'center' : isStaff ? 'flex-end' : 'flex-start',
                        maxWidth: isSystem ? '90%' : '78%',
                        padding: isSystem ? '6px 12px' : '10px 12px',
                        borderRadius: 12,
                        background: isSystem ? '#e2e8f0' : isStaff ? '#0d9488' : '#ffffff',
                        color: isStaff ? '#ffffff' : '#0f172a',
                        border: isStaff || isSystem ? 'none' : '1px solid #cbd5e1',
                        fontSize: isSystem ? 12 : 14,
                      }}
                    >
                      {!isSystem && (
                        <div style={{ fontSize: 11, opacity: 0.8, marginBottom: 3, fontWeight: 700 }}>
                          {isStaff ? `Staff · ${m.senderName}` : `Người cao tuổi · ${m.senderName}`} ·{' '}
                          {formatTimeHHMM(m.createdAt)}
                        </div>
                      )}
                      <div>{m.messageText}</div>
                    </div>
                  );
                })}
              </div>

              {isOpen && !lockedByOther && (
                <>
                  {/* Câu trả lời nhanh của Staff */}
                  <div className="row wrap" style={{ gap: 6 }}>
                    {QUICK_STAFF_REPLIES.map((q) => (
                      <button
                        key={q}
                        type="button"
                        className="chip"
                        disabled={busy}
                        onClick={() => handleSend(q)}
                      >
                        {q}
                      </button>
                    ))}
                  </div>

                  {/* Nhập / nói lời thoại gửi tới Đồng hồ */}
                  <div className="row" style={{ gap: 8 }}>
                    <input
                      className="input"
                      style={{ flex: 1 }}
                      value={messageInput}
                      onChange={(e) => setMessageInput(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter' && !e.shiftKey) {
                          e.preventDefault();
                          handleSend();
                        }
                      }}
                      placeholder="Nhập hoặc bấm Micro để nói phản hồi tới Đồng hồ người cao tuổi..."
                    />
                    <Button
                      variant={listening ? 'danger' : 'soft'}
                      icon={listening ? 'mic_off' : 'mic'}
                      onClick={handleToggleMic}
                    >
                      {listening ? 'Đang nghe...' : 'Nói'}
                    </Button>
                    <Button
                      variant="primary"
                      icon="send"
                      disabled={busy || !messageInput.trim()}
                      onClick={() => handleSend()}
                    >
                      Gửi tới Đồng hồ
                    </Button>
                  </div>

                  {/* Kết thúc hoặc Chuyển khẩn cấp SOS */}
                  <div
                    style={{
                      borderTop: '1px solid var(--line)',
                      paddingTop: 12,
                      display: 'flex',
                      flexDirection: 'column',
                      gap: 8,
                    }}
                  >
                    <input
                      className="input"
                      value={summaryNote}
                      onChange={(e) => setSummaryNote(e.target.value)}
                      placeholder="Ghi chú tổng kết phiên hỗ trợ (hoặc lý do chuyển khẩn cấp SOS)..."
                    />
                    <div className="row spread wrap" style={{ gap: 8 }}>
                      <Button variant="danger" icon="emergency" disabled={busy} onClick={handleEscalate}>
                        Chuyển thành Cảnh báo Khẩn cấp (SOS)
                      </Button>
                      <Button variant="primary" icon="check_circle" disabled={busy} onClick={handleEndSession}>
                        Hoàn tất & Kết thúc phiên
                      </Button>
                    </div>
                  </div>
                </>
              )}

              {lockedByOther && isOpen && (
                <div className="muted" style={{ color: '#b45309' }}>
                  Phiên này đang được nhân viên <strong>{detail.handledByStaffName}</strong> trực tiếp hỗ trợ.
                </div>
              )}

              {!isOpen && detail.summaryNote && (
                <div style={{ padding: 10, borderRadius: 10, background: '#f1f5f9', fontSize: 13 }}>
                  <strong>Kết luận phiên hỗ trợ:</strong> {detail.summaryNote}
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </>
  );
}
