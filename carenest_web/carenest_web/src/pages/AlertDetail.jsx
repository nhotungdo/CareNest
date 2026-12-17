import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead } from '../components/ui.jsx';
import { ALERT_SOURCES, ALERT_STATUS_META, SEVERITY_META } from '../data/constants.js';
import {
  DANGEROUS_ACTIONS,
  DANGEROUS_OUTCOME_OPTIONS,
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
import {
  endVoiceSupportSession,
  getActiveVoiceSupportForElder,
  requestVoiceSupportSession,
  sendVoiceSupportMessage,
} from '../services/voiceSupportService.js';
import { useStore } from '../store.jsx';
import { getStoredSession } from '../data/api.js';
import { getAuthToken } from '../services/apiClient.js';
import cameraImg from '../assets/camera.jpg';

async function extractPosterFromVideoUrl(videoObjectUrl) {
  return new Promise((resolve) => {
    const video = document.createElement('video');
    let settled = false;
    const finish = (val) => {
      if (settled) return;
      settled = true;
      video.src = '';
      resolve(val);
    };
    const guard = window.setTimeout(() => finish(null), 3500);
    video.muted = true;
    video.playsInline = true;
    video.preload = 'auto';
    video.onloadeddata = () => {
      try {
        if (video.duration && Number.isFinite(video.duration) && video.duration > 0.6) {
          video.currentTime = Math.min(1.0, video.duration / 2);
          return;
        }
        const c = document.createElement('canvas');
        c.width = video.videoWidth || 640;
        c.height = video.videoHeight || 360;
        c.getContext('2d')?.drawImage(video, 0, 0, c.width, c.height);
        window.clearTimeout(guard);
        finish(c.toDataURL('image/jpeg', 0.85));
      } catch {
        window.clearTimeout(guard);
        finish(null);
      }
    };
    video.onseeked = () => {
      try {
        const c = document.createElement('canvas');
        c.width = video.videoWidth || 640;
        c.height = video.videoHeight || 360;
        c.getContext('2d')?.drawImage(video, 0, 0, c.width, c.height);
        window.clearTimeout(guard);
        finish(c.toDataURL('image/jpeg', 0.85));
      } catch {
        window.clearTimeout(guard);
        finish(null);
      }
    };
    video.onerror = () => {
      window.clearTimeout(guard);
      finish(null);
    };
    video.src = videoObjectUrl;
  });
}

const CONCLUSION_OPTIONS = [
  {
    value: 'SAFE',
    cls: 'safe',
    icon: 'verified_user',
    title: 'An toàn / Đã ổn định',
    desc: 'Bác tỉnh táo, tình trạng ổn định — đóng sự cố an toàn',
  },
  {
    value: 'DANGEROUS',
    cls: 'danger',
    icon: 'gpp_maybe',
    title: 'Trường hợp nguy hiểm',
    desc: 'Cần cấp cứu 115, sơ cứu tại chỗ hoặc đưa đi viện',
  },
  {
    value: 'FALSE_ALARM',
    cls: 'false-alarm',
    icon: 'flag',
    title: 'Báo động giả',
    desc: 'Bấm nhầm nút SOS, đeo đồng hồ lỏng hoặc nhận diện nhầm',
  },
];

const QUICK_CONCLUSION_NOTES = {
  SAFE: [
    'Đã xác minh qua đồng hồ, bác tỉnh táo và sức khỏe ổn định.',
    'Chỉ số sinh tồn đã trở lại bình thường, tiếp tục theo dõi.',
  ],
  DANGEROUS: [
    'Đã hướng dẫn sơ cứu khẩn cấp và thông báo người giám hộ.',
    'Đã điều phối cấp cứu 115 tới địa chỉ nhà người cao tuổi.',
    'Người thân đã tiếp nhận và đưa bác đến cơ sở y tế.',
  ],
  FALSE_ALARM: [
    'Bác bấm nhầm nút SOS trên đồng hồ, đã xác minh bác khỏe mạnh.',
    'Đồng hồ đeo lỏng gây đo sai chỉ số, đã nhắc bác đeo lại.',
  ],
};

// Trang Chi tiết Cảnh báo: Điều phối 115, Xác minh 1 lần qua Đồng hồ & Kết luận đóng sự cố (UC-16..19)
export function AlertDetail() {
  const { id } = useParams();
  const navigate = useNavigate();
  const {
    alerts,
    families,
    staffs,
    currentStaff,
    lastAlertEvent,
    lastVoiceEvent,
    acknowledgeAlert,
    resolveAlert,
    notify,
  } = useStore();

  const [errMsg, setErrMsg] = useState('');
  const [detailAlert, setDetailAlert] = useState(null);
  const [detailLoading, setDetailLoading] = useState(true);
  const [localNotes, setLocalNotes] = useState([]);
  const [camImageSrc, setCamImageSrc] = useState('');
  const [camImageMode, setCamImageMode] = useState('fallback');
  const [incidentVideos, setIncidentVideos] = useState([]); // [{ url, meta }]
  const [activeVideoIdx, setActiveVideoIdx] = useState(0);

  // Bước 1: Xác minh 1 lần qua Đồng hồ + Nói trực tiếp giọng thật khi nguy cấp (UC-23)
  const [templates, setTemplates] = useState([]);
  const [selectedTemplateId, setSelectedTemplateId] = useState('');
  const [acking, setAcking] = useState(false);
  const [sendingVerify, setSendingVerify] = useState(false);
  const [voiceSession, setVoiceSession] = useState(null);
  const [voiceRecording, setVoiceRecording] = useState(false);
  const [voiceSending, setVoiceSending] = useState(false);
  const [voiceSeconds, setVoiceSeconds] = useState(0);
  const [voiceSubtitle, setVoiceSubtitle] = useState('');
  const [voiceTextInput, setVoiceTextInput] = useState('');
  const voiceTimerRef = useRef(null);
  const voiceStartedAtRef = useRef(0);
  const voiceSpeechRef = useRef(null);
  const voiceSubtitleRef = useRef('');

  // Bước 2: Điều phối 115 & Liên hệ Người giám hộ
  const [dispatchHotline, setDispatchHotline] = useState('115');
  const [dispatchUnit, setDispatchUnit] = useState('Trung tâm Cấp cứu 115');
  const [symptomsNote, setSymptomsNote] = useState('');
  const [guardianNotified, setGuardianNotified] = useState(true);
  const [dispatching, setDispatching] = useState(false);

  // Bước 3: Kết luận & Đóng sự cố (An toàn / Trường hợp nguy hiểm / Báo động giả)
  const [conclusionType, setConclusionType] = useState('SAFE'); // SAFE | DANGEROUS | FALSE_ALARM
  const conclusionTouchedRef = useRef(false);
  const [dangerousAction, setDangerousAction] = useState('FIRST_AID_GUIDE');
  const [familyContactedOnClose, setFamilyContactedOnClose] = useState(true);
  const [falseAlarmReason, setFalseAlarmReason] = useState('');
  const [remeasureRequested, setRemeasureRequested] = useState(false);
  const [note, setNote] = useState('');
  const [resolving, setResolving] = useState(false);

  // Tải chi tiết cảnh báo đầy đủ từ Backend (GET /api/v1/emergency-alerts/{id})
  const loadDetail = useCallback(async () => {
    setDetailLoading(true);
    try {
      const data = await getAlertById(id);
      setDetailAlert(data);
      if (data?.elderDetail?.localEmergencyPhone) {
        setDispatchHotline(data.elderDetail.localEmergencyPhone);
      }
      const hasDispatchLogs = Array.isArray(data?.dispatchLogs) && data.dispatchLogs.length > 0;
      const verSt = data?.activeVerification?.verificationStatus;
      if (hasDispatchLogs) {
        setDangerousAction('DISPATCH_AMBULANCE');
      }
      if (!conclusionTouchedRef.current && (hasDispatchLogs || verSt === 'REPLIED_NEED_HELP' || verSt === 'NO_REPLY')) {
        setConclusionType('DANGEROUS');
      }
      if (data?.elderlyId) {
        try {
          const activeVoice = await getActiveVoiceSupportForElder(data.elderlyId);
          setVoiceSession(activeVoice || null);
        } catch {
          // Không chặn chi tiết cảnh báo nếu chưa có phiên thoại
        }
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

  // Đồng bộ tin nhắn thoại realtime từ đồng hồ người cao tuổi khi đang ở trang AlertDetail
  useEffect(() => {
    const elderId = detailAlert?.elderlyId;
    if (!lastVoiceEvent || !elderId) return undefined;
    if (lastVoiceEvent.payload?.elderId !== elderId) return undefined;
    const timer = setTimeout(() => {
      setVoiceSession(lastVoiceEvent.payload);
    }, 0);
    return () => clearTimeout(timer);
  }, [lastVoiceEvent, detailAlert?.elderlyId]);

  const storeAlert = alerts.find((a) => a.id === id);
  const statusRank = { NEW: 0, ACKNOWLEDGED: 1, FALSE_ALARM: 2, RESOLVED: 3, DANGEROUS_RESOLVED: 4 };
  const mergedStatus = (() => {
    const dSt = detailAlert?.status;
    const sSt = storeAlert?.status;
    if (!dSt) return sSt;
    if (!sSt) return dSt;
    return (statusRank[sSt] ?? 0) > (statusRank[dSt] ?? 0) ? sSt : dSt;
  })();
  const alert = detailAlert
    ? {
        ...storeAlert,
        ...detailAlert,
        status: mergedStatus,
        occurrenceCount: Math.max(storeAlert?.occurrenceCount || 1, detailAlert.occurrenceCount || 1),
        acknowledgedBy: detailAlert.acknowledgedBy || storeAlert?.acknowledgedBy,
        acknowledgedById: detailAlert.acknowledgedById || storeAlert?.acknowledgedById,
        timeline: [...(detailAlert.timeline || []), ...localNotes],
      }
    : storeAlert;

  const alertSourceType = detailAlert?.sourceType || storeAlert?.sourceType || null;
  const matchedElder =
    detailAlert?.elderDetail ||
    families.find((f) => f.id === (detailAlert?.elderlyId || storeAlert?.elderlyId));
  const resolvedCamSerial =
    detailAlert?.cameraInfo?.camId ||
    storeAlert?.cameraInfo?.camId ||
    matchedElder?.cam ||
    '';

  const alertTargetTimeMs = (() => {
    const raw = alert?.lastTriggeredAt || alert?.createdAt;
    const ms = raw ? new Date(raw).getTime() : 0;
    return Number.isFinite(ms) ? ms : 0;
  })();

  useEffect(() => {
    let cancelled = false;
    let activeBlobUrl = '';
    let activeVideoUrls = [];
    let retryTimer = null;

    const pickIncidentRecordings = (list) => {
      if (!Array.isArray(list) || list.length === 0) return [];
      const sorted = [...list].sort(
        (a, b) => new Date(a.recordedAt || 0).getTime() - new Date(b.recordedAt || 0).getTime()
      );
      const refMs = alertTargetTimeMs || Date.now();
      const alertClips = sorted.filter((r) => r.triggerType === 'ALERT');
      const pool = alertClips.length > 0 ? alertClips : sorted;

      let best = pool[pool.length - 1];
      let bestDiff = Infinity;
      for (const clip of pool) {
        const startMs = new Date(clip.recordedAt || 0).getTime();
        const durMs = (Number(clip.durationSeconds) || 15) * 1000;
        const endMs = startMs + durMs;
        const diff = refMs >= startMs - 5000 && refMs <= endMs + 10000
          ? Math.abs(endMs - refMs) * 0.25
          : Math.abs(endMs - refMs);
        if (diff < bestDiff) {
          bestDiff = diff;
          best = clip;
        }
      }

      if (!best) return [];
      const idx = sorted.findIndex((r) => r.id === best.id);
      const chosen = [];
      // Nếu clip sự cố mới tách đoạn (< 6s), ghép thêm đoạn ngay trước đó để xem trọn quá trình ngã/gục
      if (idx > 0 && (Number(best.durationSeconds) || 0) < 6) {
        const prev = sorted[idx - 1];
        const gapMs =
          new Date(best.recordedAt || 0).getTime() -
          (new Date(prev.recordedAt || 0).getTime() + (Number(prev.durationSeconds) || 15) * 1000);
        if (Math.abs(gapMs) <= 25000) {
          chosen.push(prev);
        }
      }
      chosen.push(best);
      return chosen;
    };

    async function loadCameraEvidence(isRetry = false) {
      const token = getStoredSession()?.token || getAuthToken();
      if (!token) return;

      const setFromBlob = (blob, mode) => {
        if (cancelled || !blob || blob.size === 0) return false;
        const url = URL.createObjectURL(blob);
        if (activeBlobUrl) URL.revokeObjectURL(activeBlobUrl);
        activeBlobUrl = url;
        setCamImageSrc(url);
        setCamImageMode(mode);
        return true;
      };

      // 0. Tải video quá trình sự cố từ recordings
      let loadedVideos = [];
      if (resolvedCamSerial) {
        try {
          const recRes = await fetch(
            `/api/v1/camera-streams/${encodeURIComponent(resolvedCamSerial)}/recordings`,
            { headers: { Authorization: `Bearer ${token}` } }
          );
          if (recRes.ok) {
            const recJson = await recRes.json();
            const list = Array.isArray(recJson?.data) ? recJson.data : [];
            const selectedClips = pickIncidentRecordings(list);
            const fetched = [];
            for (const clip of selectedClips) {
              const vidRes = await fetch(
                `/api/v1/camera-streams/${encodeURIComponent(resolvedCamSerial)}/recordings/${encodeURIComponent(clip.id)}/video`,
                { headers: { Authorization: `Bearer ${token}` } }
              );
              if (vidRes.ok) {
                const vidBlob = await vidRes.blob();
                if (!cancelled && vidBlob.size > 0) {
                  const vidUrl = URL.createObjectURL(vidBlob);
                  fetched.push({ url: vidUrl, meta: clip });
                }
              }
            }
            if (!cancelled && fetched.length > 0) {
              activeVideoUrls.forEach((u) => URL.revokeObjectURL(u));
              activeVideoUrls = fetched.map((x) => x.url);
              loadedVideos = fetched;
              setIncidentVideos(fetched);
              setActiveVideoIdx(0);
            } else if (!cancelled && !isRetry) {
              // CameraWall có thể đang upload clip ALERT ngay sau khi phát cảnh báo: thử lại sau 1.8s
              retryTimer = window.setTimeout(() => {
                if (!cancelled) loadCameraEvidence(true);
              }, 1800);
            }
          }
        } catch {
          // Tiếp tục fallback ảnh chụp
        }
      }

      // 1. Tải ảnh chụp thực tế tại thời điểm sự cố (làm poster video hoặc fallback khi chưa có clip)
      if (id) {
        try {
          const snapRes = await fetch(
            `/api/v1/camera-streams/alerts/${encodeURIComponent(id)}/snapshot`,
            { headers: { Authorization: `Bearer ${token}` } }
          );
          if (snapRes.status === 200) {
            const blob = await snapRes.blob();
            if (setFromBlob(blob, 'snapshot')) return;
          }
        } catch {
          // Tiếp tục fallback nếu chưa có ảnh chụp sự cố
        }
      }

      // 2. Fallback: trích poster từ video sự cố vừa tải
      if (loadedVideos.length > 0) {
        const targetVideo = loadedVideos[loadedVideos.length - 1];
        const dataUrl = await extractPosterFromVideoUrl(targetVideo.url);
        if (!cancelled && dataUrl) {
          setCamImageSrc(dataUrl);
          setCamImageMode('recording');
          return;
        }
      }

      if (!cancelled) {
        setCamImageSrc('');
        setCamImageMode('fallback');
      }
    }

    loadCameraEvidence(false);
    return () => {
      cancelled = true;
      if (retryTimer) window.clearTimeout(retryTimer);
      if (activeBlobUrl) URL.revokeObjectURL(activeBlobUrl);
      activeVideoUrls.forEach((u) => URL.revokeObjectURL(u));
    };
  }, [id, resolvedCamSerial, alertTargetTimeMs]);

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

  const isClosed =
    alert.status === 'RESOLVED' ||
    alert.status === 'DANGEROUS_RESOLVED' ||
    alert.status === 'FALSE_ALARM';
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

  // Tiếp nhận & khóa quyền xử lý cảnh báo về Staff đang đăng nhập (PATCH /{id}/acknowledge)
  const handleAck = async () => {
    if (acking) return;
    setErrMsg('');
    setAcking(true);
    try {
      await acknowledgeAlert(alert.id);
      await loadDetail();
    } catch (err) {
      setErrMsg(err?.message || 'Không thể tiếp nhận xử lý cảnh báo.');
      notify(err?.message || 'Không thể tiếp nhận xử lý cảnh báo.');
      await loadDetail();
    } finally {
      setAcking(false);
    }
  };

  // Gửi mẫu câu hỏi xác minh 1 lần xuống đồng hồ Wear OS để phát TTS (POST /{id}/verify-voice)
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

  // Đánh dấu người cao tuổi không phản hồi sau khi hết thời gian chờ đồng hồ (POST /{id}/verify-reply)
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

  // Mục 1 ưu tiên: Ghi nhận điều phối cấp cứu 115 và gửi thông báo khẩn cấp sang Mobile Người giám hộ (POST /{id}/dispatch)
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

  // Mục 3: Chốt kết luận và đóng sự cố (An toàn / Trường hợp nguy hiểm / Báo động giả — PATCH /{id}/resolve)
  const handleResolve = async () => {
    setErrMsg('');
    if (conclusionType === 'FALSE_ALARM') {
      if (!falseAlarmReason && !note.trim()) {
        setErrMsg('Vui lòng chọn lý do báo động giả hoặc nhập ghi chú xác minh trước khi đóng.');
        return;
      }
      if (falseAlarmReason === 'OTHER' && !note.trim()) {
        setErrMsg('Vui lòng nhập ghi chú cụ thể khi chọn "Lý do khác".');
        return;
      }
    }
    if (conclusionType === 'DANGEROUS') {
      if (dangerousAction !== 'DISPATCH_AMBULANCE' && !note.trim()) {
        setErrMsg('Vui lòng nhập ghi chú xử lý chi tiết khi kết luận Trường hợp nguy hiểm.');
        return;
      }
    }

    const nextStatus =
      conclusionType === 'FALSE_ALARM'
        ? 'FALSE_ALARM'
        : conclusionType === 'DANGEROUS'
          ? 'DANGEROUS_RESOLVED'
          : 'RESOLVED';

    const resolvedAction =
      conclusionType === 'FALSE_ALARM'
        ? 'FALSE_ALARM'
        : conclusionType === 'DANGEROUS'
          ? (DANGEROUS_ACTIONS.includes(dangerousAction) ? dangerousAction : 'DANGEROUS_CONFIRMED')
          : 'SAFE_CONFIRMED';

    setResolving(true);
    try {
      await resolveAlert(alert.id, nextStatus, note.trim(), {
        falseAlarmReason: conclusionType === 'FALSE_ALARM' ? falseAlarmReason || null : null,
        remeasureRequested,
        emergencyDispatched:
          resolvedAction === 'DISPATCH_AMBULANCE' || dispatchLogs.length > 0,
        familyContacted:
          conclusionType === 'DANGEROUS'
            ? familyContactedOnClose || dispatchLogs.some((l) => l.guardianNotified)
            : dispatchLogs.some((l) => l.guardianNotified),
        actionTaken: resolvedAction,
      });
      setNote('');
      setFalseAlarmReason('');
      setRemeasureRequested(false);
      conclusionTouchedRef.current = false;
      await loadDetail();
    } catch (err) {
      setErrMsg(err.message || 'Không đóng được sự cố.');
    } finally {
      setResolving(false);
    }
  };

  // Ghi thêm một dòng nhật ký xử lý vào timeline cục bộ của cảnh báo
  const addLocalTimelineEntry = async (text) => {
    const actorLabel = currentStaff
      ? `${currentStaff.fullName} (${currentStaff.staffCode})`
      : 'Nhân viên trực';
    setLocalNotes((prev) => [...prev, { at: new Date().toISOString(), actor: actorLabel, text }]);
  };

  // Ghi nhận thao tác Staff gọi điện liên hệ trực tiếp cho Người giám hộ
  const handleCallRelative = async () => {
    if (!elder) return;
    await addLocalTimelineEntry(
      `Gọi điện cho người giám hộ: ${elder.relative} (${elder.relation}) · ${elder.phone}.`
    );
    notify(`Đang kết nối gọi ${elder.relative} · ${elder.phone}`);
  };

  // Dừng Web Speech Recognition và trả về chuỗi transcript cuối cùng đã thu được
  const stopVoiceSpeechAndFlush = () =>
    new Promise((resolve) => {
      const speech = voiceSpeechRef.current;
      voiceSpeechRef.current = null;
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

  // Gửi nội dung text thoại trực tiếp xuống phiên Voice Support để đồng hồ phát TTS
  const sendDirectVoiceText = async (rawText, durationSec = null) => {
    const transcript = String(rawText || '').trim();
    if (!transcript || !alert?.elderlyId) return;
    setErrMsg('');
    setVoiceSending(true);
    try {
      let activeSession = voiceSession;
      if (!activeSession || !['REQUESTED', 'CONNECTED'].includes(activeSession.sessionStatus)) {
        activeSession = await requestVoiceSupportSession({
          elderId: alert.elderlyId,
          requestReason: `Staff nói trực tiếp sau cảnh báo ${alert.sourceType} (${alert.id}).`,
        });
      }
      const updated = await sendVoiceSupportMessage(activeSession.id, {
        messageText: transcript,
        audioDurationSec: durationSec ?? Math.max(2, Math.round(transcript.length / 12)),
      });
      setVoiceSession(updated);
      setVoiceSubtitle('');
      voiceSubtitleRef.current = '';
      setVoiceTextInput('');
      await addLocalTimelineEntry(`Đã gửi lời thoại tới Đồng hồ: "${transcript}".`);
      notify('Đã gửi lời thoại tới Đồng hồ!');
    } catch (err) {
      setErrMsg(err?.message || 'Không gửi được lời thoại tới Đồng hồ.');
    } finally {
      setVoiceSending(false);
    }
  };

  // Bật/tắt chế độ nói trực tiếp 2 chiều (Web Speech STT) ngay trong màn chi tiết cảnh báo
  const handleToggleDirectVoice = async () => {
    if (!alert?.elderlyId || voiceSending) return;
    setErrMsg('');

    if (voiceRecording) {
      setVoiceRecording(false);
      clearInterval(voiceTimerRef.current);
      setVoiceSending(true);
      try {
        await stopVoiceSpeechAndFlush();
        const durationSec = Math.max(
          1,
          Math.round((Date.now() - (voiceStartedAtRef.current || Date.now())) / 1000)
        );
        const transcript = (voiceSubtitleRef.current || voiceTextInput).trim();
        if (!transcript) {
          setErrMsg('Chưa nhận diện được lời nói — vui lòng nói rõ hơn hoặc nhập chữ bên dưới.');
          setVoiceSending(false);
          return;
        }
        await sendDirectVoiceText(transcript, durationSec);
      } finally {
        setVoiceSeconds(0);
      }
      return;
    }

    const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!SpeechRec) {
      setErrMsg('Trình duyệt không hỗ trợ nhận diện giọng nói — vui lòng dùng Chrome/Edge hoặc nhập chữ bên dưới.');
      return;
    }

    try {
      const speech = new SpeechRec();
      speech.lang = 'vi-VN';
      speech.continuous = true;
      speech.interimResults = true;
      speech.onresult = (e) => {
        let full = '';
        for (let i = 0; i < e.results.length; i += 1) {
          full += e.results[i][0].transcript;
        }
        voiceSubtitleRef.current = full.trim();
        setVoiceSubtitle(full.trim());
      };
      speech.onerror = (e) => {
        if (e?.error === 'not-allowed' || e?.error === 'service-not-allowed') {
          setErrMsg('Trình duyệt chưa được cấp quyền Micro. Hãy cho phép Micro hoặc nhập chữ gửi trực tiếp.');
        } else if (e?.error === 'audio-capture') {
          setErrMsg('Không tìm thấy Micro trên máy tính.');
        } else if (e?.error === 'network') {
          setErrMsg('Lỗi mạng nhận diện giọng nói — vui lòng nhập chữ bên dưới để gửi ngay.');
        }
      };
      speech.start();
      voiceSpeechRef.current = speech;
      voiceStartedAtRef.current = Date.now();
      setVoiceSeconds(0);
      setVoiceSubtitle('');
      voiceSubtitleRef.current = '';
      setVoiceRecording(true);
      voiceTimerRef.current = setInterval(() => {
        setVoiceSeconds((s) => s + 1);
      }, 1000);
    } catch (err) {
      setErrMsg(err?.message || 'Không mở được Micro trên trình duyệt.');
    }
  };

  // Kết thúc phiên nói trực tiếp 2 chiều gắn với cảnh báo hiện tại
  const handleEndDirectVoice = async () => {
    if (!voiceSession?.id || voiceSending) return;
    setVoiceSending(true);
    try {
      await endVoiceSupportSession(voiceSession.id, {
        summaryNote: 'Kết thúc nói chuyện trực tiếp trong phiên xử lý cảnh báo.',
      });
      setVoiceSession(null);
      notify('Đã đóng kênh nói trực tiếp với Đồng hồ.');
    } catch (err) {
      setErrMsg(err?.message || 'Không đóng được kênh nói trực tiếp.');
    } finally {
      setVoiceSending(false);
    }
  };

  const vitals = alert.vitalsSnapshot || {
    bpm: elder?.bpm ?? '--',
    spo2: elder?.spo2 ?? '--',
    battery: elder?.watchBattery ?? '--',
    watchOnline: elder?.watchOnline ?? true,
  };

  const hrHigh = typeof vitals.bpm === 'number' && (vitals.bpm >= 105 || vitals.bpm <= 50);
  const spo2Low = typeof vitals.spo2 === 'number' && vitals.spo2 <= 93;

  const cleanSummary =
    alert.description && alert.description.trim() && alert.description.trim() !== (alert.title || '').trim()
      ? `${alert.title} · ${alert.description}`
      : alert.title || alert.description || '';

  return (
    <>
      <PageHead
        title={`Xử lý Cảnh báo · ${elder?.name || alert.elderFullName || 'Người cao tuổi'}`}
        sub={`${srcMeta.label} · Phát lúc ${formatTimeHHMM(alert.createdAt)} (${formatRelativeTime(alert.lastTriggeredAt)})`}
      >
        <div className="row wrap">
          <Button variant="outline" icon="arrow_back" className="lg" onClick={() => navigate('/staff')}>
            Danh sách cảnh báo
          </Button>
          {alert.status === 'NEW' && (
            <Button variant="primary" icon="how_to_reg" className="lg" disabled={acking} onClick={handleAck}>
              {acking ? 'Đang tiếp nhận...' : 'Tiếp nhận xử lý'}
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

      <div className={`card alert-hero ${isClosed ? 'resolved' : alert.severity === 'CRITICAL' ? 'critical' : ''}`} style={{ padding: '12px 16px' }}>
        <div className="row between wrap">
          <div className="row">
            {elder && <Avatar src={elder.avatar} letter={elder.letter} tone={elder.tone} size={40} />}
            <div>
              <div className="row tight wrap">
                <h2 style={{ fontSize: 17 }}>{elder?.name || alert.elderFullName || 'Người cao tuổi'}</h2>
                {elder?.age != null && <Badge tone="teal">{elder.age} tuổi</Badge>}
                <Badge tone={srcMeta.tone}>{srcMeta.short}</Badge>
                {sevMeta.label !== srcMeta.short && <Badge tone={sevMeta.tone}>{sevMeta.label}</Badge>}
                <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
                {alert.occurrenceCount > 1 && (
                  <Badge tone="purple">×{alert.occurrenceCount} lần</Badge>
                )}
                {dispatchLogs.length > 0 && <Badge tone="red">Đã gọi 115</Badge>}
              </div>
              {cleanSummary && (
                <small style={{ marginTop: 2, display: 'block' }}>{cleanSummary}</small>
              )}
            </div>
          </div>

          <small className="strong">
            {alert.acknowledgedBy ? (
              <>Đang xử lý: <b className="ok-text">{alert.acknowledgedBy}</b></>
            ) : (
              <>Phụ trách ca: <b className="dark">{assignedLabel}</b></>
            )}
          </small>
        </div>
      </div>

      <div className="detail-grid">
        <div className="stack">
          <section className="card">
            <div className="card-head">
              <h2><Icon name="videocam" size={20} />Video sự cố</h2>
              <Badge tone="teal">
                {alert.cameraInfo?.camId || elder?.cam || 'CAM'} · {alert.cameraInfo?.room || elder?.room || 'Phòng khách'}
              </Badge>
            </div>
            {(() => {
              const activeClip =
                incidentVideos.length > 0
                  ? incidentVideos[Math.min(activeVideoIdx, incidentVideos.length - 1)]
                  : null;
              return (
                <>
                  <div className="detail-cam">
                    {activeClip ? (
                      <video
                        key={activeClip.url}
                        src={activeClip.url}
                        poster={camImageSrc || undefined}
                        controls
                        autoPlay
                        muted
                        playsInline
                        loop={incidentVideos.length === 1}
                        onEnded={() => {
                          if (incidentVideos.length > 1) {
                            setActiveVideoIdx((i) => (i + 1) % incidentVideos.length);
                          }
                        }}
                      />
                    ) : (
                      <img
                        src={camImageSrc || cameraImg}
                        alt="Video sự cố"
                      />
                    )}
                    <span className="cam-id">
                      {alert.cameraInfo?.camId || elder?.cam || 'CAM'} ·{' '}
                      {activeClip ? 'VIDEO SỰ CỐ' : camImageMode === 'snapshot' ? 'ẢNH CHỤP SỰ CỐ' : 'CAMERA'}
                    </span>
                    <span className="cam-time">{formatTimeHHMM(alert.lastTriggeredAt)}</span>
                    {!activeClip && (
                      <span className="cam-caption">
                        {alert.cameraInfo?.room || elder?.room || 'Khu vực giám sát'} ·{' '}
                        {camImageMode === 'snapshot'
                          ? `Chụp từ video lúc ${formatTimeHHMM(alert.lastTriggeredAt)}`
                          : `Cập nhật lúc ${formatTimeHHMM(alert.lastTriggeredAt)}`}
                      </span>
                    )}
                  </div>
                  {activeClip && (
                    <div
                      className="row between wrap"
                      style={{ marginTop: 8, fontSize: 12.5, color: 'var(--muted)' }}
                    >
                      <span>
                        Đang phát đoạn {activeVideoIdx + 1}/{incidentVideos.length} ·{' '}
                        {activeClip.meta?.triggerType === 'ALERT' ? 'Khoảnh khắc cảnh báo' : 'Trước khi xảy ra sự cố'}
                      </span>
                      {incidentVideos.length > 1 && (
                        <div className="row tight">
                          {incidentVideos.map((clip, idx) => (
                            <button
                              key={clip.url}
                              type="button"
                              className={idx === activeVideoIdx ? 'btn tint' : 'btn outline'}
                              style={{ padding: '2px 8px', fontSize: 11.5 }}
                              onClick={() => setActiveVideoIdx(idx)}
                            >
                              {idx === 0 ? 'Trước sự cố' : 'Lúc phát hiện'} ({clip.meta?.durationSeconds || 0}s)
                            </button>
                          ))}
                        </div>
                      )}
                    </div>
                  )}
                </>
              );
            })()}
          </section>

          <section className="card">
            <div className="card-head">
              <h2><Icon name="monitor_heart" size={20} />Chỉ số Sinh tồn Đồng hồ mới nhất</h2>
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
        </div>
      </div>

      {/* Hàng ngang 3 bước thao tác xử lý sự cố: 1. Điều phối 115 · 2. Xác minh Đồng hồ · 3. Kết luận & Đóng */}
      <div className="alert-actions-row">
        {/* BƯỚC 1: Điều phối cấp cứu 115 & Thông báo người giám hộ */}
        <section className="card alert-action-card">
            <div className="card-head" style={{ marginBottom: 6 }}>
              <h2><Icon name="e911_emergency" size={20} />1. Điều phối Cấp cứu 115</h2>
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
                  className="big block alert-action-submit"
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

          {/* BƯỚC 2: Xác minh 1 lần qua Đồng hồ */}
          <section className="card alert-action-card">
            <div className="card-head" style={{ marginBottom: 6 }}>
              <h2><Icon name="record_voice_over" size={20} />2. Xác minh 1 lần qua Đồng hồ</h2>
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
                  className="big block alert-action-submit"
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

                {/* Nói trực tiếp bằng giọng thật tới Đồng hồ sau khi gửi xác minh (đặc biệt khi phản hồi nguy cấp) */}
                {!isClosed && !lockedByOther && (
                  <div
                    className={`voice-inline-card ${
                      verification.verificationStatus === 'REPLIED_NEED_HELP' ||
                      verification.verificationStatus === 'NO_REPLY'
                        ? 'urgent'
                        : ''
                    }`}
                  >
                    <div className="row between">
                      <b style={{ fontSize: 13 }}>
                        {verification.verificationStatus === 'REPLIED_NEED_HELP' ||
                        verification.verificationStatus === 'NO_REPLY'
                          ? 'Phản hồi nguy cấp — Nói trực tiếp tới Đồng hồ'
                          : 'Kênh thoại trực tiếp tới Đồng hồ'}
                      </b>
                      {voiceSession && ['REQUESTED', 'CONNECTED'].includes(voiceSession.sessionStatus) && (
                        <Button variant="outline" icon="close" onClick={handleEndDirectVoice} disabled={voiceSending}>
                          Đóng kênh
                        </Button>
                      )}
                    </div>

                    <Button
                      variant={
                        voiceRecording ||
                        verification.verificationStatus === 'REPLIED_NEED_HELP' ||
                        verification.verificationStatus === 'NO_REPLY'
                          ? 'danger'
                          : 'primary'
                      }
                      icon={voiceRecording ? 'stop_circle' : 'mic'}
                      className="big block"
                      disabled={voiceSending}
                      onClick={handleToggleDirectVoice}
                    >
                      {voiceSending ? (
                        'Đang gửi lời thoại tới Đồng hồ...'
                      ) : voiceRecording ? (
                        <>
                          <span className="voice-rec-dot" />
                          Dừng &amp; Gửi tới Đồng hồ ({voiceSeconds}s)
                        </>
                      ) : (
                        'Bấm để Nói trực tiếp tới Đồng hồ'
                      )}
                    </Button>

                    {voiceRecording && (
                      <div className="stack" style={{ gap: 5 }}>
                        <small className="danger-text">
                          <b>Phụ đề:</b> {voiceSubtitle || 'Đang lắng nghe giọng nói tiếng Việt...'}
                        </small>
                      </div>
                    )}

                    <div className="voice-input-row">
                      <input
                        className="voice-text-input"
                        value={voiceTextInput}
                        disabled={voiceRecording || voiceSending}
                        onChange={(e) => setVoiceTextInput(e.target.value)}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter' && !e.shiftKey) {
                            e.preventDefault();
                            sendDirectVoiceText(voiceTextInput);
                          }
                        }}
                        placeholder="Hoặc nhập câu nhắn để Đồng hồ đọc thành tiếng..."
                      />
                      <Button
                        variant="tint"
                        icon="send"
                        disabled={voiceRecording || voiceSending || !voiceTextInput.trim()}
                        onClick={() => sendDirectVoiceText(voiceTextInput)}
                      >
                        Gửi
                      </Button>
                    </div>

                    {voiceSession?.messages?.filter((m) => m.senderRole !== 'SYSTEM').length > 0 && (
                      <div className="voice-mini-feed">
                        {voiceSession.messages
                          .filter((m) => m.senderRole !== 'SYSTEM')
                          .slice(-4)
                          .map((m) => (
                            <div
                              key={m.id}
                              className={`voice-mini-item ${m.senderRole === 'STAFF' ? 'staff' : 'elder'}`}
                            >
                              <span>
                                <b>{m.senderRole === 'STAFF' ? 'Staff' : 'Bác'}:</b> {m.messageText}
                              </span>
                            </div>
                          ))}
                      </div>
                    )}
                  </div>
                )}
              </div>
            )}
          </section>

          {/* BƯỚC 3: Kết luận & Đóng sự cố (An toàn / Trường hợp nguy hiểm / Báo động giả) */}
          <section className="card alert-action-card">
            <div className="card-head" style={{ marginBottom: 4 }}>
              <h2><Icon name="fact_check" size={20} />3. Kết luận & Đóng sự cố</h2>
              <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
            </div>

            {alert.status === 'NEW' && (
              <Button variant="primary" icon="how_to_reg" className="big block" disabled={acking} onClick={handleAck}>
                {acking ? 'Đang tiếp nhận...' : 'Tiếp nhận & Khóa xử lý'}
              </Button>
            )}

            {!isClosed ? (
              <>
                <div className="form" style={{ gap: 12 }}>
                  <div style={{ display: 'grid', gap: 6 }}>
                    <span style={{ fontSize: 12.5, fontWeight: 700, color: 'var(--text)' }}>
                      Phân loại kết luận sự cố *
                    </span>
                    <div className="conclusion-group" role="radiogroup" aria-label="Phân loại kết luận sự cố">
                      {CONCLUSION_OPTIONS.map((opt) => {
                        const active = conclusionType === opt.value;
                        return (
                          <button
                            key={opt.value}
                            type="button"
                            role="radio"
                            aria-checked={active}
                            className={`conclusion-option ${opt.cls}${active ? ' active' : ''}`}
                            disabled={lockedByOther || resolving}
                            onClick={() => {
                              setConclusionType(opt.value);
                              conclusionTouchedRef.current = true;
                              setErrMsg('');
                            }}
                          >
                            <span className="conclusion-option-icon">
                              <Icon name={opt.icon} size={19} />
                            </span>
                            <span className="conclusion-option-body">
                              <b>{opt.title}</b>
                              <small>{opt.desc}</small>
                            </span>
                            <span className="conclusion-option-check">
                              {active && <Icon name="check" size={12} />}
                            </span>
                          </button>
                        );
                      })}
                    </div>
                  </div>

                  {conclusionType === 'DANGEROUS' && (
                    <div className="conclusion-panel danger">
                      <label>
                        Hướng xử lý trường hợp nguy hiểm *
                        <select
                          value={dangerousAction}
                          onChange={(e) => setDangerousAction(e.target.value)}
                          disabled={lockedByOther || resolving}
                        >
                          {DANGEROUS_OUTCOME_OPTIONS.map((opt) => (
                            <option key={opt.value} value={opt.value}>{opt.label}</option>
                          ))}
                        </select>
                      </label>
                      <label className="conclusion-check">
                        <input
                          type="checkbox"
                          checked={familyContactedOnClose}
                          onChange={(e) => setFamilyContactedOnClose(e.target.checked)}
                          disabled={lockedByOther || resolving}
                        />
                        <span>Đã gọi điện / thông báo trực tiếp cho Người giám hộ</span>
                      </label>
                    </div>
                  )}

                  {conclusionType === 'FALSE_ALARM' && (
                    <div className="conclusion-panel">
                      <label>
                        Lý do báo động giả *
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
                    </div>
                  )}

                  <label className="conclusion-check">
                    <input
                      type="checkbox"
                      checked={remeasureRequested}
                      onChange={(e) => setRemeasureRequested(e.target.checked)}
                      disabled={lockedByOther || resolving}
                    />
                    <span>Yêu cầu kiểm tra / đo lại chỉ số thiết bị sau sự cố</span>
                  </label>

                  <label>
                    {conclusionType === 'DANGEROUS'
                      ? 'Biên bản xử lý & tình trạng nguy hiểm *'
                      : 'Ghi chú kết quả xử lý chi tiết'}
                    <textarea
                      className="conclusion-textarea"
                      rows={3}
                      placeholder={
                        conclusionType === 'DANGEROUS'
                          ? 'Mô tả triệu chứng, biện pháp sơ cứu/115 và tình trạng hiện tại của bác...'
                          : conclusionType === 'FALSE_ALARM'
                            ? 'VD: Bác bấm nhầm nút SOS, đã xác minh bác khỏe mạnh...'
                            : 'VD: Đã liên hệ đồng hồ & xác nhận bác tỉnh táo, sinh tồn ổn định...'
                      }
                      value={note}
                      onChange={(e) => setNote(e.target.value)}
                      disabled={lockedByOther || resolving}
                    />
                    <div className="quick-note-chips">
                      {(QUICK_CONCLUSION_NOTES[conclusionType] || []).map((preset) => (
                        <button
                          key={preset}
                          type="button"
                          className="quick-note-chip"
                          disabled={lockedByOther || resolving}
                          onClick={() => setNote(preset)}
                        >
                          + {preset.length > 42 ? `${preset.slice(0, 42)}…` : preset}
                        </button>
                      ))}
                    </div>
                  </label>
                </div>

                <Button
                  variant={
                    conclusionType === 'DANGEROUS'
                      ? 'danger'
                      : conclusionType === 'FALSE_ALARM'
                        ? 'outline'
                        : 'primary'
                  }
                  icon={
                    conclusionType === 'DANGEROUS'
                      ? 'gpp_maybe'
                      : conclusionType === 'FALSE_ALARM'
                        ? 'flag'
                        : 'check_circle'
                  }
                  className="lg block alert-action-submit"
                  disabled={lockedByOther || resolving}
                  onClick={handleResolve}
                >
                  {resolving
                    ? 'Đang lưu kết luận...'
                    : conclusionType === 'DANGEROUS'
                      ? 'Xác nhận Nguy hiểm & Đóng sự cố'
                      : conclusionType === 'FALSE_ALARM'
                        ? 'Đánh dấu Báo động giả & Đóng'
                        : 'Xác nhận An toàn & Đóng sự cố'}
                </Button>
              </>
            ) : (
              <div className={alert.status === 'DANGEROUS_RESOLVED' ? 'alert-banner danger' : 'info-box'}>
                <span>
                  Sự cố đã được đóng với kết luận <b>{stMeta.label}</b>. Toàn bộ nhật ký xác minh, điều phối và kết luận đã được đồng bộ tới Người giám hộ.
                </span>
              </div>
            )}
          </section>
      </div>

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
    </>
  );
}
