import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Tabs } from '../components/ui.jsx';
import { carenestApi, getStoredSession } from '../data/api.js';
import { getAuthToken } from '../services/apiClient.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import {
  createPoseFallTracker,
  drawPoseSkeleton,
  getPoseLandmarker,
} from '../services/poseAiService.js';
import { useStore } from '../store.jsx';

const CAM_SOURCE_STORAGE_PREFIX = 'carenest.camWall.source.';
const RECORD_SEGMENT_MS = 15000;

function pickRecorderMimeType() {
  if (typeof MediaRecorder === 'undefined') return '';
  const candidates = ['video/webm;codecs=vp8', 'video/webm', 'video/mp4'];
  return candidates.find((m) => MediaRecorder.isTypeSupported(m)) || '';
}

function formatRecordingTime(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    day: '2-digit',
    month: '2-digit',
  });
}

function CameraTile({
  tile,
  videoDevices,
  openAlert,
  onTriggerAnomaly,
  onRefreshDevices,
  onInspectElder,
}) {
  const usableDevices = useMemo(
    () => videoDevices.filter((d) => !/obs|droidcam/i.test(d.label || '')),
    [videoDevices]
  );

  const defaultWebcamId = useMemo(
    () => (usableDevices.length > 0 ? usableDevices[0].deviceId : ''),
    [usableDevices]
  );

  const storageKey = `${CAM_SOURCE_STORAGE_PREFIX}${tile.serialNumber || tile.key}`;
  const [selectedDeviceId, setSelectedDeviceId] = useState(() => {
    try {
      return localStorage.getItem(storageKey) || '';
    } catch {
      return '';
    }
  });
  const [streamError, setStreamError] = useState('');
  const [sending, setSending] = useState(false);
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [isRecording, setIsRecording] = useState(false);
  const [recordings, setRecordings] = useState([]);
  const [playbackOpen, setPlaybackOpen] = useState(false);
  const [loadingRecordings, setLoadingRecordings] = useState(false);
  const [selectedRecording, setSelectedRecording] = useState(null);
  const [selectedDate, setSelectedDate] = useState(() => {
    const d = new Date();
    const pad = (n) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  });
  const [playbackUrl, setPlaybackUrl] = useState('');
  const [playbackError, setPlaybackError] = useState('');
  const [currentDaySec, setCurrentDaySec] = useState(0);
  const [noDataGap, setNoDataGap] = useState(false);
  const [isPlayingRec, setIsPlayingRec] = useState(true);
  const aiStorageKey = `carenest.camWall.aiEnabled.${tile.serialNumber || tile.key}`;
  const [aiEnabled, setAiEnabled] = useState(() => {
    try {
      const saved = localStorage.getItem(aiStorageKey);
      return saved === null ? true : saved === 'true';
    } catch {
      return true;
    }
  });
  const [aiStatusText, setAiStatusText] = useState('Cam AI sẵn sàng');

  const frameRef = useRef(null);
  const videoRef = useRef(null);
  const refreshDevicesRef = useRef(onRefreshDevices);
  const hasUnlabeledDeviceRef = useRef(false);
  const overlayCanvasRef = useRef(null);
  const playbackVideoRef = useRef(null);
  const pendingSeekRef = useRef(null);
  const triggerNextClipRef = useRef('AUTO');
  const flushRecorderRef = useRef(null);
  const clipUrlCacheRef = useRef({});
  const selectedRecordingRef = useRef(null);
  const timelineClipsRef = useRef([]);
  const aiEnabledRef = useRef(true);
  const lastAiAlertAtRef = useRef(0);
  const onTriggerAnomalyRef = useRef(onTriggerAnomaly);
  const tileRef = useRef(tile);
  const lastGeminiCallAtRef = useRef(0);
  const geminiEnabledRef = useRef(false);
  const openAlertRef = useRef(openAlert);

  useEffect(() => {
    openAlertRef.current = openAlert;
  }, [openAlert]);

  useEffect(() => {
    refreshDevicesRef.current = onRefreshDevices;
    hasUnlabeledDeviceRef.current = usableDevices.some((d) => !d.label);
    onTriggerAnomalyRef.current = onTriggerAnomaly;
    tileRef.current = tile;
  }, [onRefreshDevices, usableDevices, onTriggerAnomaly, tile]);

  useEffect(() => {
    aiEnabledRef.current = aiEnabled;
    try {
      localStorage.setItem(aiStorageKey, String(aiEnabled));
    } catch {
      // Ignore storage errors
    }
  }, [aiEnabled, aiStorageKey]);

  useEffect(() => {
    const onFsChange = () => {
      setIsFullscreen(document.fullscreenElement === frameRef.current);
    };
    document.addEventListener('fullscreenchange', onFsChange);
    return () => document.removeEventListener('fullscreenchange', onFsChange);
  }, []);

  const toggleFullscreen = useCallback(async () => {
    const el = frameRef.current;
    if (!el) return;
    try {
      if (document.fullscreenElement === el) {
        await document.exitFullscreen();
      } else {
        await el.requestFullscreen();
      }
    } catch {
      // Ignore browser fullscreen errors
    }
  }, []);
  const activeDeviceId = useMemo(() => {
    if (selectedDeviceId && usableDevices.some((d) => d.deviceId === selectedDeviceId)) {
      return selectedDeviceId;
    }
    return defaultWebcamId;
  }, [selectedDeviceId, usableDevices, defaultWebcamId]);

  const handleSelectDevice = (value) => {
    setSelectedDeviceId(value);
    try {
      localStorage.setItem(storageKey, value);
    } catch {
      // Ignore storage errors
    }
  };

  const dateBounds = useMemo(() => {
    const pad = (n) => String(n).padStart(2, '0');
    const fmt = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
    const maxD = new Date();
    const minD = new Date();
    minD.setDate(maxD.getDate() - 30);
    return { min: fmt(minD), max: fmt(maxD) };
  }, []);

  const timeline = useMemo(() => {
    const [yy, mm, dd] = selectedDate.split('-').map(Number);
    const sameDay = recordings.filter((rec) => {
      const d = new Date(rec.recordedAt);
      return d.getFullYear() === yy && d.getMonth() + 1 === mm && d.getDate() === dd;
    });
    const ordered = [...sameDay].sort(
      (a, b) => new Date(a.recordedAt).getTime() - new Date(b.recordedAt).getTime()
    );
    const dayStartMs = new Date(`${selectedDate}T00:00:00`).getTime();
    let cursor = 0;
    const clips = [];
    for (const rec of ordered) {
      const dur = Math.max(1, Number(rec.durationSeconds) || 15);
      const endMs = new Date(rec.recordedAt).getTime();
      const startMs = endMs - dur * 1000;
      const dayStartSec = Math.max(0, Math.min(86400, (startMs - dayStartMs) / 1000));
      const dayEndSec = Math.max(dayStartSec + 1, Math.min(86400, (endMs - dayStartMs) / 1000));
      clips.push({
        ...rec,
        startOffset: cursor,
        duration: dur,
        startMs,
        endMs,
        dayStartSec,
        dayEndSec,
      });
      cursor += dur;
    }
    return {
      clips,
      totalSeconds: cursor,
      firstStartMs: clips[0]?.startMs || null,
      lastEndMs: clips[clips.length - 1]?.endMs || null,
    };
  }, [recordings, selectedDate]);

  const currentClockText = useMemo(() => {
    const total = Math.max(0, Math.min(86399, Math.round(currentDaySec)));
    const hh = String(Math.floor(total / 3600)).padStart(2, '0');
    const mm = String(Math.floor((total % 3600) / 60)).padStart(2, '0');
    const ss = String(total % 60).padStart(2, '0');
    const [, m, d] = selectedDate.split('-');
    return `${hh}:${mm}:${ss} · ${d}-${m}`;
  }, [currentDaySec, selectedDate]);

  useEffect(() => {
    selectedRecordingRef.current = selectedRecording;
  }, [selectedRecording]);

  useEffect(() => {
    timelineClipsRef.current = timeline.clips;
  }, [timeline.clips]);

  const activeClip = useMemo(() => {
    if (!timeline.clips.length) return null;
    if (selectedRecording) {
      const found = timeline.clips.find((c) => c.id === selectedRecording.id);
      if (found) return found;
    }
    return timeline.clips[timeline.clips.length - 1];
  }, [timeline.clips, selectedRecording]);

  const loadRecordings = useCallback(async (targetDate = selectedDate) => {
    if (!tile.serialNumber) return;
    const token = getStoredSession()?.token || getAuthToken();
    if (!token) return;
    setLoadingRecordings(true);
    try {
      const res = await fetch(
        `/api/v1/camera-streams/${encodeURIComponent(tile.serialNumber)}/recordings?date=${encodeURIComponent(targetDate)}&limit=500`,
        { headers: { Authorization: `Bearer ${token}` } }
      );
      if (res.ok) {
        const json = await res.json();
        const rawItems = Array.isArray(json?.data) ? json.data : [];
        const [yy, mm, dd] = targetDate.split('-').map(Number);
        const items = rawItems.filter((rec) => {
          const d = new Date(rec.recordedAt);
          return d.getFullYear() === yy && d.getMonth() + 1 === mm && d.getDate() === dd;
        });
        setRecordings(items);
        if (items.length > 0) {
          const stillExists = selectedRecordingRef.current && items.some((it) => it.id === selectedRecordingRef.current.id);
          if (!stillExists) {
            const firstClip = items[0];
            selectedRecordingRef.current = firstClip;
            setSelectedRecording(firstClip);
            const dayStartMs = new Date(`${targetDate}T00:00:00`).getTime();
            const dur = Math.max(1, Number(firstClip.durationSeconds) || 15);
            const startMs = new Date(firstClip.recordedAt).getTime() - dur * 1000;
            setCurrentDaySec(Math.max(0, Math.min(86400, (startMs - dayStartMs) / 1000)));
            setNoDataGap(false);
          }
        } else {
          selectedRecordingRef.current = null;
          setSelectedRecording(null);
          setPlaybackUrl('');
          setCurrentDaySec(0);
          setNoDataGap(true);
        }
      }
    } catch {
      // Bỏ qua lỗi tạm thời khi tải danh sách bản ghi
    } finally {
      setLoadingRecordings(false);
    }
  }, [tile.serialNumber, selectedDate]);

  const loadRecordingsRef = useRef(loadRecordings);

  useEffect(() => {
    loadRecordingsRef.current = loadRecordings;
  }, [loadRecordings]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      loadRecordings(selectedDate);
    }, 0);
    return () => window.clearTimeout(timer);
  }, [tile.serialNumber, selectedDate, loadRecordings]);

  const selectedRecordingId = selectedRecording?.id ?? null;

  useEffect(() => {
    if (!playbackOpen) {
      Object.values(clipUrlCacheRef.current).forEach((u) => URL.revokeObjectURL(u));
      clipUrlCacheRef.current = {};
      return undefined;
    }
    if (!selectedRecordingId || !tile.serialNumber) return undefined;
    let cancelled = false;
    const token = getStoredSession()?.token || getAuthToken();
    if (!token) return undefined;

    const fetchClipUrl = async (recId) => {
      if (clipUrlCacheRef.current[recId]) {
        return clipUrlCacheRef.current[recId];
      }
      const res = await fetch(
        `/api/v1/camera-streams/${encodeURIComponent(tile.serialNumber)}/recordings/${encodeURIComponent(recId)}/video`,
        { headers: { Authorization: `Bearer ${token}` } }
      );
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      clipUrlCacheRef.current[recId] = url;
      return url;
    };

    (async () => {
      try {
        setPlaybackError('');
        const url = await fetchClipUrl(selectedRecordingId);
        if (cancelled) return;
        setPlaybackUrl(url);

        // Preload clip kế tiếp để nối mạch 0ms không khựng
        const clips = timelineClipsRef.current;
        const idx = clips.findIndex((c) => c.id === selectedRecordingId);
        if (idx >= 0 && idx + 1 < clips.length) {
          fetchClipUrl(clips[idx + 1].id).catch(() => {});
        }
      } catch (err) {
        if (!cancelled) {
          setPlaybackError(`Không phát được video (${err.message})`);
        }
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [playbackOpen, selectedRecordingId, tile.serialNumber]);

  const isAvailableOnWeb = tile.status === 'ONLINE' && tile.sendToWebEnabled !== false;
  const recordingActive = isAvailableOnWeb && isRecording;

  useEffect(() => {
    if (!isAvailableOnWeb) {
      if (videoRef.current?.srcObject) {
        videoRef.current.srcObject.getTracks().forEach((t) => t.stop());
        videoRef.current.srcObject = null;
      }
      return undefined;
    }

    let cancelled = false;
    let activeStream = null;
    let snapshotTimer = null;
    let segmentTimer = null;
    let activeRecorder = null;

    const canvas = document.createElement('canvas');
    canvas.width = 480;
    canvas.height = 270;
    const ctx = canvas.getContext('2d', { willReadFrequently: true });

    const uploadRecordedBlob = async (blob, durationSec, triggerType) => {
      const token = getStoredSession()?.token || getAuthToken();
      if (!blob || blob.size === 0 || !tile.serialNumber || !token) return;
      try {
        const res = await fetch(
          `/api/v1/camera-streams/${encodeURIComponent(tile.serialNumber)}/recordings?durationSeconds=${durationSec}&triggerType=${encodeURIComponent(triggerType)}`,
          {
            method: 'POST',
            headers: {
              'Content-Type': blob.type || 'video/webm',
              Authorization: `Bearer ${token}`,
            },
            body: blob,
          }
        );
        if (res.ok && !cancelled) {
          loadRecordingsRef.current?.();
        }
      } catch {
        // Bỏ qua lỗi mạng tạm thời khi upload clip tự động
      }
    };

    const startSegmentRecorder = (mediaStream) => {
      if (cancelled || !mediaStream || typeof MediaRecorder === 'undefined') return;
      const mimeType = pickRecorderMimeType();
      let recorder;
      try {
        recorder = mimeType
          ? new MediaRecorder(mediaStream, { mimeType, videoBitsPerSecond: 350000 })
          : new MediaRecorder(mediaStream);
      } catch {
        return;
      }
      activeRecorder = recorder;
      const chunks = [];
      const startedAt = Date.now();
      recorder.ondataavailable = (e) => {
        if (e.data && e.data.size > 0) chunks.push(e.data);
      };
      recorder.onstop = () => {
        const elapsedSec = Math.max(1, Math.round((Date.now() - startedAt) / 1000));
        const clipTrigger = triggerNextClipRef.current || 'AUTO';
        triggerNextClipRef.current = 'AUTO';
        if (chunks.length > 0) {
          const blob = new Blob(chunks, { type: recorder.mimeType || mimeType || 'video/webm' });
          uploadRecordedBlob(blob, elapsedSec, clipTrigger);
        }
        if (!cancelled) {
          startSegmentRecorder(mediaStream);
        }
      };
      flushRecorderRef.current = () => {
        if (recorder.state === 'recording') {
          window.clearTimeout(segmentTimer);
          recorder.stop();
        }
      };
      recorder.start(1000);
      setIsRecording(true);
      segmentTimer = window.setTimeout(() => {
        if (!cancelled && recorder.state === 'recording') {
          recorder.stop();
        }
      }, RECORD_SEGMENT_MS);
    };

    let frameInFlight = false;
    let tickWorker = null;
    let workerUrl = '';

    const pushCurrentFrame = async () => {
      if (cancelled || frameInFlight) return;
      frameInFlight = true;
      try {
        const sourceEl = videoRef.current;
        const ready = Boolean(sourceEl && sourceEl.readyState >= 2);
        const token = getStoredSession()?.token || getAuthToken();
        if (ready && ctx && tile.serialNumber && token) {
          ctx.drawImage(sourceEl, 0, 0, canvas.width, canvas.height);
          const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.62));
          if (blob && !cancelled) {
            await fetch(`/api/v1/camera-streams/${encodeURIComponent(tile.serialNumber)}/frame`, {
              method: 'POST',
              headers: {
                'Content-Type': 'image/jpeg',
                Authorization: `Bearer ${token}`,
              },
              body: blob,
            });
          }
        }
      } catch {
        // Bỏ qua lỗi tạm thời khi đang đồng bộ frame sang mobile
      } finally {
        frameInFlight = false;
      }
    };

    const startBackgroundTicker = () => {
      try {
        const workerBlob = new Blob(
          ['setInterval(() => postMessage(0), 75);'],
          { type: 'application/javascript' }
        );
        workerUrl = URL.createObjectURL(workerBlob);
        tickWorker = new Worker(workerUrl);
        tickWorker.onmessage = () => {
          pushCurrentFrame();
        };
      } catch {
        // Fallback nếu môi trường không hỗ trợ Web Worker
        const loop = async () => {
          await pushCurrentFrame();
          if (!cancelled) snapshotTimer = window.setTimeout(loop, 75);
        };
        snapshotTimer = window.setTimeout(loop, 120);
      }
    };

    async function startWebcam() {
      setStreamError('');
      try {
        const constraints = {
          video: activeDeviceId ? { deviceId: { exact: activeDeviceId } } : true,
          audio: false,
        };
        activeStream = await navigator.mediaDevices.getUserMedia(constraints);
        if (cancelled) {
          activeStream.getTracks().forEach((t) => t.stop());
          return;
        }
        if (videoRef.current) {
          videoRef.current.srcObject = activeStream;
          videoRef.current.play().catch(() => {});
        }
        if (hasUnlabeledDeviceRef.current) {
          refreshDevicesRef.current?.();
        }
        startBackgroundTicker();
        startSegmentRecorder(activeStream);
      } catch (err) {
        if (!cancelled) {
          setStreamError(`Không mở được Webcam (${err.message}). Hãy kiểm tra kết nối camera hoặc quyền trình duyệt.`);
        }
      }
    }

    startWebcam();
    return () => {
      cancelled = true;
      setIsRecording(false);
      flushRecorderRef.current = null;
      if (tickWorker) {
        tickWorker.terminate();
      }
      if (workerUrl) {
        URL.revokeObjectURL(workerUrl);
      }
      if (snapshotTimer) {
        window.clearTimeout(snapshotTimer);
      }
      if (segmentTimer) {
        window.clearTimeout(segmentTimer);
      }
      if (activeRecorder && activeRecorder.state === 'recording') {
        try {
          activeRecorder.stop();
        } catch {
          // Bỏ qua nếu recorder đã dừng
        }
      }
      if (activeStream) {
        activeStream.getTracks().forEach((t) => t.stop());
      }
    };
  }, [isAvailableOnWeb, activeDeviceId, tile.serialNumber]);

  // MediaPipe Pose AI chạy liên tục real-time trên trình duyệt (0ms network, không bị giới hạn 429)
  useEffect(() => {
    const overlay = overlayCanvasRef.current;
    if (!isAvailableOnWeb || !aiEnabled) {
      if (overlay) {
        const oCtx = overlay.getContext('2d');
        oCtx?.clearRect(0, 0, overlay.width, overlay.height);
      }
      return undefined;
    }

    let cancelled = false;
    let poseTimer = null;
    const tracker = createPoseFallTracker();

    async function runPoseLoop() {
      setAiStatusText('Đang tải mô hình MediaPipe Pose AI...');
      let landmarker;
      try {
        landmarker = await getPoseLandmarker();
      } catch (err) {
        if (!cancelled) {
          setAiStatusText(`Không tải được Pose AI (${err.message})`);
        }
        return;
      }
      if (cancelled) return;
      setAiStatusText('MediaPipe Pose AI: Đang giám sát liên tục');

      const tick = () => {
        if (cancelled) return;
        const vid = videoRef.current;
        const canvas = overlayCanvasRef.current;
        if (vid && canvas && vid.readyState >= 2 && vid.videoWidth > 0 && vid.videoHeight > 0) {
          if (canvas.width !== vid.videoWidth || canvas.height !== vid.videoHeight) {
            canvas.width = vid.videoWidth;
            canvas.height = vid.videoHeight;
          }
          try {
            const result = landmarker.detectForVideo(vid, performance.now());
            const landmarks = result?.landmarks?.[0] || null;
            const analysis = tracker.update(landmarks, Date.now());
            const confirmedAlert = analysis.detected;
            drawPoseSkeleton(canvas, landmarks, confirmedAlert, analysis.pending);

            if (confirmedAlert) {
              if (openAlertRef.current) {
                setAiStatusText('Đang chờ xử lý cảnh báo hiện tại...');
              } else {
                setAiStatusText(analysis.reason);
              }
              if (!openAlertRef.current && Date.now() - lastAiAlertAtRef.current > 20000) {
                lastAiAlertAtRef.current = Date.now();
                const snapCanvas = document.createElement('canvas');
                snapCanvas.width = 640;
                snapCanvas.height = 360;
                snapCanvas.getContext('2d')?.drawImage(vid, 0, 0, 640, 360);
                snapCanvas.toBlob(async (snapBlob) => {
                  let finalReason = analysis.reason;
                  let blockedByGemini = false;
                  const token = getStoredSession()?.token || getAuthToken();
                  if (snapBlob && token && tile.serialNumber) {
                    try {
                      const aiRes = await fetch(
                        `/api/v1/camera-streams/${encodeURIComponent(tile.serialNumber)}/ai-analyze`,
                        {
                          method: 'POST',
                          headers: {
                            'Content-Type': 'image/jpeg',
                            Authorization: `Bearer ${token}`,
                          },
                          body: snapBlob,
                        }
                      );
                      if (aiRes.ok) {
                        const aiJson = await aiRes.json();
                        const r = aiJson?.data;
                        const reasonText = String(r?.reason || '');
                        const reasonLower = reasonText.toLowerCase();
                        const geminiTransientError =
                          reasonText.includes('429') ||
                          reasonText.includes('503') ||
                          reasonLower.includes('tạm bận') ||
                          reasonLower.includes('không phân tích được');
                        const geminiValid = r?.geminiEnabled && !geminiTransientError;
                        if (geminiValid) {
                          if (r.emergency === false && (Number(r.confidence) || 0) >= 55) {
                            blockedByGemini = true;
                            tracker.reset();
                            if (!cancelled) {
                              setAiStatusText(
                                `Gemini AI xác nhận an toàn: ${r.reason || 'Sinh hoạt bình thường'}`
                              );
                            }
                          } else if (reasonText) {
                            finalReason = `${analysis.reason} · Gemini AI: ${reasonText}`;
                            if (!cancelled) setAiStatusText(finalReason);
                          }
                        }
                      }
                    } catch {
                      // Fallback dùng kết quả MediaPipe + vận tốc khi Gemini bận
                    }
                  }
                  if (!cancelled && !blockedByGemini) {
                    triggerNextClipRef.current = 'ALERT';
                    flushRecorderRef.current?.();
                    onTriggerAnomalyRef.current?.(tileRef.current, {
                      isSimulated: false,
                      reason: finalReason,
                      snapBlob,
                    });
                  }
                }, 'image/jpeg', 0.78);
              }
            } else if (analysis.pending) {
              setAiStatusText(analysis.reason);
            } else if (landmarks) {
              setAiStatusText(
                analysis.posture === 'SQUAT'
                  ? 'MediaPipe Pose AI: Đang ngồi xổm (Bình thường)'
                  : 'MediaPipe Pose AI: Tư thế bình thường'
              );
            } else {
              setAiStatusText('MediaPipe Pose AI: Đang tìm người trong khung hình...');
            }
          } catch {
            // Bỏ qua lỗi frame tạm thời
          }
        }
        if (!cancelled) {
          poseTimer = window.setTimeout(tick, 100);
        }
      };

      tick();
    }

    runPoseLoop();
    return () => {
      cancelled = true;
      if (poseTimer) window.clearTimeout(poseTimer);
      if (overlay) {
        const oCtx = overlay.getContext('2d');
        oCtx?.clearRect(0, 0, overlay.width, overlay.height);
      }
    };
  }, [isAvailableOnWeb, aiEnabled, tile.serialNumber]);

  const handleTrigger = async () => {
    if (sending) return;
    setSending(true);
    try {
      let snapBlob = null;
      const vid = videoRef.current;
      if (vid && vid.readyState >= 2 && vid.videoWidth > 0 && vid.videoHeight > 0) {
        const c = document.createElement('canvas');
        c.width = 640;
        c.height = 360;
        c.getContext('2d')?.drawImage(vid, 0, 0, 640, 360);
        snapBlob = await new Promise((resolve) => c.toBlob(resolve, 'image/jpeg', 0.78));
      }
      triggerNextClipRef.current = 'ALERT';
      flushRecorderRef.current?.();
      await onTriggerAnomaly(tile, {
        isSimulated: false,
        snapBlob,
      });
    } finally {
      setSending(false);
    }
  };

  const statusTone = tile.status === 'ONLINE' ? 'green' : tile.status === 'MAINTENANCE' ? 'orange' : 'red';
  const statusText = tile.status === 'ONLINE' ? 'ONLINE' : tile.status === 'MAINTENANCE' ? 'Bảo trì' : 'OFFLINE';

  return (
    <article className={`card cam-wall-tile ${openAlert ? 'alert-active' : ''}`}>
      <div className="row between wrap" style={{ gap: 8 }}>
        <div className="row" style={{ gap: 10 }}>
          <Avatar letter={tile.elderLetter} tone="teal" />
          <div>
            <b>{tile.elderName}</b>
            <small>{tile.serialNumber} · {tile.roomName}</small>
          </div>
        </div>
        <div className="row tight">
          <Button
            variant="outline"
            icon="person"
            onClick={() => onInspectElder?.(tile)}
          >
            Hồ sơ
          </Button>
          <Badge tone={statusTone}>{statusText}</Badge>
          {openAlert && <Badge tone="red">Cảnh báo khẩn cấp</Badge>}
        </div>
      </div>

      <div
        ref={frameRef}
        className="cam-wall-frame"
        style={{ position: 'relative' }}
        onDoubleClick={isAvailableOnWeb ? toggleFullscreen : undefined}
      >
        {!isAvailableOnWeb ? (
          <div className="cam-wall-locked">
            <Icon name={tile.status === 'MAINTENANCE' ? 'build' : 'videocam_off'} size={28} />
            <b>{tile.status === 'MAINTENANCE' ? 'Camera đang bảo trì' : 'Luồng Web đang tắt / Ngoại tuyến'}</b>
            <small>Trạng thái đồng bộ từ Quản lý thiết bị</small>
          </div>
        ) : (
          <>
            <video ref={videoRef} autoPlay playsInline muted className="cam-wall-media" />
            <canvas
              ref={overlayCanvasRef}
              style={{
                position: 'absolute',
                inset: 0,
                width: '100%',
                height: '100%',
                objectFit: 'cover',
                pointerEvents: 'none',
                zIndex: 2,
              }}
            />
            {streamError && <div className="cam-wall-overlay-err">{streamError}</div>}
          </>
        )}
        {isAvailableOnWeb && (
          <button
            type="button"
            title={isFullscreen ? 'Thu nhỏ' : 'Phóng to toàn màn hình'}
            aria-label={isFullscreen ? 'Thu nhỏ' : 'Phóng to toàn màn hình'}
            onClick={toggleFullscreen}
            style={{
              position: 'absolute',
              top: 10,
              right: 10,
              zIndex: 4,
              width: 34,
              height: 34,
              borderRadius: 10,
              border: '1px solid rgba(255,255,255,0.22)',
              background: 'rgba(0,0,0,0.55)',
              color: '#fff',
              display: 'inline-flex',
              alignItems: 'center',
              justifyContent: 'center',
              cursor: 'pointer',
            }}
          >
            <Icon name={isFullscreen ? 'fullscreen_exit' : 'fullscreen'} size={20} />
          </button>
        )}
      </div>

      <div className="row between wrap" style={{ gap: 8 }}>
        {isAvailableOnWeb ? (
          <select
            className="compact-select"
            value={activeDeviceId}
            onChange={(e) => handleSelectDevice(e.target.value)}
          >
            {usableDevices.length === 0 && (
              <option value="">Không tìm thấy Webcam</option>
            )}
            {usableDevices.map((d, idx) => (
              <option key={d.deviceId} value={d.deviceId}>
                {d.label || `Webcam ${idx + 1}`}
              </option>
            ))}
          </select>
        ) : (
          <small style={{ color: 'var(--text-muted)' }}>Lưu trữ tự động 30 ngày</small>
        )}
        <div className="row tight wrap">
          <Button
            variant="outline"
            icon="history"
            onClick={() => {
              flushRecorderRef.current?.();
              window.setTimeout(loadRecordings, 350);
              setPlaybackOpen(true);
            }}
          >
            Xem lại
          </Button>
          {isAvailableOnWeb && (
            <Button
              variant="danger-soft"
              icon="warning"
              disabled={sending}
              onClick={handleTrigger}
            >
              {sending ? 'Đang báo...' : 'Cảnh báo'}
            </Button>
          )}
        </div>
      </div>

      {isAvailableOnWeb && (
        <div className="row between wrap" style={{ gap: 8 }}>
          <small style={{ color: recordingActive ? '#0f766e' : 'var(--text-muted)', fontWeight: 600 }}>
            {recordingActive ? '● Đang tự động ghi hình' : 'Sẵn sàng ghi hình'}
            {aiEnabled ? ` · ${aiStatusText}` : ''}
          </small>
          <button
            type="button"
            onClick={() => setAiEnabled((v) => !v)}
            style={{
              border: `1px solid ${aiEnabled ? '#0f766e' : '#cbd5e1'}`,
              background: aiEnabled ? '#f0fdfa' : '#f8fafc',
              color: aiEnabled ? '#0f766e' : '#64748b',
              borderRadius: 99,
              padding: '3px 10px',
              fontSize: 12,
              fontWeight: 700,
              cursor: 'pointer',
            }}
          >
            {aiEnabled ? 'Cam AI: Đang bật' : 'Cam AI: Đang tắt'}
          </button>
        </div>
      )}

      {openAlert && (
        <Link
          to={`/staff/alerts/${openAlert.id}`}
          style={{
            marginTop: 4,
            padding: '10px 12px',
            borderRadius: 12,
            background: '#fef2f2',
            border: '1.5px solid #ef4444',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            gap: 8,
            textDecoration: 'none',
          }}
        >
          <div style={{ minWidth: 0 }}>
            <div style={{ color: '#b91c1c', fontWeight: 700, fontSize: 13 }}>
              {openAlert.sourceType === 'CAMERA_STROKE'
                ? 'Cam AI / Camera báo sự cố'
                : 'Đồng hồ cảnh báo vượt ngưỡng / SOS'}{' '}
              · {openAlert.status === 'ACKNOWLEDGED' ? 'Đang xử lý' : 'Chờ tiếp nhận'}
            </div>
            <small style={{ color: '#7f1d1d', display: 'block', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {openAlert.description || 'Bấm để mở màn hình xử lý sự cố ngay'}
            </small>
          </div>
          <span style={{ color: '#b91c1c', fontWeight: 700, fontSize: 12.5, whiteSpace: 'nowrap' }}>
            Xử lý sự cố →
          </span>
        </Link>
      )}

      {playbackOpen && (
        <div
          role="dialog"
          aria-modal="true"
          onClick={() => setPlaybackOpen(false)}
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(15, 23, 42, 0.65)',
            zIndex: 1000,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            padding: 20,
          }}
        >
          <div
            className="card"
            onClick={(e) => e.stopPropagation()}
            style={{ width: 'min(820px, 100%)', maxHeight: '90vh', overflow: 'auto', display: 'grid', gap: 14 }}
          >
            <div className="row between wrap" style={{ gap: 8 }}>
              <div>
                <b>Xem lại video tự động · {tile.elderName}</b>
                <div><small>{tile.serialNumber} · {tile.roomName} · Lưu trữ cuốn chiếu 30 ngày</small></div>
              </div>
              <div className="row tight" style={{ flexWrap: 'wrap' }}>
                <input
                  type="date"
                  aria-label="Chọn ngày xem lại"
                  value={selectedDate}
                  min={dateBounds.min}
                  max={dateBounds.max}
                  onChange={(e) => {
                    if (!e.target.value) return;
                    selectedRecordingRef.current = null;
                    setSelectedDate(e.target.value);
                  }}
                  style={{
                    height: 36,
                    padding: '0 10px',
                    borderRadius: 10,
                    border: '1px solid #cbd5e1',
                    fontSize: 13,
                    fontWeight: 600,
                    color: '#0f172a',
                    background: '#fff',
                  }}
                />
                <Button variant="outline" icon="close" onClick={() => setPlaybackOpen(false)}>
                  Đóng
                </Button>
              </div>
            </div>

            {playbackError && <small style={{ color: '#dc2626' }}>{playbackError}</small>}
            {!loadingRecordings || activeClip ? (
              <div style={{ display: 'grid', gap: 10 }}>
                {noDataGap || !playbackOpen || !playbackUrl || !activeClip ? (
                  <div
                    style={{
                      width: '100%',
                      height: 360,
                      borderRadius: 12,
                      background: '#000',
                      color: '#cbd5e1',
                      display: 'grid',
                      placeItems: 'center',
                      fontSize: 15,
                      fontWeight: 700,
                    }}
                  >
                    Không có dữ liệu
                  </div>
                ) : (
                  <video
                    ref={playbackVideoRef}
                    src={playbackUrl}
                    autoPlay
                    playsInline
                    onLoadedMetadata={(e) => {
                      const vid = e.currentTarget;
                      if (pendingSeekRef.current != null) {
                        vid.currentTime = Math.min(pendingSeekRef.current, Math.max(0, vid.duration - 0.2));
                        pendingSeekRef.current = null;
                      }
                      setIsPlayingRec(!vid.paused);
                    }}
                    onTimeUpdate={(e) => {
                      const t = e.currentTarget.currentTime || 0;
                      setCurrentDaySec(Math.min(86400, activeClip.dayStartSec + t));
                    }}
                    onPlay={() => setIsPlayingRec(true)}
                    onPause={() => setIsPlayingRec(false)}
                    onEnded={() => {
                      const idx = timeline.clips.findIndex((c) => c.id === activeClip.id);
                      if (idx >= 0 && idx + 1 < timeline.clips.length) {
                        pendingSeekRef.current = 0;
                        setSelectedRecording(timeline.clips[idx + 1]);
                      } else {
                        setIsPlayingRec(false);
                      }
                    }}
                    style={{ width: '100%', maxHeight: 400, borderRadius: 12, background: '#000' }}
                  />
                )}

                {/* Thanh tua 24 giờ (0h → 24h) dán đúng từng đoạn video theo khung giờ */}
                <div
                  style={{
                    padding: '12px 14px',
                    borderRadius: 12,
                    background: '#0f172a',
                    color: '#fff',
                    display: 'grid',
                    gap: 8,
                  }}
                >
                  <div style={{ position: 'relative', height: 22, display: 'flex', alignItems: 'center' }}>
                    <div
                      style={{
                        position: 'absolute',
                        left: 0,
                        right: 0,
                        height: 10,
                        borderRadius: 99,
                        background: '#334155',
                        overflow: 'hidden',
                        pointerEvents: 'none',
                      }}
                    >
                      {timeline.clips.map((c) => {
                        const leftPct = (c.dayStartSec / 86400) * 100;
                        const widthPct = Math.max(0.4, ((c.dayEndSec - c.dayStartSec) / 86400) * 100);
                        return (
                          <div
                            key={c.id}
                            style={{
                              position: 'absolute',
                              left: `${leftPct}%`,
                              width: `${widthPct}%`,
                              top: 0,
                              bottom: 0,
                              background: c.triggerType === 'ALERT' ? '#ef4444' : '#14b8a6',
                            }}
                          />
                        );
                      })}
                    </div>
                    <input
                      type="range"
                      min={0}
                      max={86400}
                      step={1}
                      value={Math.min(86400, Math.max(0, currentDaySec))}
                      onChange={(e) => {
                        const targetSec = Number(e.target.value);
                        setCurrentDaySec(targetSec);
                        if (!timeline.clips.length) {
                          setNoDataGap(true);
                          return;
                        }
                        const matchClip = timeline.clips.find(
                          (c) => targetSec >= c.dayStartSec && targetSec <= c.dayEndSec
                        );
                        if (!matchClip) {
                          setNoDataGap(true);
                          if (playbackVideoRef.current) {
                            playbackVideoRef.current.pause();
                          }
                          return;
                        }
                        setNoDataGap(false);
                        const offsetInClip = Math.max(
                          0,
                          Math.min(matchClip.duration, targetSec - matchClip.dayStartSec)
                        );
                        if (activeClip && matchClip.id === activeClip.id && playbackVideoRef.current) {
                          playbackVideoRef.current.currentTime = offsetInClip;
                        } else {
                          pendingSeekRef.current = offsetInClip;
                          setSelectedRecording(matchClip);
                        }
                      }}
                      style={{
                        position: 'relative',
                        width: '100%',
                        margin: 0,
                        accentColor: '#ef4444',
                        background: 'transparent',
                        cursor: 'pointer',
                      }}
                    />
                  </div>
                  <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 10.5, color: '#94a3b8' }}>
                    {['00h', '03h', '06h', '09h', '12h', '15h', '18h', '21h', '24h'].map((h) => (
                      <span key={h}>{h}</span>
                    ))}
                  </div>
                  <div className="row between wrap" style={{ gap: 8, fontSize: 12.5 }}>
                    <div className="row tight">
                      <button
                        type="button"
                        onClick={() => {
                          const vid = playbackVideoRef.current;
                          if (!vid) return;
                          if (vid.paused) vid.play();
                          else vid.pause();
                        }}
                        style={{
                          background: '#ef4444',
                          color: '#fff',
                          border: 'none',
                          borderRadius: 8,
                          padding: '5px 12px',
                          fontWeight: 700,
                          cursor: 'pointer',
                        }}
                      >
                        {isPlayingRec ? 'Tạm dừng' : 'Phát tiếp'}
                      </button>
                      <span>
                        <b>{currentClockText}</b>
                      </span>
                    </div>
                    <div className="row tight">
                      <span style={{ color: '#cbd5e1' }}>
                        Khoảng ghi:{' '}
                        <b>
                          {timeline.firstStartMs ? formatRecordingTime(new Date(timeline.firstStartMs).toISOString()) : '00:00:00'}
                          {' → '}
                          {timeline.lastEndMs ? formatRecordingTime(new Date(timeline.lastEndMs).toISOString()) : '24:00:00'}
                        </b>
                      </span>
                      {activeClip && (
                        <Badge tone={activeClip.triggerType === 'ALERT' ? 'red' : 'teal'}>
                          {activeClip.triggerType === 'ALERT' ? 'Có cảnh báo' : 'Tự động'}
                        </Badge>
                      )}
                    </div>
                  </div>
                </div>
              </div>
            ) : (
              <div className="cam-wall-locked" style={{ minHeight: 220 }}>
                <Icon name="videocam" size={28} />
                <b>{recordings.length ? 'Đang tải dòng thời gian video...' : 'Chưa có đoạn video nào được ghi'}</b>
                <small>Camera tự động ghi hình liên tục và gộp thành thanh tua thời gian thực.</small>
              </div>
            )}
          </div>
        </div>
      )}
    </article>
  );
}

