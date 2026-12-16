import { useCallback, useEffect, useMemo, useState } from 'react';
import AdminDeviceManagement from './AdminDeviceManagement.jsx';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { CAM_ACTION_LABEL, CAM_NEXT_STATUS, CAM_STATUS_LABEL, fmtTime, useDeviceScope } from '../data/useDeviceScope.js';
import { useStore } from '../store.jsx';

const CAM_STATUS_TONE = { ONLINE: 'green', OFFLINE: 'red', MAINTENANCE: 'orange' };

function ElderDeviceModal({
  elder,
  initialCameras,
  initialWatch,
  isLive,
  actions,
  onChanged,
  onClose,
}) {
  const { notify } = useStore();
  const [cameras, setCameras] = useState(initialCameras || []);
  const [watch, setWatch] = useState(initialWatch || null);
  const [loading, setLoading] = useState(false);

  const reloadDetail = useCallback(async () => {
    if (!isLive) return;
    setLoading(true);
    try {
      const [camRes, watchRes] = await Promise.all([
        carenestApi.listCameras(elder.id, 0, 50),
        carenestApi.listSmartwatches(elder.id, 0, 5),
      ]);
      setCameras(camRes?.items || []);
      setWatch(watchRes?.items?.[0] || null);
    } catch (err) {
      notify(err?.message || 'Không thể tải thiết bị của người dùng.');
    } finally {
      setLoading(false);
    }
  }, [elder.id, isLive, notify]);

  const handleToggleCamera = async (cam) => {
    await actions.toggleCameraStatus(cam);
    if (isLive) {
      await reloadDetail();
    } else {
      const nextStatus = CAM_NEXT_STATUS[cam.status] || 'ONLINE';
      setCameras((prev) => prev.map((c) => (c.id === cam.id ? { ...c, status: nextStatus } : c)));
    }
    onChanged();
  };

  const handleUnlinkCamera = async (cam) => {
    await actions.unlinkCamera(cam);
    if (isLive) {
      await reloadDetail();
    } else {
      setCameras((prev) => prev.filter((c) => c.id !== cam.id));
    }
    onChanged();
  };

  const handleUnlinkWatch = async (w) => {
    await actions.unlinkSmartwatch(w);
    if (isLive) {
      await reloadDetail();
    } else {
      setWatch(null);
    }
    onChanged();
  };

  const handleRecallAll = async () => {
    if (!window.confirm(`Thu hồi toàn bộ thiết bị đang gắn của ${elder.fullName} về lại kho?`)) {
      return;
    }
    try {
      await actions.cancelPackage(elder.id);
      await reloadDetail();
      onChanged();
    } catch (err) {
      notify(err?.message || 'Không thể thu hồi thiết bị.');
    }
  };

  const hasAnyDevice = Boolean(watch) || cameras.length > 0;

  return (
    <div className="stack" style={{ gap: 10 }}>
      <div className="row between wrap" style={{ gap: 8 }}>
        <div>
          <small style={{ display: 'block', opacity: 0.75 }}>
            {elder.homeAddress || 'Chưa cập nhật địa chỉ'} · {elder.localEmergencyPhone || elder.phone || '—'}
          </small>
        </div>
        <div className="row tight wrap">
          {hasAnyDevice && (
            <Button variant="danger-soft" icon="undo" onClick={handleRecallAll}>
              Thu hồi thiết bị về kho
            </Button>
          )}
          <Button variant="outline" onClick={onClose}>Đóng</Button>
        </div>
      </div>

      {!hasAnyDevice && (
        <div className="info-box" style={{ fontSize: 13 }}>
          Hồ sơ chưa có thiết bị. Hệ thống sẽ tự động khớp thiết bị từ kho khi gia đình đăng ký và thanh toán gói dịch vụ trên ứng dụng Mobile.
        </div>
      )}

      <div className="grid-3" style={{ gap: 10 }}>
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
            <strong style={{ fontSize: 18 }}>{watch ? watch.serialNumber : 'Chưa liên kết'}</strong>
            <small className={watch?.isConnected ? 'ok-text' : 'danger-text'}>
              {watch ? (watch.isConnected ? 'Đang kết nối' : 'Mất kết nối') : 'Chưa gắn đồng hồ'}
            </small>
          </div>
          <span className="square lg green"><Icon name="watch" size={22} /></span>
        </section>
        <section className="card stat">
          <div>
            <small>Mức pin & Lần sync cuối</small>
            <strong>{watch ? `${watch.batteryPercent}%` : '—'}</strong>
            <small>{watch ? fmtTime(watch.lastSyncAt) : 'Chưa có dữ liệu'}</small>
          </div>
          <span className="square lg purple"><Icon name="battery_5_bar" size={22} /></span>
        </section>
      </div>

      <div className="modal-devices-split">
        <section className="card flush">
          <div className="card-head pad">
            <h2><Icon name="videocam" size={20} />Danh sách & Trạng thái Camera</h2>
            <Badge tone="teal">{cameras.length} Camera</Badge>
          </div>
          <Table head={['Mã Serial & Phòng', 'Phân luồng', 'Trạng thái', 'Thao tác']} empty={loading ? 'Đang tải...' : 'Hồ sơ này chưa gắn Camera.'}>
            {cameras.map((cam) => (
              <tr key={cam.id}>
                <td>
                  <b>{cam.serialNumber}</b>
                  <small style={{ display: 'block' }}>{cam.roomName} · {fmtTime(cam.installedAt)}</small>
                </td>
                <td><small>App: {cam.sendToMobileEnabled ? 'Bật' : 'Tắt'} · Web: {cam.sendToWebEnabled ? 'Bật' : 'Tắt'}</small></td>
                <td><Badge tone={CAM_STATUS_TONE[cam.status] || 'teal'}>{CAM_STATUS_LABEL[cam.status] || cam.status}</Badge></td>
                <td>
                  <div className="row tight right">
                    <Button variant="outline" onClick={() => handleToggleCamera(cam)}>
                      {CAM_ACTION_LABEL[cam.status] || 'Bảo trì'}
                    </Button>
                    {cam.status === 'MAINTENANCE' && (
                      <Button variant="danger-soft" onClick={() => handleUnlinkCamera(cam)}>Gỡ</Button>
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
            {watch
              ? <Badge tone={watch.isConnected ? 'green' : 'red'}>{watch.isConnected ? 'Đang kết nối' : 'Mất kết nối'}</Badge>
              : <Badge tone="orange">Chưa gắn</Badge>}
          </div>
          {watch ? (
            <div className="stack" style={{ gap: 8 }}>
              <div className="kv"><span>Mã Serial đồng hồ</span><b>{watch.serialNumber}</b></div>
              <div className="kv"><span>Người cao tuổi sử dụng</span><b>{elder.fullName}</b></div>
              <div className="kv"><span>Mức pin hiện tại</span><b><Badge tone={watch.batteryPercent <= 20 ? 'red' : 'teal'}>{watch.batteryPercent}%</Badge></b></div>
              <div className="kv"><span>Lần đồng bộ gần nhất</span><b>{fmtTime(watch.lastSyncAt)}</b></div>
              <div className="row right wrap" style={{ marginTop: 4 }}>
                <Button variant="danger-soft" onClick={() => handleUnlinkWatch(watch)}>
                  Gỡ liên kết Smartwatch
                </Button>
              </div>
            </div>
          ) : (
            <p className="muted">Hồ sơ {elder.fullName} chưa gắn Smartwatch.</p>
          )}
        </section>
      </div>
    </div>
  );
}

export default function Devices() {
  const { match, setModal, mockCameras, mockWatches, setElders } = useStore();
  const {
    isLive, elders, cancelPackage,
    toggleCameraStatus, unlinkCamera, unlinkSmartwatch,
  } = useDeviceScope();

  const [deviceMap, setDeviceMap] = useState({});
  const [listLoading, setListLoading] = useState(false);
  const [linkFilter, setLinkFilter] = useState('ALL');
  const [activeTab, setActiveTab] = useState('inventory');

  const loadAllElderDevices = useCallback(async () => {
    if (!isLive) return;
    setListLoading(true);
    try {
      const elderPage = await carenestApi.listElders(0, 50);
      const elderItems = elderPage?.items || [];
      if (elderItems.length > 0) setElders(elderItems);

      const entries = await Promise.all(
        elderItems.map(async (elder) => {
          const [camRes, watchRes] = await Promise.allSettled([
            carenestApi.listCameras(elder.id, 0, 50),
            carenestApi.listSmartwatches(elder.id, 0, 5),
          ]);
          const cams = camRes.status === 'fulfilled' ? (camRes.value?.items || []) : [];
          const w = watchRes.status === 'fulfilled' ? (watchRes.value?.items?.[0] || null) : null;
          return [elder.id, { cameras: cams, watch: w }];
        })
      );
      setDeviceMap(Object.fromEntries(entries));
    } finally {
      setListLoading(false);
    }
  }, [isLive, setElders]);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadAllElderDevices();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadAllElderDevices]);

  const rows = useMemo(() => {
    return elders.map((elder) => {
      const cameras = isLive
        ? (deviceMap[elder.id]?.cameras || [])
        : mockCameras.filter((c) => c.elderId === elder.id);
      const watch = isLive
        ? (deviceMap[elder.id]?.watch || null)
        : (mockWatches.find((w) => w.elderId === elder.id) || null);
      const hasDevice = cameras.length > 0 || Boolean(watch);
      return { elder, cameras, watch, hasDevice };
    });
  }, [elders, isLive, deviceMap, mockCameras, mockWatches]);

  const filteredRows = useMemo(() => {
    return rows.filter(({ elder, cameras, watch, hasDevice }) => {
      if (linkFilter === 'LINKED' && !hasDevice) return false;
      if (linkFilter === 'UNLINKED' && hasDevice) return false;
      return match(
        elder.fullName,
        elder.id,
        elder.homeAddress || '',
        elder.phone || '',
        elder.localEmergencyPhone || '',
        cameras.map((c) => `${c.serialNumber} ${c.roomName}`).join(' '),
        watch?.serialNumber || ''
      );
    });
  }, [rows, linkFilter, match]);

  const openElderDevicesModal = ({ elder, cameras, watch }) => {
    setModal({
      title: `Liên kết & Giám sát Thiết bị · ${elder.fullName}`,
      className: 'modal-devices',
      hideFooter: true,
      content: (
        <ElderDeviceModal
          key={`devices-${elder.id}`}
          elder={elder}
          initialCameras={cameras}
          initialWatch={watch}
          isLive={isLive}
          actions={{
            cancelPackage,
            toggleCameraStatus,
            unlinkCamera,
            unlinkSmartwatch,
          }}
          onChanged={loadAllElderDevices}
          onClose={() => setModal(null)}
        />
      ),
    });
  };

  const tabBar = (
    <div className="row wrap" style={{ gap: 8, marginBottom: 16 }}>
      <Button
        variant={activeTab === 'inventory' ? 'primary' : 'outline'}
        icon="inventory_2"
        onClick={() => setActiveTab('inventory')}
      >
        Kho thiết bị &amp; Nhập/Xuất Excel
      </Button>
      <Button
        variant={activeTab === 'elders' ? 'primary' : 'outline'}
        icon="devices"
        onClick={() => {
          setActiveTab('elders');
          loadAllElderDevices();
        }}
      >
        Liên kết theo Người cao tuổi ({rows.length})
      </Button>
    </div>
  );

  if (activeTab === 'inventory') {
    return <AdminDeviceManagement tabBar={tabBar} />;
  }

  return (
    <>
      <PageHead
        title="Liên kết & Giám sát Thiết bị"
        sub="Danh sách người dùng, liên kết Camera AI & Smartwatch AI theo phòng và trạng thái vận hành"
      />

      {tabBar}

      <div className="card flush">
        <div className="card-head pad" style={{ flexWrap: 'wrap', gap: 10 }}>
          <h2>Danh sách người dùng &amp; Thiết bị liên kết ({filteredRows.length})</h2>
          <div className="row" style={{ gap: 8 }}>
            <select
              className="compact-select"
              value={linkFilter}
              onChange={(e) => setLinkFilter(e.target.value)}
              aria-label="Lọc trạng thái liên kết thiết bị"
            >
              <option value="ALL">Tất cả trạng thái</option>
              <option value="LINKED">Đã gắn thiết bị</option>
              <option value="UNLINKED">Chưa gắn thiết bị</option>
            </select>
            <Button variant="soft" icon="refresh" disabled={listLoading} onClick={loadAllElderDevices}>
              {listLoading ? 'Đang tải...' : 'Làm mới'}
            </Button>
          </div>
        </div>

        <Table
          head={[
            'Người cao tuổi',
            'Địa chỉ & SĐT',
            'Camera đã gắn',
            'Smartwatch',
            'Trạng thái',
            'Thao tác',
          ]}
          empty={listLoading ? 'Đang tải danh sách người dùng & thiết bị...' : 'Không có hồ sơ người dùng phù hợp.'}
        >
          {filteredRows.map((row) => {
            const { elder, cameras, watch, hasDevice } = row;
            const onlineCount = cameras.filter((c) => c.status === 'ONLINE').length;
            return (
              <tr key={elder.id}>
                <td>
                  <b>{elder.fullName}</b>
                </td>
                <td>
                  <div>{elder.homeAddress || '—'}</div>
                  <small style={{ display: 'block', opacity: 0.7 }}>{elder.localEmergencyPhone || elder.phone || '—'}</small>
                </td>
                <td>
                  {cameras.length > 0 ? (
                    <div className="stack" style={{ gap: 4 }}>
                      <Badge tone={onlineCount > 0 ? 'teal' : 'orange'}>
                        {cameras.length} Camera ({onlineCount} Online)
                      </Badge>
                      <small>{cameras.map((c) => c.serialNumber).join(', ')}</small>
                    </div>
                  ) : (
                    <small>Chưa gắn</small>
                  )}
                </td>
                <td>
                  {watch ? (
                    <div>
                      <b>{watch.serialNumber}</b>
                      <small style={{ display: 'block', opacity: 0.75 }}>
                        {watch.isConnected ? 'Đang kết nối' : 'Mất kết nối'} · Pin {watch.batteryPercent}%
                      </small>
                    </div>
                  ) : (
                    <small>Chưa gắn</small>
                  )}
                </td>
                <td>
                  <Badge tone={hasDevice ? 'green' : 'orange'}>
                    {hasDevice ? 'Đã liên kết' : 'Chưa có thiết bị'}
                  </Badge>
                </td>
                <td>
                  <Button
                    variant="soft"
                    icon="devices"
                    onClick={() => openElderDevicesModal(row)}
                  >
                    Quản lý thiết bị
                  </Button>
                </td>
              </tr>
            );
          })}
        </Table>
      </div>
    </>
  );
}
