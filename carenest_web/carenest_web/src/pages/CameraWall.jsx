import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Tabs } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import { useStore } from '../store.jsx';
import cameraPlaceholder from '../assets/camera.jpg';

function CameraTile({
  tile,
  videoDevices,
  openAlert,
  onTriggerAnomaly,
}) {
  const [sourceMode, setSourceMode] = useState('SIMULATED'); // SIMULATED | WEBCAM | IP_CAM
  const [selectedDeviceId, setSelectedDeviceId] = useState('');
  const [ipUrl, setIpUrl] = useState('http://192.168.1.100:8080/video');
  const [aiEnabled, setAiEnabled] = useState(false);
  const [aiConfidence, setAiConfidence] = useState(0);
  const [aiStatusText, setAiStatusText] = useState('Chờ bật giám sát AI');
  const [streamError, setStreamError] = useState('');
  const [sending, setSending] = useState(false);

  const videoRef = useRef(null);
  const canvasRef = useRef(null);
  const prevFrameRef = useRef(null);
  const spikeAtRef = useRef(0);
  const lastAutoTriggerRef = useRef(0);

  const isAvailableOnWeb = tile.status === 'ONLINE' && tile.sendToWebEnabled !== false;

  // Manage Webcam / DroidCam stream lifecycle
  useEffect(() => {
    if (!isAvailableOnWeb || sourceMode !== 'WEBCAM') {
      if (videoRef.current?.srcObject) {
        videoRef.current.srcObject.getTracks().forEach((t) => t.stop());
        videoRef.current.srcObject = null;
      }
      return undefined;
    }

    let cancelled = false;
    let activeStream = null;

    async function startWebcam() {
      setStreamError('');
      try {
        const constraints = {
          video: selectedDeviceId ? { deviceId: { exact: selectedDeviceId } } : true,
          audio: false,
        };
        activeStream = await navigator.mediaDevices.getUserMedia(constraints);
        if (cancelled) {
          activeStream.getTracks().forEach((t) => t.stop());
          return;
        }
        if (videoRef.current) {
          videoRef.current.srcObject = activeStream;
        }
      } catch (err) {
        if (!cancelled) {
          setStreamError(`Không mở được Camera (${err.message}). Hãy kiểm tra DroidCam / quyền trình duyệt.`);
        }
      }
    }

    startWebcam();
    return () => {
      cancelled = true;
      if (activeStream) {
        activeStream.getTracks().forEach((t) => t.stop());
      }
    };
  }, [isAvailableOnWeb, sourceMode, selectedDeviceId]);

  const handleTrigger = useCallback(async (reasonLabel, confidencePct, simulated) => {
    if (sending) return;
    setSending(true);
    try {
      await onTriggerAnomaly(tile, reasonLabel, confidencePct, simulated);
    } finally {
      setSending(false);
    }
  }, [sending, tile, onTriggerAnomaly]);

  // UC-11: Live frame motion/stillness AI analysis on Webcam / DroidCam stream
  useEffect(() => {
    if (!isAvailableOnWeb || sourceMode !== 'WEBCAM' || !aiEnabled) {
      prevFrameRef.current = null;
      spikeAtRef.current = 0;
      return undefined;
    }

    const timer = setInterval(() => {
      const video = videoRef.current;
      const canvas = canvasRef.current;
      if (!video || !canvas || video.readyState < 2) return;

      const ctx = canvas.getContext('2d', { willReadFrequently: true });
      if (!ctx) return;

      ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
      const { data } = ctx.getImageData(0, 0, canvas.width, canvas.height);

      let darkCount = 0;
      for (let i = 0; i < data.length; i += 4) {
        const lum = (data[i] + data[i + 1] + data[i + 2]) / 3;
        if (lum < 18) darkCount++;
      }
      const darkRatio = darkCount / (data.length / 4);

      if (prevFrameRef.current) {
        let diffSum = 0;
        const prev = prevFrameRef.current;
        for (let i = 0; i < data.length; i += 4) {
          diffSum += Math.abs(data[i] - prev[i]);
        }
        const motionScore = diffSum / ((data.length / 4) * 255);
        const now = Date.now();

        if (darkRatio > 0.92) {
          const conf = 91;
          setAiConfidence(conf);
          setAiStatusText('Cảnh báo: Camera bị che khuất / tối đen!');
          if (now - lastAutoTriggerRef.current > 15000) {
            lastAutoTriggerRef.current = now;
            handleTrigger('Camera bị che khuất / mất tầm nhìn bất thường', conf, false);
          }
        } else if (motionScore > 0.14) {
          spikeAtRef.current = now;
          setAiConfidence(64);
          setAiStatusText('Phát hiện chuyển động đột ngột — đang theo dõi...');
        } else if (spikeAtRef.current > 0 && now - spikeAtRef.current >= 4500 && motionScore < 0.025) {
          const conf = 89;
          setAiConfidence(conf);
          setAiStatusText('Nghi té ngã / bất động sau chuyển động đột ngột!');
          if (now - lastAutoTriggerRef.current > 15000) {
            lastAutoTriggerRef.current = now;
            spikeAtRef.current = 0;
            handleTrigger('Phát hiện chuyển động đột ngột kèm nằm bất động', conf, false);
          }
        } else {
          setAiConfidence((prevConf) => Math.max(12, Math.round(prevConf * 0.7)));
          setAiStatusText('AI đang giám sát tư thế bình thường');
        }
      }
      prevFrameRef.current = new Uint8ClampedArray(data);
    }, 500);

    return () => clearInterval(timer);
  }, [isAvailableOnWeb, sourceMode, aiEnabled, handleTrigger]);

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
          <Badge tone={statusTone}>{statusText}</Badge>
          {openAlert && <Badge tone="red">Đột quỵ / Té ngã</Badge>}
        </div>
      </div>

      <div className="cam-wall-frame">
        {!isAvailableOnWeb ? (
          <div className="cam-wall-locked">
            <Icon name={tile.status === 'MAINTENANCE' ? 'build' : 'videocam_off'} size={28} />
            <b>{tile.status === 'MAINTENANCE' ? 'Camera đang bảo trì' : 'Luồng Web đang tắt / Ngoại tuyến'}</b>
            <small>Trạng thái đồng bộ từ Quản lý thiết bị (UC-08)</small>
          </div>
        ) : sourceMode === 'WEBCAM' ? (
          <>
            <video ref={videoRef} autoPlay playsInline muted className="cam-wall-media" />
            <canvas ref={canvasRef} width={64} height={48} style={{ display: 'none' }} />
            {streamError && <div className="cam-wall-overlay-err">{streamError}</div>}
          </>
        ) : sourceMode === 'IP_CAM' ? (
          <img src={ipUrl} alt={`IP Cam ${tile.serialNumber}`} className="cam-wall-media" />
        ) : (
          <img src={cameraPlaceholder} alt={`Mô phỏng ${tile.serialNumber}`} className="cam-wall-media" />
        )}

        <div className="cam-wall-hud">
          <span>{tile.serialNumber}</span>
          <span>{sourceMode === 'WEBCAM' ? 'LIVE DROIDCAM / WEBCAM' : sourceMode === 'IP_CAM' ? 'IP WEBCAM' : 'MÔ PHỎNG'}</span>
        </div>
      </div>

      <div className="stack" style={{ gap: 8 }}>
        <div className="row tight wrap">
          <select
            className="compact-select"
            value={sourceMode}
            onChange={(e) => setSourceMode(e.target.value)}
            disabled={!isAvailableOnWeb}
          >
            <option value="SIMULATED">Nguồn: Mô phỏng</option>
            <option value="WEBCAM">Nguồn: Android DroidCam / Webcam</option>
            <option value="IP_CAM">Nguồn: Link IP Webcam</option>
          </select>

          {sourceMode === 'WEBCAM' && isAvailableOnWeb && (
            <select
              className="compact-select"
              value={selectedDeviceId}
              onChange={(e) => setSelectedDeviceId(e.target.value)}
            >
              <option value="">Camera mặc định</option>
              {videoDevices.map((d, idx) => (
                <option key={d.deviceId} value={d.deviceId}>
                  {d.label || `Camera ${idx + 1}`}
                </option>
              ))}
            </select>
          )}
        </div>

        {sourceMode === 'IP_CAM' && isAvailableOnWeb && (
          <input
            value={ipUrl}
            onChange={(e) => setIpUrl(e.target.value)}
            placeholder="http://192.168.1.x:8080/video"
            style={{ width: '100%' }}
          />
        )}

        {isAvailableOnWeb && (
          <div className="row between wrap" style={{ gap: 6 }}>
            <small className={aiConfidence >= 80 ? 'danger-text' : 'muted'}>
              {sourceMode === 'WEBCAM'
                ? `${aiStatusText}${aiEnabled ? ` (${aiConfidence}%)` : ''}`
                : 'Sẵn sàng phát hiện bất thường (UC-11)'}
            </small>
            <div className="row tight wrap">
              {sourceMode === 'WEBCAM' && (
                <Button
                  variant={aiEnabled ? 'primary' : 'outline'}
                  icon={aiEnabled ? 'visibility' : 'visibility_off'}
                  onClick={() => setAiEnabled((v) => !v)}
                >
                  {aiEnabled ? 'Đang bật AI' : 'Bật giám sát AI'}
                </Button>
              )}
              <Button
                variant="danger-soft"
                icon="warning"
                disabled={sending}
                onClick={() => handleTrigger('Phát hiện dấu hiệu đột quỵ / té ngã qua Camera AI', 92, sourceMode === 'SIMULATED')}
              >
                {sending ? 'Đang báo...' : 'Phát hiện Ngã / Đột quỵ'}
              </Button>
            </div>
          </div>
        )}

        {openAlert && (
          <div className="row between wrap" style={{ paddingTop: 4, borderTop: '1px solid #fee2e2' }}>
            <small className="danger-text">Đã chuyển sang luồng xử lý cảnh báo Staff (×{openAlert.occurrenceCount || 1})</small>
            <Link to={`/staff/alerts/${openAlert.id}`} className="link">Mở xử lý sự cố →</Link>
          </div>
        )}
      </div>
    </article>
  );
}