export default function CameraWall() {
  const { families, shifts, currentStaff, alerts, refreshFromApi, notify, match } = useStore();
  const [scopeTab, setScopeTab] = useState('all');
  const [cameraMap, setCameraMap] = useState({});
  const [videoDevices, setVideoDevices] = useState([]);
  const [inspectingInfo, setInspectingInfo] = useState(null);
  const [inspectLoading, setInspectLoading] = useState(false);

  const handleInspectElder = useCallback(async (tile) => {
    setInspectLoading(true);
    setInspectingInfo({
      loading: true,
      cameraSerialNumber: tile.serialNumber,
      roomName: tile.roomName,
      elderFullName: tile.elderName,
    });
    try {
      const isUuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(tile.key || '');
      const data = isUuid
        ? await carenestApi.getCameraMonitorInfo(tile.key)
        : await carenestApi.getCameraMonitorInfoBySerial(tile.serialNumber);
      setInspectingInfo({ loading: false, ...data });
    } catch (err) {
      setInspectingInfo({
        loading: false,
        error: err?.message || 'Không tải được hồ sơ người đang theo dõi',
        cameraSerialNumber: tile.serialNumber,
        roomName: tile.roomName,
        elderFullName: tile.elderName,
      });
    } finally {
      setInspectLoading(false);
    }
  }, []);

  const [searchParams, setSearchParams] = useSearchParams();
  const focusedElderId = searchParams.get('elderId') || '';

  const assignedElders = useMemo(() => {
    if (!currentStaff) return [];
    const list = getAssignedElderlyForStaff(currentStaff.id, shifts, families, currentStaff.assignedElderIds);
    if (list.length > 0) return list;
    return families.filter((f) => f.assignedStaffId === currentStaff.id);
  }, [shifts, families, currentStaff]);

  const focusedElder = useMemo(
    () => (focusedElderId ? families.find((f) => f.id === focusedElderId) || null : null),
    [focusedElderId, families]
  );

  const visibleElders = useMemo(() => {
    if (focusedElder) return [focusedElder];
    return scopeTab === 'mine' && assignedElders.length > 0 ? assignedElders : families;
  }, [focusedElder, scopeTab, assignedElders, families]);

  const loadCameras = useCallback(async () => {
    if (!families.length) return;
    try {
      const entries = await Promise.all(
        families.map(async (f) => {
          try {
            const res = await carenestApi.listCameras(f.id, 0, 20);
            return [f.id, res?.items || []];
          } catch {
            return [f.id, []];
          }
        })
      );
      setCameraMap(Object.fromEntries(entries));
    } catch {
      // Ignore camera list errors
    }
  }, [families]);

  const scanVideoDevices = useCallback(async () => {
    if (!navigator.mediaDevices?.enumerateDevices) return;
    try {
      const devices = await navigator.mediaDevices.enumerateDevices();
      setVideoDevices(devices.filter((d) => d.kind === 'videoinput'));
    } catch {
      // Ignore permission restrictions until user starts webcam
    }
  }, []);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadCameras();
      scanVideoDevices();
    }, 0);
    const alertPoll = window.setInterval(() => {
      refreshFromApi();
    }, 6000);
    return () => {
      clearTimeout(timer);
      window.clearInterval(alertPoll);
    };
  }, [loadCameras, scanVideoDevices, refreshFromApi]);

  const tiles = useMemo(() => {
    const out = [];
    for (const f of visibleElders) {
      const cams = cameraMap[f.id] || [];
      if (cams.length > 0) {
        for (const c of cams) {
          out.push({
            key: c.id,
            elderId: f.id,
            elderName: f.name,
            elderLetter: f.letter || f.name?.charAt(0) || 'E',
            serialNumber: c.serialNumber,
            roomName: c.roomName,
            status: c.status,
            sendToWebEnabled: c.sendToWebEnabled,
          });
        }
      } else if (f.cam && f.cam !== 'Chưa gán Camera') {
        out.push({
          key: `${f.id}-fallback`,
          elderId: f.id,
          elderName: f.name,
          elderLetter: f.letter || f.name?.charAt(0) || 'E',
          serialNumber: f.cam,
          roomName: f.room || 'Phòng khách',
          status: 'ONLINE',
          sendToWebEnabled: true,
        });
      }
    }
    return out.filter((t) => match(t.elderName, t.serialNumber, t.roomName, t.status));
  }, [visibleElders, cameraMap, match]);

  const handleTriggerAnomaly = useCallback(async (tile, { reason, isSimulated, snapBlob } = {}) => {
    try {
      const created = await carenestApi.triggerSosAlert({
        elderId: tile.elderId,
        triggerSource: 'CAMERA_STROKE',
        watchVoiceAsked: true,
        elderRespondedOnWatch: false,
        isSimulated: Boolean(isSimulated),
        description: `[${tile.serialNumber} · ${tile.roomName}] Staff quan sát Camera: ${reason || 'Phát hiện dấu hiệu té ngã / đột quỵ'}`,
      });
      const alertId = created?.id || created?.data?.id;
      const token = getStoredSession()?.token || getAuthToken();
      if (alertId && snapBlob && token) {
        try {
          await fetch(`/api/v1/camera-streams/alerts/${encodeURIComponent(alertId)}/snapshot`, {
            method: 'POST',
            headers: {
              'Content-Type': 'image/jpeg',
              Authorization: `Bearer ${token}`,
            },
            body: snapBlob,
          });
        } catch {
          // Backend đã tự lưu dự phòng từ frame mới nhất nếu upload chậm
        }
      }
      await refreshFromApi();
      notify(`Đã chuyển cảnh báo bất thường cho ${tile.elderName} sang luồng Staff!`);
    } catch (err) {
      notify(`Lỗi gửi cảnh báo Camera: ${err.message}`);
    }
  }, [refreshFromApi, notify]);

  return (
    <>
      <PageHead
        title="Camera Wall — Giám sát Trực tiếp"
      >
        <div className="row tight wrap">
          {focusedElder && (
            <Button
              variant="outline"
              icon="close"
              onClick={() => {
                const next = new URLSearchParams(searchParams);
                next.delete('elderId');
                setSearchParams(next);
              }}
            >
              Đang lọc: {focusedElder.name} · Xem tất cả
            </Button>
          )}
          <Tabs
            value={scopeTab}
            onChange={(val) => {
              setScopeTab(val);
              if (focusedElderId) {
                const next = new URLSearchParams(searchParams);
                next.delete('elderId');
                setSearchParams(next);
              }
            }}
            items={[
              ['mine', `Hộ trong ca (${assignedElders.length})`],
              ['all', `Toàn bộ (${families.length})`],
            ]}
          />
        </div>
      </PageHead>

      {!tiles.length ? (
        <section className="card">
          <div className="empty">
            Chưa có Camera nào trong phạm vi hiển thị. Hãy vào cổng Manager mục <b>Quản lý thiết bị</b> để cấp gói Camera.
          </div>
        </section>
      ) : (
        <div className="cam-wall-grid cols-2">
          {tiles.map((tile) => {
            const openAlert = alerts.find(
              (a) => a.elderlyId === tile.elderId
                && (a.status === 'NEW' || a.status === 'ACKNOWLEDGED')
            );
            return (
              <CameraTile
                key={tile.key}
                tile={tile}
                videoDevices={videoDevices}
                openAlert={openAlert}
                onTriggerAnomaly={handleTriggerAnomaly}
                onRefreshDevices={scanVideoDevices}
                onInspectElder={handleInspectElder}
              />
            );
          })}
        </div>
      )}

      {inspectingInfo && (
        <div
          role="dialog"
          aria-modal="true"
          onClick={() => setInspectingInfo(null)}
          style={{
            position: 'fixed',
            inset: 0,
            background: 'rgba(15, 23, 42, 0.55)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            zIndex: 999,
            padding: 16,
          }}
        >
          <div
            className="card"
            onClick={(e) => e.stopPropagation()}
            style={{ width: '100%', maxWidth: 520, maxHeight: '85vh', overflowY: 'auto', padding: 20 }}
          >
            <div className="row between" style={{ marginBottom: 12 }}>
              <div>
                <h3 style={{ margin: 0 }}>Hồ sơ người đang theo dõi</h3>
                <small style={{ color: 'var(--text-muted)' }}>
                  Camera: {inspectingInfo.cameraSerialNumber} · {inspectingInfo.roomName}
                </small>
              </div>
              <Button variant="outline" onClick={() => setInspectingInfo(null)}>Đóng</Button>
            </div>

            {inspectLoading || inspectingInfo.loading ? (
              <p>Đang tải đầy đủ thông tin từ mã Serial Camera...</p>
            ) : inspectingInfo.error ? (
              <p style={{ color: '#dc2626' }}>{inspectingInfo.error}</p>
            ) : (
              <div style={{ display: 'grid', gap: 10, fontSize: 14 }}>
                <div><b>Họ tên người cao tuổi:</b> {inspectingInfo.elderFullName}</div>
                <div><b>ID hồ sơ:</b> <code>{inspectingInfo.elderId}</code></div>
                <div><b>Ngày sinh / Giới tính:</b> {inspectingInfo.elderDateOfBirth || '--'} · {inspectingInfo.elderGender || '--'}</div>
                <div><b>Địa chỉ nhà:</b> {inspectingInfo.homeAddress || '--'}</div>
                <div><b>Tiền sử bệnh lý:</b> {inspectingInfo.medicalHistoryNotes || 'Chưa có ghi chú'}</div>
                <div><b>SĐT người cao tuổi:</b> {inspectingInfo.elderPhone || '--'}</div>
                <div><b>SĐT cấp cứu địa phương:</b> {inspectingInfo.localEmergencyPhone || '115'}</div>
                <div>
                  <b>Người nhà (người thanh toán):</b> {inspectingInfo.familyMemberName || '--'}
                  {inspectingInfo.relationshipWithFamily ? ` (${inspectingInfo.relationshipWithFamily})` : ''}
                  {' · '}{inspectingInfo.familyMemberPhone || '--'}
                </div>
                <hr style={{ border: 0, borderTop: '1px solid var(--border-subtle)', margin: '4px 0' }} />
                <div><b>Camera ID / Serial:</b> <code>{inspectingInfo.cameraId}</code> · <b>{inspectingInfo.cameraSerialNumber}</b> ({inspectingInfo.cameraStatus})</div>
                <div>
                  <b>Smartwatch ID / Serial:</b>{' '}
                  {inspectingInfo.smartwatchSerialNumber
                    ? <><code>{inspectingInfo.smartwatchId}</code> · <b>{inspectingInfo.smartwatchSerialNumber}</b> (Pin {inspectingInfo.watchBatteryPercent ?? '--'}%)</>
                    : 'Chưa gắn Smartwatch'}
                </div>
                <div>
                  <b>Chỉ số sinh tồn mới nhất:</b> Nhịp tim <b>{inspectingInfo.latestHeartRate ?? '--'} bpm</b> · SpO2 <b>{inspectingInfo.latestSpo2 ?? '--'}%</b>
                </div>
              </div>
            )}
          </div>
        </div>
      )}
    </>
  );
}
