import { useEffect, useState } from 'react';
import { ConnectionStatusAction, ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import { useDeviceScope } from '../data/useDeviceScope.js';

export default function Thresholds() {
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
    mockWatches, loading, refreshLive, updateThresholds,
  } = useDeviceScope();

  const [minHr, setMinHr] = useState(55);
  const [maxHr, setMaxHr] = useState(110);
  const [minSpo2, setMinSpo2] = useState(94);
  const [error, setError] = useState('');

  useEffect(() => {
    if (activeWatch) {
      setMinHr(activeWatch.minHeartRateSetup);
      setMaxHr(activeWatch.maxHeartRateSetup);
      setMinSpo2(activeWatch.minSpo2Setup);
      setError('');
    }
  }, [activeWatch?.id, activeWatch?.minHeartRateSetup, activeWatch?.maxHeartRateSetup, activeWatch?.minSpo2Setup]);

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    if (!activeWatch) return setError('Hồ sơ người cao tuổi này chưa gắn Smartwatch.');

    const minH = Number(minHr);
    const maxH = Number(maxHr);
    const spo2 = Number(minSpo2);

    if (!Number.isInteger(minH) || minH < 30 || minH > 200) {
      return setError('Nhịp tim tối thiểu phải là số nguyên trong khoảng 30 – 200 bpm.');
    }
    if (!Number.isInteger(maxH) || maxH < 40 || maxH > 250) {
      return setError('Nhịp tim tối đa phải là số nguyên trong khoảng 40 – 250 bpm.');
    }
    if (minH >= maxH) {
      return setError('Giá trị không hợp lệ: Nhịp tim tối thiểu phải nhỏ hơn Nhịp tim tối đa.');
    }
    if (!Number.isInteger(spo2) || spo2 < 70 || spo2 > 100) {
      return setError('Ngưỡng SpO2 tối thiểu phải là số nguyên trong khoảng 70% – 100%.');
    }

    try {
      await updateThresholds(activeWatch.id, minH, maxH, spo2);
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <>
      <PageHead
        title="Cấu hình Ngưỡng Cảnh báo Sức khỏe"
        sub="Thiết lập giới hạn nhịp tim và nồng độ oxy máu (SpO2) an toàn theo từng hồ sơ người cao tuổi"
      >
        <ConnectionStatusAction isLive={isLive} onConnected={() => refreshLive(selectedElderId)} />
      </PageHead>

      <ElderSelectorBar
        elders={elders}
        selectedElderId={selectedElderId}
        onChangeElder={setSelectedElderId}
        isLive={isLive}
        loading={loading}
        onRefresh={() => refreshLive(selectedElderId)}
        subtitle="Chọn hồ sơ để xem và chỉnh sửa ngưỡng kích hoạt cảnh báo tự động"
      />

      <div className="grid-2 start">
        <section className="card">
          <div className="card-head">
            <h2><Icon name="monitor_heart" size={20} />Thiết lập ngưỡng an toàn</h2>
            {activeWatch
              ? <Badge tone="teal">{activeElder?.fullName} · {activeWatch.serialNumber}</Badge>
              : <Badge tone="orange">Chưa gắn đồng hồ</Badge>}
          </div>

          <form className="form" onSubmit={submit}>
            <div className="grid-3">
              <label>Nhịp tim min (bpm)
                <input type="number" value={minHr} onChange={(e) => setMinHr(e.target.value)} />
              </label>
              <label>Nhịp tim max (bpm)
                <input type="number" value={maxHr} onChange={(e) => setMaxHr(e.target.value)} />
              </label>
              <label>SpO2 tối thiểu (%)
                <input type="number" value={minSpo2} onChange={(e) => setMinSpo2(e.target.value)} />
              </label>
            </div>

            <div className="info-box">
              Quy tắc kích hoạt: Hệ thống sẽ tự động báo động khi nhịp tim <b>&lt; {minHr}</b> hoặc <b>&gt; {maxHr} bpm</b>, hoặc khi chỉ số SpO2 <b>&lt; {minSpo2}%</b>.
            </div>

            {error && <div className="form-msg" role="alert">{error}</div>}

            <div className="row between wrap">
              <Button variant="soft" onClick={() => { setMinHr(50); setMaxHr(110); setMinSpo2(94); setError(''); }}>
                Khôi phục mặc định (50 / 110 / 94)
              </Button>
              <button type="submit" className="btn primary lg" disabled={!activeWatch}>Lưu ngưỡng sức khỏe</button>
            </div>
          </form>
        </section>

        <section className="card flush">
          <div className="card-head pad">
            <h2><Icon name="tune" size={20} />Bảng ngưỡng đang áp dụng</h2>
            <Badge tone="purple">Theo từng hồ sơ</Badge>
          </div>
          <Table head={['Người cao tuổi', 'Đồng hồ', 'Nhịp tim an toàn', 'SpO2 tối thiểu', 'Chọn']} empty="Chưa có Smartwatch nào đang cấu hình.">
            {elders.map((elder) => {
              const w = elder.id === selectedElderId
                ? activeWatch
                : (!isLive ? mockWatches.find((item) => item.elderId === elder.id) : null);
              const emptyText = isLive && elder.id !== selectedElderId ? 'Bấm Cấu hình để tải' : 'Chưa gắn';
              return (
                <tr key={elder.id}>
                  <td><b>{elder.fullName}</b></td>
                  <td><small>{w ? w.serialNumber : emptyText}</small></td>
                  <td>{w ? `${w.minHeartRateSetup} – ${w.maxHeartRateSetup} bpm` : '—'}</td>
                  <td>{w ? `>= ${w.minSpo2Setup}%` : '—'}</td>
                  <td>
                    <Button variant={elder.id === selectedElderId ? 'primary' : 'outline'} onClick={() => setSelectedElderId(elder.id)}>
                      {elder.id === selectedElderId ? 'Đang chọn' : 'Cấu hình'}
                    </Button>
                  </td>
                </tr>
              );
            })}
          </Table>
        </section>
      </div>
    </>
  );
}