export default function CameraWall() {
  const { families, shifts, currentStaff, alerts, refreshFromApi, notify } = useStore();
  const [scopeTab, setScopeTab] = useState('all');
  const [cols, setCols] = useState(2);
  const [cameraMap, setCameraMap] = useState({});
  const [videoDevices, setVideoDevices] = useState([]);
  const [loading, setLoading] = useState(false);

  const assignedElders = useMemo(
    () => getAssignedElderlyForStaff(currentStaff?.id, shifts, families),
    [currentStaff, shifts, families]
  );

  const visibleElders = scopeTab === 'mine' ? assignedElders : families;

  const loadCameras = useCallback(async () => {
    if (!families.length) return;
    setLoading(true);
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
    } finally {
      setLoading(false);
    }
  }, [families]);

  const scanVideoDevices = useCallback(async () => {
    if (!navigator.mediaDevices?.enumerateDevices) return;
    try {
      const devs = await navigator.mediaDevices.enumerateDevices();
      setVideoDevices(devs.filter((d) => d.kind === 'videoinput'));
    } catch {
      // Ignore permission restrictions until user starts webcam
    }
  }, []);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadCameras();
      scanVideoDevices();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadCameras, scanVideoDevices]);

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
    return out;
  }, [visibleElders, cameraMap]);

  const handleTriggerAnomaly = useCallback(async (tile, reasonLabel, confidencePct, simulated) => {
    try {
      await carenestApi.triggerSosAlert({
        elderId: tile.elderId,
        triggerSource: 'CAMERA_STROKE',
        watchVoiceAsked: true,
        elderRespondedOnWatch: false,
        isSimulated: simulated,
        description: `[${tile.serialNumber} · ${tile.roomName}] ${reasonLabel} (Độ tin cậy AI: ${confidencePct}%)`,
      });
      await refreshFromApi();
      notify(`Đã bắn cảnh báo CAMERA_STROKE cho ${tile.elderName} sang luồng Staff!`);
    } catch (err) {
      notify(`Lỗi gửi cảnh báo Camera AI: ${err.message}`);
    }
  }, [refreshFromApi, notify]);

  return (
    <>
      <PageHead
        title="Camera Wall & Phát hiện Bất thường (UC-10, UC-11)"
        sub="Giám sát nhiều Camera trực tiếp (hỗ trợ Android DroidCam / IP Webcam), phát hiện ngã/đột quỵ và đẩy thẳng sang luồng cảnh báo Staff"
      >
        <div className="row tight wrap">
          <Tabs
            value={scopeTab}
            onChange={setScopeTab}
            items={[
              ['mine', `Hộ trong ca (${assignedElders.length})`],
              ['all', `Toàn bộ (${families.length})`],
            ]}
          />
          <select className="compact-select" value={cols} onChange={(e) => setCols(Number(e.target.value))}>
            <option value={1}>Phóng to (1 cột)</option>
            <option value={2}>Lưới 2 cột</option>
            <option value={3}>Lưới 3 cột</option>
          </select>
          <Button variant="outline" icon="videocam" onClick={scanVideoDevices}>
            Quét Cam PC/Android ({videoDevices.length})
          </Button>
          <Button variant="outline" icon="refresh" onClick={loadCameras} disabled={loading}>
            {loading ? 'Đang tải...' : 'Làm mới'}
          </Button>
        </div>
      </PageHead>

      {!tiles.length ? (
        <section className="card">
          <div className="empty">
            Chưa có Camera nào trong phạm vi hiển thị. Hãy vào cổng Manager mục <b>Quản lý thiết bị</b> để cấp gói Camera.
          </div>
        </section>
      ) : (
        <div className={`cam-wall-grid cols-${cols}`}>
          {tiles.map((tile) => {
            const openAlert = alerts.find(
              (a) => a.elderlyId === tile.elderId
                && a.sourceType === 'CAMERA_STROKE'
                && (a.status === 'NEW' || a.status === 'ACKNOWLEDGED')
            );
            return (
              <CameraTile
                key={tile.key}
                tile={tile}
                videoDevices={videoDevices}
                openAlert={openAlert}
                onTriggerAnomaly={handleTriggerAnomaly}
              />
            );
          })}
        </div>
      )}
    </>
  );
}
