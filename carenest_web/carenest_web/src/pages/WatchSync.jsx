import { useEffect, useState } from 'react';
import { ConnectionStatusAction, ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import { fmtTime, useDeviceScope } from '../data/useDeviceScope.js';
import { useStore } from '../store.jsx';

function fmtClock() {
  return new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
}

export default function WatchSync() {
  const { match, notify } = useStore();
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeWatch,
    vitals, vitalAlerts, loading, refreshLive, toggleWatchConnection, syncVitalSigns,
  } = useDeviceScope();

  const [simHr, setSimHr] = useState(76);
  const [simSpo2, setSimSpo2] = useState(97);
  const [simBattery, setSimBattery] = useState(88);
  const [syncError, setSyncError] = useState('');
  const [autoSync, setAutoSync] = useState(false);
  const [lastResult, setLastResult] = useState(null);

  useEffect(() => {
    if (activeWatch) {
      setSimBattery(activeWatch.batteryPercent);
    }
    setSyncError('');
    setLastResult(null);
  }, [activeWatch?.id]);

  const runSync = async (override = null) => {
    setSyncError('');
    if (!activeWatch) {
      setSyncError('Hồ sơ này chưa liên kết Smartwatch.');
      setAutoSync(false);
      return;
    }

    const hr = Number(override?.hr ?? simHr);
    const spo2 = Number(override?.spo2 ?? simSpo2);
    const bat = Number(override?.bat ?? simBattery);

    try {
      const result = await syncVitalSigns(activeWatch, hr, spo2, bat);
      setLastResult({ ...result, heartRate: hr, spo2 });
      notify(result.alertTriggered
        ? `Phát hiện vượt ngưỡng (${hr} bpm · ${spo2}%)! Đã gửi cảnh báo tới trạm trực Staff.`
        : `Đồng bộ thành công: ${hr} bpm · ${spo2}%`);
    } catch (err) {
      setSyncError(err.message);
      if (String(err.message).toLowerCase().includes('ngắt') || String(err.message).toLowerCase().includes('disconnected')) {
        setAutoSync(false);
      }
    }
  };

  useEffect(() => {
    if (!autoSync) return undefined;
    const timer = setInterval(() => {
      const nextHr = Math.max(45, Math.min(140, Number(simHr) + Math.floor(Math.random() * 5) - 2));
      setSimHr(nextHr);
      runSync({ hr: nextHr });
    }, 5000);
    return () => clearInterval(timer);
  }, [autoSync, activeWatch?.id, activeWatch?.isConnected, isLive, simHr, simSpo2, simBattery]);

  const filteredVitals = vitals.filter((v) => match(v.heartRate, v.spo2, v.isViolated ? 'vượt ngưỡng' : 'bình thường'));
  const liveViolated = activeWatch
    ? (Number(simHr) < activeWatch.minHeartRateSetup || Number(simHr) > activeWatch.maxHeartRateSetup || Number(simSpo2) < activeWatch.minSpo2Setup)
    : false;

  return (
    <>
      <PageHead
        title="Đồng hồ AI & Đồng bộ Chỉ số Sinh tồn"
        sub="Mô phỏng mặt đồng hồ CareWatch AI thu thập nhịp tim, SpO2, đồng bộ định kỳ và kích hoạt cảnh báo vượt ngưỡng"
      >
        <div className="row tight">
          <ConnectionStatusAction isLive={isLive} onConnected={() => refreshLive(selectedElderId)} />
          {activeWatch && (
            <Button
              variant={activeWatch.isConnected ? 'warn' : 'primary'}
              className="lg"
              onClick={() => { setAutoSync(false); toggleWatchConnection(activeWatch, Number(simBattery)); }}
            >
              {activeWatch.isConnected ? 'Ngắt kết nối đồng hồ' : 'Kết nối lại đồng hồ'}
            </Button>
          )}
        </div>
      </PageHead>

      <ElderSelectorBar
        elders={elders}
        selectedElderId={selectedElderId}
        onChangeElder={(id) => { setAutoSync(false); setSelectedElderId(id); }}
        isLive={isLive}
        loading={loading}
        onRefresh={() => refreshLive(selectedElderId)}
        subtitle={activeWatch
          ? `Ngưỡng đang áp dụng: ${activeWatch.minHeartRateSetup}–${activeWatch.maxHeartRateSetup} bpm · SpO2 >= ${activeWatch.minSpo2Setup}%`
          : 'Hồ sơ hiện chưa có đồng hồ để đồng bộ'}
      />

      <div className="watch-grid">
        <section className="card watch-sim-card">
          <div className="card-head">
            <h2><Icon name="watch" size={20} />CareWatch AI</h2>
            <Badge tone={activeWatch?.isConnected ? (autoSync ? 'green' : 'teal') : 'red'}>
              {activeWatch?.isConnected ? (autoSync ? 'Background Sync 5s' : 'Đang kết nối') : 'Mất kết nối'}
            </Badge>
          </div>

          <div className="watch-stage">
            <div className={`watch-face ${!activeWatch?.isConnected ? 'offline' : liveViolated ? 'alert' : ''}`}>
              <div className="watch-top">
                <span className="watch-brand">CareNest · Chỉ số của cụ</span>
                <span className="watch-meta">{fmtClock()} · Pin {simBattery}%</span>
              </div>
              <div className="watch-metric">
                <span><span className="dot pink">♥</span> Nhịp tim</span>
                <strong className="hr-val">{simHr} <small>bpm</small></strong>
              </div>
              <div className="watch-metric">
                <span><span className="dot sky">💧</span> SpO2</span>
                <strong className="spo2-val">{simSpo2}%</strong>
              </div>
              <div className="watch-foot">
                <small>{activeWatch?.isConnected ? 'Nói "Tôi khó chịu" hoặc bấm đồng bộ' : 'Đồng hồ đang ngoại tuyến'}</small>
                <button type="button" className="watch-sos" onClick={() => runSync()}>
                  {autoSync ? 'Đang chạy Background Sync' : 'Đồng bộ ngay'}
                </button>
              </div>
            </div>
          </div>
        </section>

        <section className="card">
          <div className="card-head">
            <h2><Icon name="sensors" size={20} />Đo & Đồng bộ định kỳ</h2>
            <Badge tone={liveViolated ? 'red' : 'green'}>{liveViolated ? 'Vượt ngưỡng an toàn' : 'Trong ngưỡng an toàn'}</Badge>
          </div>

          <div className="form">
            <div className="grid-3">
              <label>Nhịp tim (bpm)<input type="number" value={simHr} onChange={(e) => setSimHr(e.target.value)} /></label>
              <label>Chỉ số SpO2 (%)<input type="number" value={simSpo2} onChange={(e) => setSimSpo2(e.target.value)} /></label>
              <label>Pin thiết bị (%)<input type="number" min="0" max="100" value={simBattery} onChange={(e) => setSimBattery(e.target.value)} /></label>
            </div>

            <div className="preset-grid">
              <Button variant="tint" onClick={() => { setSimHr(76); setSimSpo2(98); setSyncError(''); }}>Bình thường (76 / 98%)</Button>
              <Button variant="danger-soft" onClick={() => { setSimHr(128); setSimSpo2(95); setSyncError(''); }}>Nhịp tim cao (128 bpm)</Button>
              <Button variant="warn" onClick={() => { setSimHr(88); setSimSpo2(89); setSyncError(''); }}>Tụt SpO2 (89%)</Button>
              <Button variant="ghost" onClick={() => { setSimHr(350); setSimSpo2(105); }}>Dữ liệu lỗi (350 bpm)</Button>
            </div>

            {syncError && <div className="form-msg" role="alert">{syncError}</div>}

            {lastResult && !syncError && (
              <div className={`info-box ${lastResult.isViolated ? 'danger-text' : 'ok-text'}`}>
                {lastResult.isViolated
                  ? `Đã ghi nhận chỉ số VI PHẠM (${lastResult.heartRate} bpm · ${lastResult.spo2}%) và tự động đẩy cảnh báo tới trạm trực Staff.`
                  : `Đã lưu chỉ số bình thường (${lastResult.heartRate} bpm · ${lastResult.spo2}%).`}
              </div>
            )}

            <div className="action-grid">
              <Button variant="primary" icon="sync" className="lg" onClick={() => runSync()}>Đồng bộ 1 lần</Button>
              <Button
                variant={autoSync ? 'danger' : 'outline'}
                icon={autoSync ? 'stop_circle' : 'autorenew'}
                className="lg"
                onClick={() => setAutoSync((v) => !v)}
              >
                {autoSync ? 'Dừng Background Sync' : 'Bật Background Sync (5s)'}
              </Button>
            </div>
          </div>
        </section>
      </div>

      <div className="grid-2 start">
        <section className="card flush">
          <div className="card-head pad">
            <h2><Icon name="ecg_heart" size={20} />Lịch sử chỉ số sinh tồn đã đồng bộ</h2>
            <Badge tone="teal">{filteredVitals.length} bản ghi</Badge>
          </div>
          <Table head={['Thời gian đo', 'Nhịp tim', 'SpO2', 'Đánh giá']} empty="Chưa có bản ghi sinh tồn nào.">
            {filteredVitals.map((v) => (
              <tr key={v.id}>
                <td><small>{fmtTime(v.measuredAt)}</small></td>
                <td><b>{v.heartRate} bpm</b></td>
                <td><b>{v.spo2}%</b></td>
                <td><Badge tone={v.isViolated ? 'red' : 'green'}>{v.isViolated ? 'Vượt ngưỡng' : 'Bình thường'}</Badge></td>
              </tr>
            ))}
          </Table>
        </section>

        <section className="card flush">
          <div className="card-head pad">
            <h2><Icon name="notifications_active" size={20} />Cảnh báo vượt ngưỡng phát sinh</h2>
            <Badge tone={vitalAlerts.length ? 'red' : 'green'}>{vitalAlerts.length} cảnh báo</Badge>
          </div>
          <Table head={['Nguồn kích hoạt', 'Trạng thái', 'Thời gian']} empty="Chưa có cảnh báo vượt ngưỡng phát sinh.">
            {vitalAlerts.map((a) => (
              <tr key={a.id}>
                <td><b>Cảnh báo vượt ngưỡng đồng hồ</b><small>Mã: {String(a.id).slice(0, 8)}...</small></td>
                <td><Badge tone={a.alertStatus === 'NEW' ? 'red' : 'green'}>{a.alertStatus}</Badge></td>
                <td><small>{fmtTime(a.createdAt)}</small></td>
              </tr>
            ))}
          </Table>
        </section>
      </div>
    </>
  );
}
