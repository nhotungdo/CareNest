import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Tabs } from '../components/ui.jsx';
import { carenestApi, getStoredSession } from '../data/api.js';
import { getAuthToken } from '../services/apiClient.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import { useStore } from '../store.jsx';
import cameraPlaceholder from '../assets/camera.jpg';

const SIMULATED_SOURCE = '__SIMULATED__';
const CAM_SOURCE_STORAGE_PREFIX = 'carenest.camWall.source.';

function CameraTile({
  tile,
  videoDevices,
  openAlert,
  onTriggerAnomaly,
  onRefreshDevices,
  onInspectElder,
}) {
  const usableDevices = useMemo(
    () => videoDevices.filter((d) => !/obs/i.test(d.label || '')),
    [videoDevices]
  );

  const defaultDroidCam = useMemo(() => {
    const found = usableDevices.find((d) => /droidcam/i.test(d.label || ''));
    if (found) return found.deviceId;
    return usableDevices.length > 0 ? usableDevices[0].deviceId : SIMULATED_SOURCE;
  }, [usableDevices]);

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

  const videoRef = useRef(null);
  const simImgRef = useRef(null);
  const refreshDevicesRef = useRef(onRefreshDevices);
  const hasUnlabeledDeviceRef = useRef(false);

  useEffect(() => {
    refreshDevicesRef.current = onRefreshDevices;
    hasUnlabeledDeviceRef.current = usableDevices.some((d) => !d.label);
  }, [onRefreshDevices, usableDevices]);
  const activeDeviceId = useMemo(() => {
    if (selectedDeviceId === SIMULATED_SOURCE) return SIMULATED_SOURCE;
    if (selectedDeviceId && usableDevices.some((d) => d.deviceId === selectedDeviceId)) {
      return selectedDeviceId;
    }
    return defaultDroidCam;
  }, [selectedDeviceId, usableDevices, defaultDroidCam]);

  const handleSelectDevice = (value) => {
    setSelectedDeviceId(value);
    try {
      localStorage.setItem(storageKey, value);
    } catch {
      // Ignore storage errors
    }
  };

  const isSimulated = activeDeviceId === SIMULATED_SOURCE;
  const isAvailableOnWeb = tile.status === 'ONLINE' && tile.sendToWebEnabled !== false;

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

    const canvas = document.createElement('canvas');
    canvas.width = 480;
    canvas.height = 270;
    const ctx = canvas.getContext('2d');

    const pushCurrentFrame = async () => {
      if (cancelled) return;
      const sourceEl = isSimulated ? simImgRef.current : videoRef.current;
      const ready = isSimulated
        ? Boolean(sourceEl && sourceEl.complete && sourceEl.naturalWidth > 0)
        : Boolean(sourceEl && sourceEl.readyState >= 2);
      const token = getStoredSession()?.token || getAuthToken();
      if (ready && ctx && tile.serialNumber && token) {
        try {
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
        } catch {
          // Bỏ qua lỗi tạm thời khi đang đồng bộ frame sang mobile
        }
      }
      if (!cancelled) {
        snapshotTimer = window.setTimeout(pushCurrentFrame, isSimulated ? 450 : 45);
      }
    };

    async function startWebcam() {
      setStreamError('');
      if (isSimulated) {
        if (videoRef.current?.srcObject) {
          videoRef.current.srcObject.getTracks().forEach((t) => t.stop());
          videoRef.current.srcObject = null;
        }
        snapshotTimer = window.setTimeout(pushCurrentFrame, 120);
        return;
      }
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
        }
        if (hasUnlabeledDeviceRef.current) {
          refreshDevicesRef.current?.();
        }
        snapshotTimer = window.setTimeout(pushCurrentFrame, 120);
      } catch (err) {
        if (!cancelled) {
          setStreamError(`Không mở được Camera (${err.message}). Hãy kiểm tra DroidCam / quyền trình duyệt.`);
        }
      }
    }

    startWebcam();
    return () => {
      cancelled = true;
      if (snapshotTimer) {
        window.clearTimeout(snapshotTimer);
      }
      if (activeStream) {
        activeStream.getTracks().forEach((t) => t.stop());
      }
    };
  }, [isAvailableOnWeb, activeDeviceId, isSimulated, tile.serialNumber]);

  const handleTrigger = async () => {
    if (sending) return;
    setSending(true);
    try {
      await onTriggerAnomaly(tile, {
        isSimulated,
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

      <div className="cam-wall-frame">
        {!isAvailableOnWeb ? (
          <div className="cam-wall-locked">
            <Icon name={tile.status === 'MAINTENANCE' ? 'build' : 'videocam_off'} size={28} />
            <b>{tile.status === 'MAINTENANCE' ? 'Camera đang bảo trì' : 'Luồng Web đang tắt / Ngoại tuyến'}</b>
            <small>Trạng thái đồng bộ từ Quản lý thiết bị</small>
          </div>
        ) : isSimulated ? (
          <img ref={simImgRef} src={cameraPlaceholder} alt="Camera mô phỏng" className="cam-wall-media" />
        ) : (
          <>
            <video ref={videoRef} autoPlay playsInline muted className="cam-wall-media" />
            {streamError && <div className="cam-wall-overlay-err">{streamError}</div>}
          </>
        )}
      </div>

      {isAvailableOnWeb && (
        <div className="row between wrap" style={{ gap: 8 }}>
          <select
            className="compact-select"
            value={activeDeviceId}
            onChange={(e) => handleSelectDevice(e.target.value)}
          >
            {usableDevices.map((d, idx) => (
              <option key={d.deviceId} value={d.deviceId}>
                {d.label || `Camera ${idx + 1}`}
              </option>
            ))}
            <option value={SIMULATED_SOURCE}>Mô phỏng</option>
          </select>
          <Button
            variant="danger-soft"
            icon="warning"
            disabled={sending}
            onClick={handleTrigger}
          >
            {sending ? 'Đang báo...' : 'Cảnh báo'}
          </Button>
        </div>
      )}

      {openAlert && (
        <div className="row between" style={{ marginTop: 4, paddingTop: 8, borderTop: '1px solid var(--border-subtle)' }}>
          <small style={{ color: '#dc2626', fontWeight: 600 }}>
            {openAlert.status === 'ACKNOWLEDGED' ? 'Staff đang xử lý' : 'Chờ Staff tiếp nhận'} (x{openAlert.occurrenceCount || 1})
          </small>
          <Link className="link-inline" to={`/staff/alerts/${openAlert.id}`}>Mở xử lý sự cố →</Link>
        </div>
      )}
    </article>
  );
}

export default function CameraWall() {
  const { families, shifts, currentStaff, alerts, refreshFromApi, notify, match } = useStore();
  const [scopeTab, setScopeTab] = useState('all');
  const [cameraMap, setCameraMap] = useState({});
  const [loading, setLoading] = useState(false);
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

  const assignedElders = useMemo(() => {
    if (!currentStaff) return [];
    const list = getAssignedElderlyForStaff(shifts, families, currentStaff.id);
    if (list.length > 0) return list;
    return families.filter((f) => f.assignedStaffId === currentStaff.id);
  }, [shifts, families, currentStaff]);

  const visibleElders = useMemo(
    () => (scopeTab === 'mine' && assignedElders.length > 0 ? assignedElders : families),
    [scopeTab, assignedElders, families]
  );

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
    return out.filter((t) => match(t.elderName, t.serialNumber, t.roomName, t.status));
  }, [visibleElders, cameraMap, match]);

  const handleTriggerAnomaly = useCallback(async (tile, { reason, isSimulated } = {}) => {
    try {
      await carenestApi.triggerSosAlert({
        elderId: tile.elderId,
        triggerSource: 'CAMERA_STROKE',
        watchVoiceAsked: true,
        elderRespondedOnWatch: false,
        isSimulated: Boolean(isSimulated),
        description: `[${tile.serialNumber} · ${tile.roomName}] Staff quan sát Camera: ${reason || 'Phát hiện dấu hiệu té ngã / đột quỵ'}`,
      });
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
        sub="Theo dõi luồng Camera các hộ gia đình theo lưới 2 cột và tự động đồng bộ sang App Gia đình"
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
          <Button
            variant="outline"
            icon="refresh"
            onClick={async () => { await refreshFromApi(); await loadCameras(); scanVideoDevices(); }}
            disabled={loading}
          >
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
        <div className="cam-wall-grid cols-2">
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
