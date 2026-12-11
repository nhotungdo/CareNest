import { useState } from 'react';
import { ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import { CAM_ACTION_LABEL, CAM_STATUS_LABEL, fmtTime, useDeviceScope } from '../data/useDeviceScope.js';
import { useStore } from '../store.jsx';

const CAM_STATUS_TONE = { ONLINE: 'green', OFFLINE: 'red', MAINTENANCE: 'orange' };

const DEFAULT_ROOM_SUGGESTIONS = ['Phòng khách', 'Phòng ngủ', 'Phòng bếp', 'Hành lang', 'Phòng sinh hoạt', 'Phòng ngủ 2', 'Ban công', 'Cổng trước'];

const SERVICE_PACKAGES = [
  {
    id: 'STANDARD',
    name: 'Gói Tiêu Chuẩn (1 Camera + 1 Smartwatch)',
    cameraCount: 1,
    includeSmartwatch: true,
    desc: 'Phù hợp căn hộ nhỏ / 1 phòng chính · Kèm 1 đồng hồ AI theo dõi nhịp tim, SpO2 & SOS.',
  },
  {
    id: 'FAMILY',
    name: 'Gói Gia Đình (2 Camera + 1 Smartwatch)',
    cameraCount: 2,
    includeSmartwatch: true,
    desc: 'Giám sát cả Phòng khách & Phòng ngủ · Kèm 1 đồng hồ AI theo dõi liên tục.',
  },
];

function PurchasePackageModal({ mode, elderId, elderName, hasWatch, inventory, onPurchase, onClose }) {
  const isPackageMode = mode === 'package';
  const [selectedPkgId, setSelectedPkgId] = useState('STANDARD');
  const [cameraCount, setCameraCount] = useState(1);
  const [includeWatch, setIncludeWatch] = useState(!hasWatch);
  const [rooms, setRooms] = useState(DEFAULT_ROOM_SUGGESTIONS);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [result, setResult] = useState(null);

  const chosenPkg = SERVICE_PACKAGES.find((p) => p.id === selectedPkgId) || SERVICE_PACKAGES[0];
  const safeCamCount = isPackageMode
    ? chosenPkg.cameraCount
    : Math.max(0, Math.min(8, Number(cameraCount) || 0));
  const willIncludeWatch = isPackageMode ? (!hasWatch && chosenPkg.includeSmartwatch) : (!hasWatch && includeWatch);

  const updateRoom = (idx, value) => {
    setRooms((prev) => prev.map((r, i) => (i === idx ? value : r)));
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (safeCamCount === 0 && !willIncludeWatch) {
      return setError('Vui lòng chọn ít nhất 1 Camera hoặc 1 Smartwatch.');
    }
    setBusy(true);
    try {
      const selectedRooms = Array.from({ length: safeCamCount }, (_, i) => (rooms[i] || DEFAULT_ROOM_SUGGESTIONS[i] || `Phòng ${i + 1}`).trim());
      const packageName = isPackageMode
        ? chosenPkg.name
        : `Gắn thêm (${safeCamCount} Camera${willIncludeWatch ? ' + 1 Smartwatch' : ''})`;
      const res = await onPurchase({
        elderId,
        packageName,
        cameraCount: safeCamCount,
        includeSmartwatch: willIncludeWatch,
        roomNames: selectedRooms,
      });
      setResult(res);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  if (result) {
    return (
      <div className="form">
        <div className="badge green" style={{ alignSelf: 'flex-start' }}>Đã cấp phát tự động từ kho</div>
        <p style={{ margin: 0 }}>
          <b>{result.packageName}</b> — Hệ thống đã random từ kho và tự liên kết cho <b>{result.elderName || elderName}</b>.
          Kỹ thuật viên mang đúng các mã thiết bị sau tới lắp đặt:
        </p>
        <div className="card" style={{ padding: 12, background: '#f8fafc' }}>
          {(result.cameras || []).map((c) => (
            <div className="kv" key={c.id}>
              <span>Camera ({c.roomName})</span>
              <b>{c.serialNumber}</b>
            </div>
          ))}
          {result.smartwatch && (
            <div className="kv">
              <span>Smartwatch</span>
              <b>{result.smartwatch.serialNumber}</b>
            </div>
          )}
        </div>
        <button type="button" className="btn primary block big" onClick={onClose}>Hoàn tất</button>
      </div>
    );
  }

  return (
    <form className="form" onSubmit={submit}>
      <small>
        Hồ sơ: <b>{elderName}</b>
        {inventory ? ` · Kho sẵn: ${inventory.inStockCameras}/${inventory.totalCameras} Cam, ${inventory.inStockSmartwatches}/${inventory.totalSmartwatches} Watch` : ''}
      </small>

      {isPackageMode ? (
        <>
          <label>Chọn Gói dịch vụ (đã bao gồm sẵn Camera + Smartwatch)
            <select value={selectedPkgId} onChange={(e) => { setSelectedPkgId(e.target.value); setError(''); }}>
              {SERVICE_PACKAGES.map((pkg) => (
                <option key={pkg.id} value={pkg.id}>{pkg.name}</option>
              ))}
            </select>
          </label>
          <small className="muted">{chosenPkg.desc}</small>
        </>
      ) : (
        <div className="row between wrap" style={{ gap: 12 }}>
          <label style={{ flex: 1 }}>Số lượng Camera gắn thêm (0–8)
            <input
              type="number"
              min={0}
              max={8}
              value={cameraCount}
              onChange={(e) => { setCameraCount(e.target.value); setError(''); }}
            />
          </label>
          <label className="check" style={{ paddingTop: 18 }}>
            <input
              type="checkbox"
              checked={!hasWatch && includeWatch}
              disabled={hasWatch}
              onChange={(e) => { setIncludeWatch(e.target.checked); setError(''); }}
            />
            {hasWatch ? 'Đã có Smartwatch' : 'Gắn kèm 1 Smartwatch'}
          </label>
        </div>
      )}

      {safeCamCount > 0 && (
        <div className="stack" style={{ gap: 6, maxHeight: 180, overflowY: 'auto' }}>
          {Array.from({ length: safeCamCount }, (_, idx) => (
            <label key={idx}>Vị trí lắp đặt Camera {idx + 1}
              <input
                required
                value={rooms[idx] || ''}
                onChange={(e) => updateRoom(idx, e.target.value)}
              />
            </label>
          ))}
        </div>
      )}

      {error && <div className="form-msg">{error}</div>}
      <button type="submit" className="btn primary block big" disabled={busy}>
        {busy ? 'Đang random từ kho & liên kết...' : isPackageMode ? 'Kích hoạt Gói dịch vụ' : 'Xác nhận gắn thêm thiết bị'}
      </button>
    </form>
  );
}

export default function Devices() {
  const { match, setModal, notify } = useStore();
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
    cameras, inventory, loading, refreshLive, purchasePackage, cancelPackage,
    toggleCameraStatus, unlinkCamera, unlinkSmartwatch,
  } = useDeviceScope();

  const filteredCams = cameras.filter((c) => match(c.serialNumber, c.roomName, c.status, CAM_STATUS_LABEL[c.status]));
  const hasAnyDevice = Boolean(activeWatch) || cameras.length > 0;

  const handleCancelPackage = async () => {
    if (!window.confirm(`Hủy gói dịch vụ của ${activeElder?.fullName || 'hồ sơ này'} và thu hồi toàn bộ thiết bị về kho?`)) {
      return;
    }
    try {
      await cancelPackage(selectedElderId);
    } catch (err) {
      notify(err.message);
    }
  };

  return (
    <>
      <PageHead
        title="Quản lý & Liên kết Thiết bị"
        sub="Theo dõi kho 20 Camera / 20 Smartwatch cấp phát tự động theo gói, trạng thái lắp đặt và bảo trì"
      >
        <div className="row tight wrap">
          {inventory && (
            <Badge tone="teal">
              Kho sẵn: {inventory.inStockCameras}/{inventory.totalCameras} Cam · {inventory.inStockSmartwatches}/{inventory.totalSmartwatches} Watch
            </Badge>
          )}
          {hasAnyDevice ? (
            <>
              <Button
                variant="danger-soft"
                icon="cancel"
                className="lg"
                onClick={handleCancelPackage}
              >
                Hủy gói dịch vụ
              </Button>
              <Button
                variant="primary"
                icon="add_link"
                className="lg"
                onClick={() => setModal({
                  title: 'Gắn thêm thiết bị',
                  content: (
                    <PurchasePackageModal
                      mode="add"
                      elderId={selectedElderId}
                      elderName={activeElder?.fullName || selectedElderId}
                      hasWatch={Boolean(activeWatch)}
                      inventory={inventory}
                      onPurchase={purchasePackage}
                      onClose={() => setModal(null)}
                    />
                  ),
                })}
              >
                Gắn thêm thiết bị
              </Button>
            </>
          ) : (
            <Button
              variant="primary"
              icon="inventory_2"
              className="lg"
              onClick={() => setModal({
                title: 'Gói dịch vụ (Camera + Smartwatch)',
                content: (
                  <PurchasePackageModal
                    mode="package"
                    elderId={selectedElderId}
                    elderName={activeElder?.fullName || selectedElderId}
                    hasWatch={Boolean(activeWatch)}
                    inventory={inventory}
                    onPurchase={purchasePackage}
                    onClose={() => setModal(null)}
                  />
                ),
              })}
            >
              Gói dịch vụ
            </Button>
          )}
        </div>
      </PageHead>

      <ElderSelectorBar
        elders={elders}
        selectedElderId={selectedElderId}
        onChangeElder={setSelectedElderId}
        isLive={isLive}
        loading={loading}
        onRefresh={() => refreshLive(selectedElderId)}
        subtitle="Chọn hồ sơ người cao tuổi để quản lý danh sách Camera và đồng hồ liên kết"
      />

      <div className="grid-3">
        <section className="card stat">
          <div>
            <small>Camera đã gắn</small>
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
            <h2><Icon name="videocam" size={20} />Danh sách & Trạng thái Camera</h2>
            <Badge tone="teal">{filteredCams.length} Camera</Badge>
          </div>
          <Table head={['Mã Serial & Phòng', 'Phân luồng', 'Trạng thái', 'Thao tác']} empty="Hồ sơ này chưa gắn Camera.">
            {filteredCams.map((cam) => (
                <tr key={cam.id}>
                  <td><b>{cam.serialNumber}</b><small>{cam.roomName} · Lắp đặt: {fmtTime(cam.installedAt)}</small></td>
                  <td><small>App: {cam.sendToMobileEnabled ? 'Bật' : 'Tắt'} · Web: {cam.sendToWebEnabled ? 'Bật' : 'Tắt'}</small></td>
                  <td><Badge tone={CAM_STATUS_TONE[cam.status] || 'teal'}>{CAM_STATUS_LABEL[cam.status] || cam.status}</Badge></td>
                  <td>
                    <div className="row tight right">
                      <Button variant="outline" onClick={() => toggleCameraStatus(cam)}>
                        {CAM_ACTION_LABEL[cam.status] || 'Bảo trì'}
                      </Button>
                      {cam.status === 'MAINTENANCE' && (
                        <Button variant="danger-soft" onClick={() => unlinkCamera(cam)}>Gỡ</Button>
                      )}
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
              <div className="row right wrap">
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
