import { useEffect, useRef, useState } from 'react';
import { ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Button, Icon, PageHead } from '../components/ui.jsx';
import { useDeviceScope } from '../data/useDeviceScope.js';

export default function Thresholds({ elderId = '', hideElderSelector = false, isModal = false, onClose = null } = {}) {
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
    latestSheetMetrics, loading, refreshLive, updateThresholds,
  } = useDeviceScope();

  useEffect(() => {
    if (elderId && selectedElderId !== elderId) {
      setSelectedElderId(elderId);
    }
  }, [elderId, selectedElderId, setSelectedElderId]);

  const [minHr, setMinHr] = useState(50);
  const [maxHr, setMaxHr] = useState(100);
  const [minSpo2, setMinSpo2] = useState(94);
  const [error, setError] = useState('');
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
      {!isModal && (
        <PageHead
          title="Cấu hình ngưỡng sức khỏe"
          sub="Tự động lấy ngưỡng an toàn từ hồ sơ bệnh lý của người cao tuổi và đồng bộ lên đồng hồ"
        />
      )}

      {!hideElderSelector && (
        <ElderSelectorBar
          elders={elders}
          selectedElderId={selectedElderId}
          onChangeElder={setSelectedElderId}
          isLive={isLive}
          loading={loading}
          onRefresh={() => refreshLive(selectedElderId)}
          subtitle="Chọn hồ sơ để xem và chỉnh sửa ngưỡng kích hoạt cảnh báo tự động"
        />
      )}

      <div
        className={!isModal && latestSheetMetrics ? 'grid-2' : ''}
        style={
          isModal
            ? { display: 'grid', gap: 10, minWidth: 0 }
            : (latestSheetMetrics ? { alignItems: 'stretch', gap: 16 } : undefined)
        }
      >
        {latestSheetMetrics && (
          <section
            className="card"
            style={{
              height: isModal ? 'auto' : '100%',
              display: 'flex',
              flexDirection: 'column',
              justifyContent: 'space-between',
              marginBottom: 0,
              minWidth: 0,
              boxShadow: isModal ? 'none' : undefined,
              padding: isModal ? '10px 12px' : undefined,
            }}
          >
            <div style={{ minWidth: 0 }}>
              <div className="card-head" style={isModal ? { marginBottom: 6 } : undefined}>
                <h2><Icon name="description" size={20} />Chỉ số bệnh án từ Docker</h2>
                <Badge tone={latestSheetMetrics.smartwatchSynced ? 'green' : 'teal'}>
                  {latestSheetMetrics.smartwatchSynced ? 'Đã đồng bộ Smartwatch' : 'Đọc từ Sheet (.xlsx)'}
                </Badge>
              </div>

              <div className="setting" style={{ paddingTop: 0, paddingBottom: isModal ? 8 : undefined }}>
                <div style={{ minWidth: 0 }}>
                  <b style={{ wordBreak: 'break-word' }}>{latestSheetMetrics.originalFileName || 'Hồ sơ bệnh án (.pdf)'}</b>
                </div>
              </div>

              <div
                style={{
                  background: '#f8fafc',
                  border: '1px solid var(--line, #e2e8f0)',
                  borderRadius: 12,
                  padding: isModal ? '8px 10px' : 12,
                  marginTop: isModal ? 8 : 12,
                  display: 'grid',
                  gap: 8,
                  minWidth: 0,
                }}
              >
                <div className="row between wrap" style={{ gap: 8, minWidth: 0 }}>
                  <b style={{ fontSize: 13 }}>
                    <Icon name="clinical_notes" size={16} /> Thông tin trích xuất từ bệnh án
                  </b>
                  {latestSheetMetrics.cardiovascularNote && (
                    <span
                      className={`badge ${latestSheetMetrics.cardiovascularHistory ? 'orange' : 'teal'}`}
                      style={{
                        whiteSpace: 'normal',
                        flexShrink: 1,
                        maxWidth: '100%',
                        borderRadius: 10,
                        padding: '2px 9px',
                        lineHeight: 1.35,
                      }}
                    >
                      {latestSheetMetrics.cardiovascularNote}
                    </span>
                  )}
                </div>

                <div className="grid-3" style={{ gap: 8, minWidth: 0 }}>
                  <div style={{ background: '#fff', border: '1px solid var(--line, #e2e8f0)', borderRadius: 8, padding: '6px 10px', minWidth: 0 }}>
                    <small style={{ color: 'var(--muted)', display: 'block' }}>Nhịp tim (Mạch)</small>
                    <b style={{ fontSize: 13 }}>
                      {(latestSheetMetrics.averageHeartRate ?? latestSheetMetrics.heartRate) != null
                        ? `${latestSheetMetrics.averageHeartRate ?? latestSheetMetrics.heartRate} bpm`
                        : 'Chưa ghi nhận'}
                    </b>
                  </div>
                  <div style={{ background: '#fff', border: '1px solid var(--line, #e2e8f0)', borderRadius: 8, padding: '6px 10px', minWidth: 0 }}>
                    <small style={{ color: 'var(--muted)', display: 'block' }}>SpO2 ghi nhận</small>
                    <b style={{ fontSize: 13 }}>
                      {latestSheetMetrics.spo2 != null ? `${latestSheetMetrics.spo2}%` : 'Chưa ghi nhận'}
                    </b>
                  </div>
                  <div style={{ background: '#fff', border: '1px solid var(--line, #e2e8f0)', borderRadius: 8, padding: '6px 10px', minWidth: 0 }}>
                    <small style={{ color: 'var(--muted)', display: 'block' }}>Ngưỡng đề xuất</small>
                    <b style={{ fontSize: 13, color: '#0f766e' }}>
                      {latestSheetMetrics.suggestedMinHeartRate ?? 50}–{latestSheetMetrics.suggestedMaxHeartRate ?? 100} · ≥{latestSheetMetrics.suggestedMinSpo2 ?? 94}%
                    </b>
                  </div>
                </div>
              </div>
            </div>
          </section>
        )}

        <section
          className="card"
          style={{
            height: isModal ? 'auto' : '100%',
            display: 'flex',
            flexDirection: 'column',
            justifyContent: 'space-between',
            marginBottom: 0,
            minWidth: 0,
            maxWidth: isModal || latestSheetMetrics ? 'none' : 760,
            boxShadow: isModal ? 'none' : undefined,
            padding: isModal ? '10px 12px' : undefined,
          }}
        >
          <div>
            <div className="card-head">
              <h2><Icon name="monitor_heart" size={20} />Thiết lập ngưỡng an toàn</h2>
              <Badge tone={activeWatch ? 'green' : 'orange'}>
                {activeWatch ? 'Đang kích hoạt' : 'Chưa gắn đồng hồ'}
              </Badge>
            </div>

            <div className="setting" style={{ paddingTop: 0 }}>
              <div>
                <b>{activeElder?.fullName || 'Chưa chọn người cao tuổi'}</b>
                <small>Mã đồng hồ: {activeWatch?.serialNumber || 'Chưa gắn Smartwatch'}</small>
              </div>
              {activeWatch && (
                <Badge tone="teal">{activeWatch.serialNumber}</Badge>
              )}
            </div>

            <form id="threshold-sync-form" className="form" style={{ marginTop: 12 }} onSubmit={submit}>
              <div className="grid-3" style={{ gap: 10 }}>
                <label>
                  Nhịp tim thấp (bpm)
                  <input type="number" min={30} max={200} value={minHr} onChange={(e) => setMinHr(e.target.value)} />
                </label>
                <label>
                  Nhịp tim cao (bpm)
                  <input type="number" min={40} max={250} value={maxHr} onChange={(e) => setMaxHr(e.target.value)} />
                </label>
                <label>
                  SpO2 tối thiểu (%)
                  <input type="number" min={70} max={100} value={minSpo2} onChange={(e) => setMinSpo2(e.target.value)} />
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
            </form>
          </div>

          {!isModal && (
            <div className="row wrap" style={{ gap: 8, marginTop: 14, justifyContent: 'flex-end', alignItems: 'center' }}>
              <button type="submit" form="threshold-sync-form" className="btn primary" disabled={!activeWatch}>
                <Icon name="save" size={16} />Lưu &amp; đồng bộ đồng hồ
              </button>
            </div>
          )}
        </section>
      </div>

      {isModal && (
        <div
          className="row wrap"
          style={{ gap: 10, marginTop: 14, justifyContent: 'space-between', alignItems: 'center' }}
        >
          {onClose ? (
            <Button variant="outline" onClick={onClose}>
              Đóng
            </Button>
          ) : <span />}
          <button type="submit" form="threshold-sync-form" className="btn primary" disabled={!activeWatch}>
            <Icon name="save" size={16} />Lưu &amp; đồng bộ đồng hồ
          </button>
        </div>
      )}
    </>
  );
}
