import { useEffect, useRef, useState } from 'react';
import { ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Button, Icon, PageHead } from '../components/ui.jsx';
import { useDeviceScope } from '../data/useDeviceScope.js';
import { getAuthToken } from '../services/apiClient.js';

export default function Thresholds() {
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
    latestSheetMetrics, loading, refreshLive, updateThresholds,
  } = useDeviceScope();

  const [minHr, setMinHr] = useState(50);
  const [maxHr, setMaxHr] = useState(100);
  const [minSpo2, setMinSpo2] = useState(94);
  const [error, setError] = useState('');
  const [downloadingSheet, setDownloadingSheet] = useState(false);
  const [savedBanner, setSavedBanner] = useState('');
  const initializedWatchRef = useRef('');

  useEffect(() => {
    if (!activeElder) return undefined;
    const scopeKey = `${activeElder.id}:${latestSheetMetrics?.recordId || 'none'}`;
    const timer = setTimeout(() => {
      if (initializedWatchRef.current !== scopeKey) {
        initializedWatchRef.current = scopeKey;
        setError('');
        setSavedBanner('');
      }
      if (latestSheetMetrics) {
        setMinHr(latestSheetMetrics.suggestedMinHeartRate ?? 50);
        setMaxHr(latestSheetMetrics.suggestedMaxHeartRate ?? 100);
        setMinSpo2(latestSheetMetrics.suggestedMinSpo2 ?? 94);
      } else {
        setMinHr(50);
        setMaxHr(100);
        setMinSpo2(94);
      }
    }, 0);
    return () => clearTimeout(timer);
  }, [activeElder, latestSheetMetrics]);

  const applyDockerMetrics = async () => {
    if (!latestSheetMetrics) return;
    const minH = Number(latestSheetMetrics.suggestedMinHeartRate ?? 50);
    const maxH = Number(latestSheetMetrics.suggestedMaxHeartRate ?? 100);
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
      setSavedBanner(`Đã lưu và tự động đồng bộ ngưỡng (${minH}–${maxH} bpm, SpO2 >= ${spo2}%) lên đồng hồ ${activeWatch.serialNumber}.`);
    } catch (err) {
      setError(err.message);
    }
  };

  return (
    <>
      <PageHead
        title="Cấu hình"
        sub="Tự động lấy ngưỡng an toàn từ hồ sơ bệnh lý của người cao tuổi và đồng bộ lên đồng hồ"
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
              Nhịp tim (Mạch): {(latestSheetMetrics.averageHeartRate ?? latestSheetMetrics.heartRate) != null
                ? `${latestSheetMetrics.averageHeartRate ?? latestSheetMetrics.heartRate} bpm`
                : 'Chưa ghi nhận'}
            </Badge>
            <Badge tone="purple">
              Nhịp tim thấp: {latestSheetMetrics.suggestedMinHeartRate ?? 50} bpm
            </Badge>
            <Badge tone="purple">
              Nhịp tim cao: {latestSheetMetrics.suggestedMaxHeartRate ?? 100} bpm
            </Badge>
            <Badge tone="purple">
              Ngưỡng SpO2: &gt;= {latestSheetMetrics.suggestedMinSpo2 ?? 94}%
            </Badge>
            {latestSheetMetrics.cardiovascularNote && (
              <Badge tone={latestSheetMetrics.cardiovascularHistory ? 'orange' : 'teal'}>
                {latestSheetMetrics.cardiovascularNote}
              </Badge>
            )}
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
            {savedBanner && (
              <div
                style={{
                  padding: '10px 12px',
                  borderRadius: 10,
                  background: '#f0fdfa',
                  border: '1px solid #99f6e4',
                  color: '#0f766e',
                  fontSize: 13,
                  fontWeight: 600,
                }}
              >
                {savedBanner}
              </div>
            )}

            <div className="row end wrap" style={{ gap: 8 }}>
              <button type="submit" className="btn primary lg" disabled={!activeWatch}>Lưu & đồng bộ đồng hồ</button>
            </div>
          </form>
        </section>

        <section className="card">
          <div className="card-head">
            <h2><Icon name="badge" size={20} />Hồ sơ lý lịch người cao tuổi</h2>
            <Badge tone="teal">
              {activeWatch?.serialNumber || activeElder?.smartwatchSerial || 'Chưa gắn đồng hồ'}
            </Badge>
          </div>

          {!activeElder ? (
            <div className="empty">Chưa có hồ sơ người cao tuổi nào.</div>
          ) : (() => {
            const autoMinHr = latestSheetMetrics?.suggestedMinHeartRate ?? 50;
            const autoMaxHr = latestSheetMetrics?.suggestedMaxHeartRate ?? 100;
            const autoMinSpo2 = latestSheetMetrics?.suggestedMinSpo2 ?? 94;
            return (
              <div style={{ display: 'grid', gap: 10 }}>
                <div
                  style={{
                    display: 'grid',
                    gridTemplateColumns: 'repeat(auto-fit, minmax(170px, 1fr))',
                    gap: 10,
                    padding: 12,
                    borderRadius: 12,
                    background: '#f8fafc',
                    border: '1px solid var(--border-subtle)',
                    fontSize: 13,
                  }}
                >
                  <div>
                    <small style={{ color: 'var(--text-muted)' }}>Họ tên</small>
                    <div><b>{activeElder.fullName}</b></div>
                  </div>
                  <div>
                    <small style={{ color: 'var(--text-muted)' }}>ID đồng hồ</small>
                    <div><b>{activeWatch?.serialNumber || activeElder.smartwatchSerial || 'Chưa gắn'}</b></div>
                  </div>
                  <div>
                    <small style={{ color: 'var(--text-muted)' }}>
                      {latestSheetMetrics ? 'Mức ngưỡng từ Sheet Docker' : 'Mức ngưỡng mặc định'}
                    </small>
                    <div>
                      <b>
                        {autoMinHr}–{autoMaxHr} bpm · SpO2 &gt;= {autoMinSpo2}%
                      </b>
                    </div>
                  </div>
                  <div>
                    <small style={{ color: 'var(--text-muted)' }}>Người thân gửi hồ sơ</small>
                    <div>
                      <b>{activeElder.familyMemberName || activeElder.guardianName || 'Tự đăng ký'}</b>
                      {(activeElder.familyMemberPhone || activeElder.guardianPhone) && (
                        <div><small>{activeElder.familyMemberPhone || activeElder.guardianPhone}</small></div>
                      )}
                    </div>
                  </div>
                  {activeElder.homeAddress && (
                    <div style={{ gridColumn: '1 / -1' }}>
                      <small style={{ color: 'var(--text-muted)' }}>Địa chỉ</small>
                      <div><b>{activeElder.homeAddress}</b></div>
                    </div>
                  )}
                </div>

                <div
                  style={{
                    padding: 12,
                    borderRadius: 12,
                    background: '#fffbeb',
                    border: '1px solid #fde68a',
                    fontSize: 13,
                  }}
                >
                  <small style={{ color: '#92400e', fontWeight: 700 }}>Bệnh lý & tiền sử tim mạch trong hồ sơ</small>
                  <div style={{ marginTop: 4, color: '#78350f', fontWeight: 600 }}>
                    {activeElder.medicalHistoryNotes?.trim() || 'Chưa ghi nhận bệnh lý nền trong hồ sơ'}
                  </div>
                  {latestSheetMetrics?.cardiovascularNote && (
                    <div style={{ marginTop: 6, color: '#b45309', fontSize: 12, fontWeight: 600 }}>
                      Ghi nhận từ Sheet Docker: {latestSheetMetrics.cardiovascularNote}
                    </div>
                  )}
                </div>
              </div>
            );
          })()}
        </section>
      </div>
    </>
  );
}
