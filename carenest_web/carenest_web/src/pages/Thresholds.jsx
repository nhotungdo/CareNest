import { useEffect, useState } from 'react';
import { ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import { useDeviceScope } from '../data/useDeviceScope.js';
import { getAuthToken } from '../services/apiClient.js';

export default function Thresholds() {
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
    mockWatches, latestSheetMetrics, loading, refreshLive, updateThresholds,
  } = useDeviceScope();

  const [minHr, setMinHr] = useState(55);
  const [maxHr, setMaxHr] = useState(110);
  const [minSpo2, setMinSpo2] = useState(94);
  const [error, setError] = useState('');
  const [downloadingSheet, setDownloadingSheet] = useState(false);

  useEffect(() => {
    const timer = setTimeout(() => {
      if (activeWatch) {
        setMinHr(activeWatch.minHeartRateSetup);
        setMaxHr(activeWatch.maxHeartRateSetup);
        setMinSpo2(activeWatch.minSpo2Setup);
        setError('');
      } else if (latestSheetMetrics) {
        setMinHr(latestSheetMetrics.suggestedMinHeartRate ?? 55);
        setMaxHr(latestSheetMetrics.suggestedMaxHeartRate ?? 110);
        setMinSpo2(latestSheetMetrics.suggestedMinSpo2 ?? 94);
        setError('');
      }
    }, 0);
    return () => clearTimeout(timer);
  }, [activeWatch, latestSheetMetrics]);

  const applyDockerMetrics = async () => {
    if (!latestSheetMetrics) return;
    const minH = Number(latestSheetMetrics.suggestedMinHeartRate ?? 55);
    const maxH = Number(latestSheetMetrics.suggestedMaxHeartRate ?? 110);
    const spo2 = Number(latestSheetMetrics.suggestedMinSpo2 ?? 94);
    setMinHr(minH);
    setMaxHr(maxH);
    setMinSpo2(spo2);
    if (activeWatch) {
      try {
        await updateThresholds(activeWatch.id, minH, maxH, spo2);
      } catch (err) {
        setError(err.message);
      }
    }
  };

  const downloadDockerSheet = async () => {
    if (!latestSheetMetrics || !selectedElderId) return;
    setDownloadingSheet(true);
    setError('');
    try {
      const token = getAuthToken();
      const res = await fetch(
        `/api/v1/elders/${encodeURIComponent(selectedElderId)}/medical-records/${encodeURIComponent(latestSheetMetrics.recordId)}/sheet`,
        { headers: token ? { Authorization: `Bearer ${token}` } : {} },
      );
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `chi-so-benh-an-${latestSheetMetrics.recordId}.xlsx`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err?.message || 'Không thể tải file sheet từ Docker.');
    } finally {
      setDownloadingSheet(false);
    }
  };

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
      />

      <ElderSelectorBar
        elders={elders}
        selectedElderId={selectedElderId}
        onChangeElder={setSelectedElderId}
        isLive={isLive}
        loading={loading}
        onRefresh={() => refreshLive(selectedElderId)}
        subtitle="Chọn hồ sơ để xem và chỉnh sửa ngưỡng kích hoạt cảnh báo tự động"
      />

      {latestSheetMetrics && (
        <section className="card" style={{ marginBottom: 16 }}>
          <div className="card-head">
            <h2><Icon name="description" size={20} />Chỉ số bệnh án đồng bộ từ Docker (fake-gcs-server)</h2>
            <Badge tone={latestSheetMetrics.smartwatchSynced ? 'green' : 'teal'}>
              {latestSheetMetrics.smartwatchSynced ? 'Đã tự động đẩy vào Smartwatch' : 'Đọc từ file Sheet (.xlsx)'}
            </Badge>
          </div>
          <div className="row wrap" style={{ gap: 10, marginBottom: 10 }}>
            <Badge tone="teal">
              SpO2: {latestSheetMetrics.spo2 != null ? `${latestSheetMetrics.spo2}%` : 'Chưa ghi nhận'}
            </Badge>
            <Badge tone="teal">
              Nhịp tim: {latestSheetMetrics.heartRate != null ? `${latestSheetMetrics.heartRate} lần/phút` : 'Chưa ghi nhận'}
            </Badge>
            <Badge tone="teal">
              Mạch: {latestSheetMetrics.pulse != null ? `${latestSheetMetrics.pulse} lần/phút` : 'Chưa ghi nhận'}
            </Badge>
            <Badge tone="purple">
              Ngưỡng đề xuất: {latestSheetMetrics.suggestedMinHeartRate}–{latestSheetMetrics.suggestedMaxHeartRate} bpm · SpO2 &gt;= {latestSheetMetrics.suggestedMinSpo2}%
            </Badge>
          </div>
          <small style={{ display: 'block', marginBottom: 10 }}>
            Tệp gốc: <b>{latestSheetMetrics.originalFileName}</b> · Sheet Docker: <code>{latestSheetMetrics.sheetObjectKey}</code>
            {latestSheetMetrics.patientName ? ` · Bệnh nhân: ${latestSheetMetrics.patientName}` : ''}
            {latestSheetMetrics.diagnosis ? ` · Chẩn đoán: ${latestSheetMetrics.diagnosis}` : ''}
          </small>
          <div className="row wrap" style={{ gap: 8 }}>
            <Button variant="primary" onClick={applyDockerMetrics} disabled={!activeWatch}>
              {activeWatch ? 'Áp dụng ngưỡng từ Sheet Docker' : 'Chưa gắn Smartwatch'}
            </Button>
            <Button variant="outline" icon="download" onClick={downloadDockerSheet} disabled={downloadingSheet}>
              {downloadingSheet ? 'Đang tải...' : 'Tải Sheet (.xlsx)'}
            </Button>
          </div>
        </section>
      )}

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
              <label>Nhịp tim thấp (bpm)
                <input type="number" value={minHr} onChange={(e) => setMinHr(e.target.value)} />
              </label>
              <label>Nhịp tim cao (bpm)
                <input type="number" value={maxHr} onChange={(e) => setMaxHr(e.target.value)} />
              </label>
              <label>SpO2 (%)
                <input type="number" value={minSpo2} onChange={(e) => setMinSpo2(e.target.value)} />
              </label>
            </div>

            {error && <div className="form-msg" role="alert">{error}</div>}

            <div className="row right">
              <button type="submit" className="btn primary lg" disabled={!activeWatch}>Lưu ngưỡng sức khỏe</button>
            </div>
          </form>
        </section>

        <section className="card flush">
          <div className="card-head pad">
            <h2><Icon name="tune" size={20} />Bảng ngưỡng đang áp dụng</h2>
            <Badge tone="purple">Theo từng hồ sơ</Badge>
          </div>
          <Table head={['Người cao tuổi', 'Đồng hồ', 'Nhịp tim an toàn', 'Ngưỡng SpO2', 'Chọn']} empty="Chưa có Smartwatch nào đang cấu hình.">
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
