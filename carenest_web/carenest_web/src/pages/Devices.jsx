import { useState } from 'react';
import { ConnectionStatusAction, ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import { CAM_NEXT_STATUS, fmtTime, useDeviceScope } from '../data/useDeviceScope.js';
import { useStore } from '../store.jsx';

const CAM_STATUS_TONE = { ONLINE: 'green', OFFLINE: 'red', MAINTENANCE: 'orange' };

function LinkDeviceModal({ elderId, elderName, hasWatch, onLinkCamera, onLinkWatch }) {
  const [kind, setKind] = useState(hasWatch ? 'camera' : 'smartwatch');
  const [serial, setSerial] = useState('');
  const [roomName, setRoomName] = useState('Phòng ngủ');
  const [streamUrl, setStreamUrl] = useState('webrtc://stream.eldercare.vn/live/cam-new');
  const [sendMobile, setSendMobile] = useState(true);
  const [sendWeb, setSendWeb] = useState(true);
  const [battery, setBattery] = useState(100);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!serial.trim()) return setError('Vui lòng nhập mã Serial thiết bị.');
    setBusy(true);
    try {
      if (kind === 'camera') {
        await onLinkCamera({
          elderId,
          serialNumber: serial.trim(),
          roomName: roomName.trim(),
          streamRtspOrWebrtcUrl: streamUrl.trim(),
          sendToMobileEnabled: sendMobile,
          sendToWebEnabled: sendWeb,
        });
      } else {
        await onLinkWatch({
          elderId,
          serialNumber: serial.trim(),
          batteryPercent: Number(battery),
          isConnected: true,
        });
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      <small>Hồ sơ người cao tuổi: <b>{elderName}</b></small>
      <div className="segment method">
        <button type="button" className={kind === 'camera' ? 'on' : ''} onClick={() => { setKind('camera'); setError(''); }}>Camera AI</button>
        <button type="button" className={kind === 'smartwatch' ? 'on' : ''} onClick={() => { setKind('smartwatch'); setError(''); }}>Smartwatch</button>
      </div>
      <label>Mã Serial thiết bị
        <input required value={serial} onChange={(e) => setSerial(e.target.value)} placeholder={kind === 'camera' ? 'VD: CAM-AI-HN-002' : 'VD: WATCH-AI-HN-002'} />
      </label>
      {kind === 'camera' ? (
        <>
          <label>Phòng lắp đặt<input required value={roomName} onChange={(e) => setRoomName(e.target.value)} /></label>
          <label>URL luồng RTSP / WebRTC (lưu bảo mật nội bộ)<input required value={streamUrl} onChange={(e) => setStreamUrl(e.target.value)} /></label>
          <div className="row between">
            <label className="check"><input type="checkbox" checked={sendMobile} onChange={(e) => setSendMobile(e.target.checked)} />Phát về App Gia đình</label>
            <label className="check"><input type="checkbox" checked={sendWeb} onChange={(e) => setSendWeb(e.target.checked)} />Phát về Web Trực cam</label>
          </div>
        </>
      ) : (
        <label>Mức pin ban đầu (0–100%)
          <input type="number" min="0" max="100" required value={battery} onChange={(e) => setBattery(e.target.value)} />
        </label>
      )}
      {error && <div className="form-msg">{error}</div>}
      <button type="submit" className="btn primary block big" disabled={busy}>
        {busy ? 'Đang lưu...' : `Gắn ${kind === 'camera' ? 'Camera AI' : 'Smartwatch'}`}
      </button>
    </form>
  );
}

export default function Devices() {
  const { match, setModal } = useStore();
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
    cameras, loading, refreshLive, linkCamera, linkSmartwatch,
    toggleCameraStatus, unlinkCamera, toggleWatchConnection, unlinkSmartwatch,
  } = useDeviceScope();

  const filteredCams = cameras.filter((c) => match(c.serialNumber, c.roomName, c.status));

  const handleLinkCamera = async (payload) => {
    await linkCamera(payload);
    setModal(null);
  };

  const handleLinkWatch = async (payload) => {
    await linkSmartwatch(payload);
    setModal(null);
  };

  return (
    <>
      <PageHead
        title="Quản lý & Liên kết Thiết bị"
        sub="Theo dõi danh sách Camera AI, Smartwatch theo hồ sơ người cao tuổi, trạng thái kết nối và mức pin"
      >
        <div className="row tight">
          <ConnectionStatusAction isLive={isLive} onConnected={() => refreshLive(selectedElderId)} />
          <Button
            variant="primary"
            icon="add_link"
            className="lg"
            onClick={() => setModal({
              title: 'Gắn Thiết bị mới',
              content: (
                <LinkDeviceModal
                  elderId={selectedElderId}
                  elderName={activeElder?.fullName || selectedElderId}
                  hasWatch={Boolean(activeWatch)}
                  onLinkCamera={handleLinkCamera}
                  onLinkWatch={handleLinkWatch}
                />
              ),
            })}
          >
            Gắn thiết bị mới
          </Button>
        </div>
      </PageHead>

      <ElderSelectorBar
        elders={elders}
        selectedElderId={selectedElderId}
        onChangeElder={setSelectedElderId}
        isLive={isLive}
        loading={loading}
        onRefresh={() => refreshLive(selectedElderId)}
        subtitle="Chọn hồ sơ người cao tuổi để quản lý danh sách Camera AI và đồng hồ liên kết"
      />

      <div className="grid-3">
        <section className="card stat">
          <div>
            <small>Camera AI đã gắn</small>
            <strong>{cameras.length}</strong>
            <small className="ok-text">{cameras.filter((c) => c.status === 'ONLINE').length} thiết bị đang Online</small>
          </div>
          <span className="square lg teal"><Icon name="videocam" size={22} /></span>
        </section>
        <section className="card stat">
          <div>
            <small>Trạng thái Smartwatch</small>
            <strong style={{ fontSize: 20 }}>{activeWatch ? activeWatch.serialNumber : 'Chưa liên kết'}</strong>
            <small className={activeWatch?.isConnected ? 'ok-text' : 'danger-text'}>
              {activeWatch ? (activeWatch.isConnected ? 'Đang kết nối' : 'Mất kết nối') : 'Cần gắn đồng hồ'}
            </small>
          </div>
          <span className="square lg green"><Icon name="watch" size={22} /></span>
        </section>
        <section className="card stat">
          <div>
            <small>Mức pin & Lần sync cuối</small>
            <strong>{activeWatch ? `${activeWatch.batteryPercent}%` : '—'}</strong>
            <small>{activeWatch ? fmtTime(activeWatch.lastSyncAt) : 'Chưa có dữ liệu'}</small>
          </div>
          <span className="square lg purple"><Icon name="battery_5_bar" size={22} /></span>
        </section>
      </div>

      <div className="grid-2 start">
        <section className="card flush">
          <div className="card-head pad">
            <h2><Icon name="videocam" size={20} />Danh sách & Trạng thái Camera AI</h2>
            <Badge tone="teal">{filteredCams.length} Camera</Badge>
          </div>
          <Table head={['Mã Serial & Phòng', 'Phân luồng', 'Trạng thái', 'Thao tác']} empty="Hồ sơ này chưa gắn Camera AI.">
            {filteredCams.map((cam) => (
              <tr key={cam.id}>
                <td><b>{cam.serialNumber}</b><small>{cam.roomName} · Lắp đặt: {fmtTime(cam.installedAt)}</small></td>
                <td><small>App: {cam.sendToMobileEnabled ? 'Bật' : 'Tắt'} · Web: {cam.sendToWebEnabled ? 'Bật' : 'Tắt'}</small></td>
                <td><Badge tone={CAM_STATUS_TONE[cam.status] || 'teal'}>{cam.status}</Badge></td>
                <td>
                  <div className="row tight right">
                    <Button variant="outline" onClick={() => toggleCameraStatus(cam)}>Đổi sang {CAM_NEXT_STATUS[cam.status]}</Button>
                    <Button variant="danger-soft" onClick={() => unlinkCamera(cam)}>Gỡ</Button>
                  </div>
                </td>
              </tr>
            ))}
          </Table>
        </section>

        <section className="card">
          <div className="card-head">
            <h2><Icon name="watch" size={20} />Smartwatch đang liên kết</h2>
            {activeWatch
              ? <Badge tone={activeWatch.isConnected ? 'green' : 'red'}>{activeWatch.isConnected ? 'Đang kết nối' : 'Mất kết nối'}</Badge>
              : <Badge tone="orange">Chưa gắn</Badge>}
          </div>
          {activeWatch ? (
            <div className="stack" style={{ gap: 12 }}>
              <div className="kv"><span>Mã Serial đồng hồ</span><b>{activeWatch.serialNumber}</b></div>
              <div className="kv"><span>Người cao tuổi sử dụng</span><b>{activeElder?.fullName}</b></div>
              <div className="kv"><span>Mức pin hiện tại</span><b><Badge tone={activeWatch.batteryPercent <= 20 ? 'red' : 'teal'}>{activeWatch.batteryPercent}%</Badge></b></div>
              <div className="kv"><span>Lần đồng bộ gần nhất</span><b>{fmtTime(activeWatch.lastSyncAt)}</b></div>
              <div className="row between wrap">
                <Button variant={activeWatch.isConnected ? 'warn' : 'primary'} className="lg" onClick={() => toggleWatchConnection(activeWatch)}>
                  {activeWatch.isConnected ? 'Giả lập mất kết nối' : 'Kết nối lại thiết bị'}
                </Button>
                <Button variant="danger-soft" className="lg" onClick={() => unlinkSmartwatch(activeWatch)}>Gỡ liên kết Smartwatch</Button>
              </div>
            </div>
          ) : (
            <p className="muted">Hồ sơ {activeElder?.fullName} chưa gắn Smartwatch. Bấm nút "Gắn thiết bị mới" ở trên để liên kết.</p>
          )}
        </section>
      </div>
    </>
  );
}
