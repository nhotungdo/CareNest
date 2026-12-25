import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Tabs } from '../components/ui.jsx';
import PackageCancelRequestsPanel from '../components/PackageCancelRequestsPanel.jsx';
import { formatTimeHHMM } from '../services/alertService.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import {
  QUICK_STAFF_REPLIES,
  VOICE_STATUS_META,
  acceptVoiceSupportSession,
  endVoiceSupportSession,
  escalateVoiceSupportSession,
  fetchVoiceAudioBlobUrl,
  getVoiceSupportSession,
  listVoiceSupportSessions,
  requestVoiceSupportSession,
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
    authSession,
    currentStaff,
    families,
    shifts,
    myAttendance,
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

  const [showNewSession, setShowNewSession] = useState(false);
  const [newElderId, setNewElderId] = useState('');
  const [newReason, setNewReason] = useState('');

  const [messageInput, setMessageInput] = useState('');
  const [summaryNote, setSummaryNote] = useState('');
  const [showElderInfo, setShowElderInfo] = useState(false);
  const [showQuickReplies, setShowQuickReplies] = useState(false);
  const [pendingAction, setPendingAction] = useState(null); // null | 'END' | 'ESCALATE'
  const [ttsEnabled, setTtsEnabled] = useState(false);
  const [recording, setRecording] = useState(false);
  const [recordSeconds, setRecordSeconds] = useState(0);
  const [liveSubtitle, setLiveSubtitle] = useState('');
  const [playingMsgId, setPlayingMsgId] = useState('');

  const recordTimerRef = useRef(null);
  const recordStartedAtRef = useRef(0);
  const recognitionRef = useRef(null);
  const manualStopRef = useRef(false);
  const liveSubtitleRef = useRef('');
  const spokenIdsRef = useRef(new Set());
  const audioPlayerRef = useRef(null);
  const feedEndRef = useRef(null);

  const isStaffRole = String(authSession?.role || '').toLowerCase() === 'staff';
  const isReadOnlyShift = isStaffRole && myAttendance != null && myAttendance.hasActiveShiftNow === false;

  const assignedElders = useMemo(() => {
    const activeIds = Array.isArray(myAttendance?.activeShiftElderIds)
      ? myAttendance.activeShiftElderIds
      : [];
    if (isStaffRole && activeIds.length > 0) {
      const idSet = new Set(activeIds);
      const scoped = families.filter((f) => idSet.has(f.id));
      if (scoped.length > 0) return scoped;
    }
    return getAssignedElderlyForStaff(currentStaff?.id, shifts, families, currentStaff?.assignedElderIds);
  }, [isStaffRole, myAttendance, families, currentStaff, shifts]);

  const abortRecording = useCallback(() => {
    manualStopRef.current = true;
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
  }, []);

  const stopReplayAudio = useCallback(() => {
    if (audioPlayerRef.current) {
      try {
        audioPlayerRef.current.pause();
        if (audioPlayerRef.current.dataset?.blobUrl) {
          URL.revokeObjectURL(audioPlayerRef.current.dataset.blobUrl);
        }
      } catch {
        // ignore
      }
      audioPlayerRef.current = null;
    }
    if (typeof window !== 'undefined' && window.speechSynthesis) {
      try {
        window.speechSynthesis.cancel();
      } catch {
        // ignore
      }
    }
    setPlayingMsgId('');
  }, []);

  // Dọn dẹp Micro, timer và audio khi rời trang
  useEffect(() => () => {
    abortRecording();
    stopReplayAudio();
  }, [abortRecording, stopReplayAudio]);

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

  // Tải chi tiết nội dung hội thoại của một phiên cụ thể (GET /api/v1/voice-support/{id})
  const loadDetail = useCallback(async (id) => {
    if (!id) {
      setDetail(null);
      return;
    }
    try {
      const data = await getVoiceSupportSession(id);
      // Đánh dấu các tin nhắn ELDER lịch sử đã tồn tại để bật Loa không đọc lại tin cũ
      (data?.messages || []).forEach((m) => {
        if (m.senderRole === 'ELDER' && m.id) {
          spokenIdsRef.current.add(m.id);
        }
      });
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
      abortRecording();
      stopReplayAudio();
      loadDetail(selectedId);
    }, 0);
    return () => clearTimeout(timer);
  }, [selectedId, loadDetail, abortRecording, stopReplayAudio]);

  // Cập nhật trực tiếp từ SSE lastVoiceEvent (0ms latency, không gọi lại API thừa)
  useEffect(() => {
    const payload = lastVoiceEvent?.payload;
    if (!payload?.id) return undefined;
    const timer = setTimeout(() => {
      setSessions((prev) => {
        const exists = prev.some((s) => s.id === payload.id);
        return exists
          ? prev.map((s) => (s.id === payload.id ? { ...s, ...payload } : s))
          : [payload, ...prev];
      });
      if (payload.id === selectedId) {
        setDetail(payload);
      }
    }, 0);
    return () => clearTimeout(timer);
  }, [lastVoiceEvent, selectedId]);

  // Dự phòng tự đồng bộ mỗi 5s nếu SSE mất kết nối để vẫn nhận được lời phản hồi từ đồng hồ
  useEffect(() => {
    if (liveConnected || !selectedId) return undefined;
    const timer = setInterval(() => {
      loadDetail(selectedId);
    }, 5000);
    return () => clearInterval(timer);
  }, [liveConnected, selectedId, loadDetail]);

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

  // Khi đổi tab lọc Mở/Đóng/Ngày mà phiên đang chọn không còn trong danh sách -> chọn phiên đầu tiên hiển thị
  useEffect(() => {
    if (!filteredSessions.length) return undefined;
    if (filteredSessions.some((s) => s.id === selectedId)) return undefined;
    const timer = setTimeout(() => {
      setSelectedId(filteredSessions[0].id);
      setPendingAction(null);
    }, 0);
    return () => clearTimeout(timer);
  }, [filteredSessions, selectedId]);

  const isOpen = detail && ['REQUESTED', 'CONNECTED'].includes(detail.sessionStatus);
  const lockedByOther =
    detail?.handledByStaffId && currentStaff?.id && detail.handledByStaffId !== currentStaff.id;
  const canMutateSession = Boolean(isOpen && !lockedByOther && !isReadOnlyShift);

  // Staff chủ động mở kênh hỗ trợ giọng nói mới tới đồng hồ một người cao tuổi trong ca trực
  const handleStartNewSession = async (e) => {
    e.preventDefault();
    const elderId = newElderId || assignedElders[0]?.id;
    if (!elderId || busy || isReadOnlyShift) return;
    setBusy(true);
    try {
      const created = await requestVoiceSupportSession({
        elderId,
        requestReason: newReason.trim() || 'Nhân viên trực chủ động kết nối hỏi thăm qua đồng hồ.',
      });
      setStatusFilter('OPEN');
      setSelectedDate('');
      setSelectedId(created.id);
      setDetail(created);
      setSessions((prev) => {
        const exists = prev.some((s) => s.id === created.id);
        return exists
          ? prev.map((s) => (s.id === created.id ? { ...s, ...created } : s))
          : [created, ...prev];
      });
      setShowNewSession(false);
      setNewReason('');
      notify(
        created.deduplicated
          ? `Đã mở lại phiên thoại đang hoạt động của ${created.elderFullName}.`
          : `Đã mở kênh giọng nói trực tiếp với ${created.elderFullName}!`
      );
    } catch (err) {
      notify(err?.message || 'Không thể mở phiên hỗ trợ giọng nói mới.');
    } finally {
      setBusy(false);
    }
  };

  // Tiếp nhận phiên hỗ trợ giọng nói từ đồng hồ người cao tuổi (PATCH /api/v1/voice-support/{id}/accept)
  const handleAccept = async (sessionId) => {
    if (busy || isReadOnlyShift) return;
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

  // Gửi nội dung tin nhắn dạng text để Backend tạo giọng TTS và đồng hồ Wear OS phát ra loa
  const handleSend = async (textOverride) => {
    const content = (textOverride ?? messageInput).trim();
    if (!content || !detail || busy || !canMutateSession) return;
    setBusy(true);
    try {
      const updated = await sendVoiceSupportMessage(detail.id, {
        messageText: content,
        audioDurationSec: Math.max(2, Math.round(content.length / 12)),
      });
      setDetail(updated);
      if (textOverride === undefined) setMessageInput('');
      setSessions((prev) => prev.map((s) => (s.id === updated.id ? { ...s, ...updated } : s)));
    } catch (err) {
      notify(err?.message || 'Không gửi được lời thoại.');
    } finally {
      setBusy(false);
    }
  };

  // Phát lại âm thanh TTS (MP3 từ backend nếu có, hoặc Web Speech Synthesis) của một tin nhắn thoại
  const handleReplayMessage = async (msg) => {
    if (!msg) return;
    if (playingMsgId === msg.id) {
      stopReplayAudio();
      return;
    }
    stopReplayAudio();
    setPlayingMsgId(msg.id);
    if (msg.hasAudio) {
      try {
        const blobUrl = await fetchVoiceAudioBlobUrl(msg.id);
        const audio = new Audio(blobUrl);
        audio.dataset.blobUrl = blobUrl;
        audioPlayerRef.current = audio;
        audio.onended = () => stopReplayAudio();
        audio.onerror = () => stopReplayAudio();
        await audio.play();
        return;
      } catch {
        // Fallback đọc bằng Web Speech Synthesis nếu không tải được file MP3
      }
    }
    if (typeof window !== 'undefined' && window.speechSynthesis && msg.messageText) {
      try {
        const utter = new SpeechSynthesisUtterance(msg.messageText);
        utter.lang = 'vi-VN';
        utter.rate = 0.98;
        utter.onend = () => setPlayingMsgId('');
        utter.onerror = () => setPlayingMsgId('');
        window.speechSynthesis.speak(utter);
        return;
      } catch {
        // ignore
      }
    }
    setPlayingMsgId('');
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

  // Bật/tắt micro trình duyệt (Web Speech STT) chuyển giọng nói Staff sang text để Đồng hồ phát TTS
  const handleToggleDirectVoice = async () => {
    if (!detail || busy || !canMutateSession) return;

    if (recording) {
      manualStopRef.current = true;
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
        setSessions((prev) => prev.map((s) => (s.id === updated.id ? { ...s, ...updated } : s)));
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
      manualStopRef.current = false;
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
          abortRecording();
          notify('Trình duyệt chưa được cấp quyền Micro. Hãy cho phép Micro hoặc nhập chữ gửi trực tiếp.');
        } else if (e?.error === 'audio-capture') {
          abortRecording();
          notify('Không tìm thấy Micro trên máy tính.');
        } else if (e?.error === 'network') {
          abortRecording();
          notify('Lỗi mạng nhận diện giọng nói — vui lòng nhập chữ ở ô bên dưới để gửi ngay.');
        }
      };
      speech.onend = () => {
        if (!manualStopRef.current && recognitionRef.current === speech) {
          recognitionRef.current = null;
          clearInterval(recordTimerRef.current);
          setRecording(false);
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
      abortRecording();
      notify(err?.message || 'Không mở được Micro trên trình duyệt.');
    }
  };

  // Hủy bản nhận diện giọng nói đang dở mà không gửi đi
  const handleCancelRecording = () => {
    abortRecording();
  };

  // Kết thúc phiên hỗ trợ giọng nói khi người cao tuổi đã ổn định (PATCH /api/v1/voice-support/{id}/end)
  const handleEndSession = async () => {
    if (!detail || busy || !canMutateSession) return;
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
    if (!detail || busy || !canMutateSession) return;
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

  // Lấy chữ cái đầu của tên (từ cuối trong họ tên tiếng Việt) để hiển thị trong avatar tròn
  const getInitial = (name) => {
    const parts = String(name || '').trim().split(/\s+/).filter(Boolean);
    return parts.length ? parts[parts.length - 1][0].toUpperCase() : 'N';
  };

  const chatMessages = useMemo(
    () => (detail?.messages || []).filter((m) => m.senderRole !== 'SYSTEM'),
    [detail]
  );

  // Tự động cuộn xuống tin nhắn mới nhất mỗi khi chuyển phiên hoặc có lời thoại mới
  useEffect(() => {
    feedEndRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [chatMessages.length, selectedId]);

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
            variant="outline"
            icon="refresh"
            disabled={busy}
            onClick={() => {
              loadSessions();
              if (selectedId) loadDetail(selectedId);
            }}
          >
            Làm mới
          </Button>
          <Button
            variant={ttsEnabled ? 'tint' : 'outline'}
            icon={ttsEnabled ? 'volume_up' : 'volume_off'}
            onClick={() => setTtsEnabled((v) => !v)}
          >
            Loa: {ttsEnabled ? 'Bật' : 'Tắt'}
          </Button>
          {!isReadOnlyShift && (
            <Button
              variant="primary"
              icon="add_call"
              disabled={busy || assignedElders.length === 0}
              onClick={() => {
                setNewElderId((prev) => prev || assignedElders[0]?.id || '');
                setShowNewSession((v) => !v);
              }}
            >
              Mở phiên mới
            </Button>
          )}
        </div>
      </PageHead>

      {isReadOnlyShift && (
        <div className="alert-banner warn" role="status" style={{ marginBottom: 12 }}>
          <Icon name="visibility" size={18} />
          <span>
            Bạn đang ngoài khung giờ ca trực nên trang Hỗ trợ Giọng nói ở <b>chế độ chỉ xem</b> (không thể mở phiên mới, gửi thoại hay kết thúc phiên).
          </span>
        </div>
      )}

      {showNewSession && !isReadOnlyShift && (
        <form className="card" onSubmit={handleStartNewSession} style={{ marginBottom: 14, padding: '12px 14px' }}>
          <div className="row between wrap" style={{ gap: 10, alignItems: 'flex-end' }}>
            <label style={{ flex: '1 1 220px' }}>
              Chọn người cao tuổi trong ca trực
              <select
                value={newElderId || assignedElders[0]?.id || ''}
                onChange={(e) => setNewElderId(e.target.value)}
                disabled={busy}
              >
                {assignedElders.map((e) => (
                  <option key={e.id} value={e.id}>
                    {e.name}{e.phone ? ` · ${e.phone}` : ''}
                  </option>
                ))}
              </select>
            </label>
            <label style={{ flex: '2 1 260px' }}>
              Lý do / Lời mở đầu (tùy chọn)
              <input
                value={newReason}
                onChange={(e) => setNewReason(e.target.value)}
                placeholder="VD: Hỏi thăm sức khỏe đầu ca trực..."
                disabled={busy}
              />
            </label>
            <div className="row tight">
              <Button type="submit" variant="primary" icon="record_voice_over" disabled={busy || !assignedElders.length}>
                {busy ? 'Đang mở...' : 'Kết nối đồng hồ'}
              </Button>
              <Button type="button" variant="outline" onClick={() => setShowNewSession(false)}>
                Hủy
              </Button>
            </div>
          </div>
        </form>
      )}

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
                  {detail.sessionStatus === 'REQUESTED' && !isReadOnlyShift && (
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
                  {canMutateSession && (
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

              {detail.requestReason && (
                <div className="voice-meta-strip">
                  <span><Icon name="chat_bubble_outline" size={15} /><b>Nội dung yêu cầu:</b> {detail.requestReason}</span>
                </div>
              )}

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
              {pendingAction && canMutateSession && (
                <div className={`voice-action-confirm ${pendingAction === 'ESCALATE' ? 'danger' : ''}`}>
                  <input
                    className="voice-text-input"
                    value={summaryNote}
                    onChange={(e) => setSummaryNote(e.target.value)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter') {
                        e.preventDefault();
                        if (pendingAction === 'ESCALATE') handleEscalate();
                        else handleEndSession();
                      }
                    }}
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
                  <>
                    {chatMessages.map((m) => {
                      const roleCls = m.senderRole === 'STAFF' ? 'staff' : 'elder';
                      const isPlaying = playingMsgId === m.id;
                      return (
                        <div key={m.id} className={`voice-bubble ${roleCls}`}>
                          <div className="voice-bubble-head" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                            <span>{roleCls === 'staff' ? (m.senderName || 'Staff') : 'Bác'} · {formatTimeHHMM(m.createdAt)}</span>
                            <button
                              type="button"
                              title={isPlaying ? 'Dừng phát' : 'Nghe lại lời thoại'}
                              onClick={() => handleReplayMessage(m)}
                              style={{
                                background: 'transparent',
                                border: 'none',
                                padding: 0,
                                cursor: 'pointer',
                                color: 'inherit',
                                display: 'inline-flex',
                                alignItems: 'center',
                                opacity: isPlaying ? 1 : 0.75,
                              }}
                            >
                              <Icon name={isPlaying ? 'stop_circle' : 'volume_up'} size={15} />
                            </button>
                          </div>
                          <div>{m.messageText}</div>
                        </div>
                      );
                    })}
                    <div ref={feedEndRef} />
                  </>
                )}
              </div>

              {canMutateSession && (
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
