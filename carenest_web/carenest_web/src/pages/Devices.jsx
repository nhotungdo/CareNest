import { useCallback, useEffect, useMemo, useState } from 'react';
import AdminDeviceManagement from './AdminDeviceManagement.jsx';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { fmtTime, useDeviceScope } from '../data/useDeviceScope.js';
import { useStore } from '../store.jsx';

function ElderDeviceModal({
  elder,
  initialWatch,
  isLive,
  actions,
  onChanged,
  onClose,
}) {
  const { notify } = useStore();
  const [watch, setWatch] = useState(initialWatch || null);
  const [loading, setLoading] = useState(false);

  const reloadDetail = useCallback(async () => {
    if (!isLive) return;
    setLoading(true);
    try {
      const watchRes = await carenestApi.listSmartwatches(elder.id, 0, 5);
      setWatch(watchRes?.items?.[0] || null);
    } catch (err) {
      notify(err?.message || 'Không thể tải thiết bị của người dùng.');
    } finally {
      setLoading(false);
    }
  }, [elder.id, isLive, notify]);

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
    if (!window.confirm(`Thu hồi Smartwatch đang gắn của ${elder.fullName} về lại kho?`)) {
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

  const hasAnyDevice = Boolean(watch);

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
          Hồ sơ chưa có Smartwatch. Hệ thống sẽ tự động khớp thiết bị từ kho khi gia đình đăng ký và thanh toán gói dịch vụ trên ứng dụng Mobile.
        </div>
      )}

      <div className="grid-2" style={{ gap: 10 }}>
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

      <section className="card">
        <div className="card-head">
          <h2><Icon name="watch" size={20} />Smartwatch đang liên kết</h2>
          {watch
            ? <Badge tone={watch.isConnected ? 'green' : 'red'}>{watch.isConnected ? 'Đang kết nối' : 'Mất kết nối'}</Badge>
            : <Badge tone="orange">Chưa gắn</Badge>}
        </div>
        {loading ? (
          <p className="muted">Đang tải thông tin đồng hồ...</p>
        ) : watch ? (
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
  );
}

export default function Devices() {
  const { match, setModal, mockWatches, setElders } = useStore();
  const {
    isLive, elders, cancelPackage, unlinkSmartwatch,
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
          const watchRes = await carenestApi.listSmartwatches(elder.id, 0, 5).catch(() => null);
          const w = watchRes?.items?.[0] || null;
          return [elder.id, { watch: w }];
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
      const watch = isLive
        ? (deviceMap[elder.id]?.watch || null)
        : (mockWatches.find((w) => w.elderId === elder.id) || null);
      const hasDevice = Boolean(watch);
      return { elder, watch, hasDevice };
    });
  }, [elders, isLive, deviceMap, mockWatches]);

  const filteredRows = useMemo(() => {
    return rows.filter(({ elder, watch, hasDevice }) => {
      if (linkFilter === 'LINKED' && !hasDevice) return false;
      if (linkFilter === 'UNLINKED' && hasDevice) return false;
      return match(
        elder.fullName,
        elder.id,
        elder.homeAddress || '',
        elder.phone || '',
        elder.localEmergencyPhone || '',
        watch?.serialNumber || ''
      );
    });
  }, [rows, linkFilter, match]);

  const openElderDevicesModal = ({ elder, watch }) => {
    setModal({
      title: `Liên kết & Giám sát Smartwatch · ${elder.fullName}`,
      className: 'modal-devices',
      hideFooter: true,
      content: (
        <ElderDeviceModal
          key={`devices-${elder.id}`}
          elder={elder}
          initialWatch={watch}
          isLive={isLive}
          actions={{
            cancelPackage,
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
        title="Liên kết & Giám sát Smartwatch AI"
        sub="Danh sách người dùng, liên kết Smartwatch AI và trạng thái kết nối"
      />

      {tabBar}

      <div className="card flush">
        <div className="card-head pad" style={{ flexWrap: 'wrap', gap: 10 }}>
          <h2>Danh sách người dùng &amp; Smartwatch liên kết ({filteredRows.length})</h2>
          <div className="row" style={{ gap: 8 }}>
            <select
              className="compact-select"
              value={linkFilter}
              onChange={(e) => setLinkFilter(e.target.value)}
              aria-label="Lọc trạng thái liên kết thiết bị"
            >
              <option value="ALL">Tất cả trạng thái</option>
              <option value="LINKED">Đã gắn Smartwatch</option>
              <option value="UNLINKED">Chưa gắn Smartwatch</option>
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
            'Smartwatch',
            'Trạng thái',
            'Thao tác',
          ]}
          empty={listLoading ? 'Đang tải danh sách người dùng & thiết bị...' : 'Không có hồ sơ người dùng phù hợp.'}
        >
          {filteredRows.map((row) => {
            const { elder, watch, hasDevice } = row;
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
