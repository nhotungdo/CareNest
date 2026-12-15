import { useEffect, useRef, useState } from 'react';
import { ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Icon, PageHead } from '../components/ui.jsx';
import { useDeviceScope } from '../data/useDeviceScope.js';
import { getAuthToken } from '../services/apiClient.js';

function deriveThresholdsFromMedicalNotes(medicalHistoryNotes) {
  const notes = (medicalHistoryNotes || '').toLowerCase();
  if (/tim|mạch|loạn nhịp|suy tim|đột quỵ/.test(notes)) {
    return {
      minH: 55,
      maxH: 100,
      spo2: 95,
      reason: 'tim mạch / nguy cơ đột quỵ',
    };
  }
  if (/phổi|hen|hô hấp|copd|khó thở/.test(notes)) {
    return {
      minH: 55,
      maxH: 110,
      spo2: 92,
      reason: 'hô hấp / phổi',
    };
  }
  if (/huyết áp|tiểu đường/.test(notes)) {
    return {
      minH: 52,
      maxH: 105,
      spo2: 94,
      reason: 'huyết áp / tiểu đường',
    };
  }
  return {
    minH: 50,
    maxH: 110,
    spo2: 94,
    reason: 'tiêu chuẩn hồ sơ',
  };
}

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
  const [savedBanner, setSavedBanner] = useState('');
  const initializedWatchRef = useRef('');

  useEffect(() => {
    if (!activeElder) return undefined;
    const scopeKey = `${activeElder.id}:${activeWatch?.id || 'none'}`;
    const timer = setTimeout(() => {
      if (initializedWatchRef.current !== scopeKey) {
        initializedWatchRef.current = scopeKey;
        setError('');
        setSavedBanner('');
      }
      if (activeWatch) {
        setMinHr(activeWatch.minHeartRateSetup);
        setMaxHr(activeWatch.maxHeartRateSetup);
        setMinSpo2(activeWatch.minSpo2Setup);
      } else if (latestSheetMetrics) {
        setMinHr(latestSheetMetrics.suggestedMinHeartRate ?? 55);
        setMaxHr(latestSheetMetrics.suggestedMaxHeartRate ?? 110);
        setMinSpo2(latestSheetMetrics.suggestedMinSpo2 ?? 94);
      } else {
        setMinHr(55);
        setMaxHr(110);
        setMinSpo2(94);
      }
    }, 0);
    return () => clearTimeout(timer);
  }, [activeElder, activeWatch, latestSheetMetrics]);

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

  const suggestByMedicalNotes = () => {
    const derived = deriveThresholdsFromMedicalNotes(activeElder?.medicalHistoryNotes);
    setMinHr(derived.minH);
    setMaxHr(derived.maxH);
    setMinSpo2(derived.spo2);
    setSavedBanner(`Đã lấy cấu hình từ bệnh lý (${derived.reason}: ${derived.minH}–${derived.maxH} bpm, SpO2 >= ${derived.spo2}%). Bấm Lưu & đồng bộ đồng hồ để áp dụng.`);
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

            <div className="row between wrap" style={{ gap: 8 }}>
              <button
                type="button"
                className="btn outline"
                onClick={suggestByMedicalNotes}
                disabled={!activeElder}
              >
                Lấy thông tin từ bệnh lý
              </button>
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
            const profileThresholds = deriveThresholdsFromMedicalNotes(activeElder.medicalHistoryNotes);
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
                    <small style={{ color: 'var(--text-muted)' }}>Mức cấu hình theo hồ sơ</small>
                    <div>
                      <b>
                        {profileThresholds.minH}–{profileThresholds.maxH} bpm · SpO2 &gt;= {profileThresholds.spo2}%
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
                  <small style={{ color: '#92400e', fontWeight: 700 }}>Bệnh lý trong hồ sơ</small>
                  <div style={{ marginTop: 4, color: '#78350f', fontWeight: 600 }}>
                    {activeElder.medicalHistoryNotes?.trim() || 'Chưa ghi nhận bệnh lý nền trong hồ sơ'}
                  </div>
                </div>
              </div>
            );
          })()}
        </section>
      </div>
    </>
  );
}
