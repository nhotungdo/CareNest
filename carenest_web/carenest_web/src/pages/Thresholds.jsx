import { useEffect, useRef, useState } from 'react';
import { ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Button, Icon, PageHead } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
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

  const [hospitalCode, setHospitalCode] = useState('DEFAULT');
  const [hospitalName, setHospitalName] = useState('CareNest Medical Partner');
  const [shortLabel, setShortLabel] = useState('CareNest');
  const [wakeKeywordsText, setWakeKeywordsText] = useState('');
  const [sosAckSpeech, setSosAckSpeech] = useState('');
  const [measureMode, setMeasureMode] = useState('MILESTONES');
  const [intervalMinutes, setIntervalMinutes] = useState(30);
  const [milestonesText, setMilestonesText] = useState('07:00, 12:00, 18:00, 21:00');
  const [recheckDelaySec, setRecheckDelaySec] = useState(20);
  const [consecutiveCountToAlert, setConsecutiveCountToAlert] = useState(3);
  const [consecutiveWindowMinutes, setConsecutiveWindowMinutes] = useState(15);
  const [alertCooldownMinutes, setAlertCooldownMinutes] = useState(15);
  const [critMinHr, setCritMinHr] = useState(45);
  const [critMaxHr, setCritMaxHr] = useState(130);
  const [critMinSpo2, setCritMinSpo2] = useState(90);
  const [digestTimesText, setDigestTimesText] = useState('11:30, 20:00');
  const [quietEnabled, setQuietEnabled] = useState(true);
  const [quietStart, setQuietStart] = useState('22:00');
  const [quietEnd, setQuietEnd] = useState('06:30');
  const [policyMsg, setPolicyMsg] = useState('');
  const [digestData, setDigestData] = useState(null);

  useEffect(() => {
    if (!isLive || isModal || !selectedElderId) return;
    let cancelled = false;
    Promise.all([
      carenestApi.getElderMonitoringConfig(selectedElderId).catch(() => null),
      carenestApi.getVitalDigest(selectedElderId).catch(() => null),
    ]).then(([cfg, dig]) => {
      if (cancelled) return;
      if (cfg) {
        setHospitalCode(cfg.hospitalCode || 'DEFAULT');
        setHospitalName(cfg.hospitalName || 'CareNest');
        setShortLabel(cfg.shortLabel || 'CareNest');
        setWakeKeywordsText(Array.isArray(cfg.wakeKeywords) ? cfg.wakeKeywords.join(', ') : '');
        setSosAckSpeech(cfg.sosAckSpeech || '');
        setMeasureMode(cfg.measureMode || 'MILESTONES');
        setIntervalMinutes(cfg.intervalMinutes ?? 30);
        setMilestonesText(Array.isArray(cfg.milestones) ? cfg.milestones.join(', ') : '07:00, 12:00, 18:00, 21:00');
        setRecheckDelaySec(cfg.recheckDelaySec ?? 20);
        setConsecutiveCountToAlert(cfg.consecutiveCountToAlert ?? 3);
        setConsecutiveWindowMinutes(cfg.consecutiveWindowMinutes ?? 15);
        setAlertCooldownMinutes(cfg.alertCooldownMinutes ?? 15);
        setCritMinHr(cfg.criticalRange?.minHr ?? 45);
        setCritMaxHr(cfg.criticalRange?.maxHr ?? 130);
        setCritMinSpo2(cfg.criticalRange?.minSpo2 ?? 90);
        setDigestTimesText(Array.isArray(cfg.digestTimes) ? cfg.digestTimes.join(', ') : '11:30, 20:00');
        setQuietEnabled(cfg.quietHours?.enabled !== false);
        setQuietStart(cfg.quietHours?.start || '22:00');
        setQuietEnd(cfg.quietHours?.end || '06:30');
      }
      if (dig) setDigestData(dig);
    });
    return () => { cancelled = true; };
  }, [isLive, isModal, selectedElderId]);

  const saveHospitalPolicy = async (e) => {
    e.preventDefault();
    setPolicyMsg('');
    const splitCsv = (s) => String(s || '').split(',').map((x) => x.trim()).filter(Boolean);
    const code = (hospitalCode || 'DEFAULT').trim().toUpperCase();
    try {
      await carenestApi.upsertHospitalConfig(code, {
        hospitalName: hospitalName.trim() || code,
        shortLabel: shortLabel.trim() || hospitalName.trim() || code,
        wakeKeywords: splitCsv(wakeKeywordsText),
        sosAckSpeech: sosAckSpeech.trim() || undefined,
        measureMode,
        intervalMinutes: Number(intervalMinutes),
        milestones: splitCsv(milestonesText),
        recheckDelaySec: Number(recheckDelaySec),
        consecutiveCountToAlert: Number(consecutiveCountToAlert),
        consecutiveWindowMinutes: Number(consecutiveWindowMinutes),
        alertCooldownMinutes: Number(alertCooldownMinutes),
        warningRange: { minHr: null, maxHr: Number(maxHr), minSpo2: Number(critMinSpo2) + 1 },
        criticalRange: { minHr: Number(critMinHr), maxHr: Number(critMaxHr), minSpo2: Number(critMinSpo2) },
        digestTimes: splitCsv(digestTimesText),
        quietHours: { enabled: quietEnabled, start: quietStart, end: quietEnd },
      });
      if (selectedElderId) {
        await carenestApi.updateElderMonitoringConfig(selectedElderId, { hospitalCode: code });
      }
      setPolicyMsg(`Đã lưu cấu hình Bệnh viện "${shortLabel || code}" (từ khóa, lịch đo, ngưỡng Đỏ/Vàng, giờ yên tĩnh) & gắn cho bệnh nhân.`);
    } catch (err) {
      setPolicyMsg(err?.message || 'Không lưu được cấu hình Bệnh viện.');
    }
  };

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
                <h2><Icon name="description" size={20} />Chỉ số bệnh án</h2>
                <Badge tone={latestSheetMetrics.smartwatchSynced ? 'green' : 'teal'}>
                  {latestSheetMetrics.smartwatchSynced ? 'Đã đồng bộ Smartwatch' : 'Đọc từ Sheet (.xlsx)'}
                </Badge>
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
                    <small style={{ color: 'var(--muted)', display: 'block' }}>Ngưỡng an toàn</small>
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

      {!isModal && isLive && (
        <div className="grid-2" style={{ gap: 16, marginTop: 16 }}>
          <section className="card">
            <div className="card-head">
              <h2><Icon name="local_hospital" size={20} />Cấu hình Bệnh viện &amp; Lịch đo (Đa đối tác)</h2>
              <Badge tone="teal">{hospitalCode}</Badge>
            </div>
            <form className="form" style={{ marginTop: 10 }} onSubmit={saveHospitalPolicy}>
              <div className="grid-3" style={{ gap: 10 }}>
                <label>
                  Mã bệnh viện (Code)
                  <input value={hospitalCode} onChange={(e) => setHospitalCode(e.target.value)} placeholder="VD: BENH_VIEN_A" />
                </label>
                <label>
                  Tên hiển thị đầy đủ
                  <input value={hospitalName} onChange={(e) => setHospitalName(e.target.value)} />
                </label>
                <label>
                  Nhãn ngắn trên đồng hồ
                  <input value={shortLabel} onChange={(e) => setShortLabel(e.target.value)} />
                </label>
              </div>
              <label>
                Từ khóa gọi SOS riêng của Bệnh viện (phân cách dấu phẩy)
                <input
                  value={wakeKeywordsText}
                  onChange={(e) => setWakeKeywordsText(e.target.value)}
                  placeholder="VD: thu cuc oi, goi thu cuc (để trống nếu dùng mặc định)"
                />
              </label>
              <label>
                Câu đồng hồ đọc khi nhận SOS
                <input value={sosAckSpeech} onChange={(e) => setSosAckSpeech(e.target.value)} />
              </label>
              <div className="grid-3" style={{ gap: 10 }}>
                <label>
                  Chế độ lịch đo
                  <select value={measureMode} onChange={(e) => setMeasureMode(e.target.value)}>
                    <option value="MILESTONES">Theo mốc giờ cố định</option>
                    <option value="INTERVAL">Theo chu kỳ (phút)</option>
                  </select>
                </label>
                {measureMode === 'INTERVAL' ? (
                  <label>
                    Chu kỳ đo (phút)
                    <input type="number" min={1} max={1440} value={intervalMinutes} onChange={(e) => setIntervalMinutes(e.target.value)} />
                  </label>
                ) : (
                  <label>
                    Các mốc giờ đo
                    <input value={milestonesText} onChange={(e) => setMilestonesText(e.target.value)} />
                  </label>
                )}
                <label>
                  Chờ đo lại Vàng (giây)
                  <input type="number" min={5} max={120} value={recheckDelaySec} onChange={(e) => setRecheckDelaySec(e.target.value)} />
                </label>
              </div>
              <div className="grid-3" style={{ gap: 10 }}>
                <label>
                  Số lần Vàng liên tiếp
                  <input type="number" min={1} max={20} value={consecutiveCountToAlert} onChange={(e) => setConsecutiveCountToAlert(e.target.value)} />
                </label>
                <label>
                  Cửa sổ đếm Vàng (phút)
                  <input type="number" min={1} max={180} value={consecutiveWindowMinutes} onChange={(e) => setConsecutiveWindowMinutes(e.target.value)} />
                </label>
                <label>
                  Cooldown giữa 2 lần Vàng (phút)
                  <input type="number" min={1} max={180} value={alertCooldownMinutes} onChange={(e) => setAlertCooldownMinutes(e.target.value)} />
                </label>
              </div>
              <div className="grid-3" style={{ gap: 10 }}>
                <label>
                  Đỏ · Nhịp tim thấp (&lt;)
                  <input type="number" min={25} max={160} value={critMinHr} onChange={(e) => setCritMinHr(e.target.value)} />
                </label>
                <label>
                  Đỏ · Nhịp tim cao (&gt;)
                  <input type="number" min={70} max={250} value={critMaxHr} onChange={(e) => setCritMaxHr(e.target.value)} />
                </label>
                <label>
                  Đỏ · SpO2 nguy kịch (≤%)
                  <input type="number" min={60} max={98} value={critMinSpo2} onChange={(e) => setCritMinSpo2(e.target.value)} />
                </label>
              </div>
              <div className="grid-3" style={{ gap: 10 }}>
                <label>
                  Giờ gửi bản tin tổng hợp
                  <input value={digestTimesText} onChange={(e) => setDigestTimesText(e.target.value)} />
                </label>
                <label>
                  Giờ yên tĩnh (từ – đến)
                  <div className="row tight">
                    <input value={quietStart} onChange={(e) => setQuietStart(e.target.value)} style={{ width: '50%' }} />
                    <input value={quietEnd} onChange={(e) => setQuietEnd(e.target.value)} style={{ width: '50%' }} />
                  </div>
                </label>
                <label style={{ justifyContent: 'flex-end' }}>
                  <span>Bật giờ yên tĩnh</span>
                  <input type="checkbox" checked={quietEnabled} onChange={(e) => setQuietEnabled(e.target.checked)} style={{ width: 20, height: 20 }} />
                </label>
              </div>
              {policyMsg && <div className="info-box" style={{ fontSize: 13 }}>{policyMsg}</div>}
              <div className="row right">
                <Button type="submit" variant="primary" icon="save">Lưu cấu hình Bệnh viện</Button>
              </div>
            </form>
          </section>

          <section className="card">
            <div className="card-head">
              <h2><Icon name="summarize" size={20} />Bản tin tổng hợp định kỳ (Digest)</h2>
              {digestData && <Badge tone={digestData.suppressedByQuietHours ? 'orange' : 'green'}>
                {digestData.suppressedByQuietHours ? 'Đang giờ yên tĩnh' : `${digestData.sampleCount} mẫu`}
              </Badge>}
            </div>
            {digestData ? (
              <div className="stack" style={{ gap: 10, marginTop: 10 }}>
                <div className="info-box" style={{ fontSize: 13.5, lineHeight: 1.5 }}>{digestData.summaryText}</div>
                <div className="kv"><span>Nhịp tim TB / Min–Max</span><b>{digestData.avgHeartRate ?? '—'} bpm ({digestData.minHeartRate ?? '—'}–{digestData.maxHeartRate ?? '—'})</b></div>
                <div className="kv"><span>SpO2 TB / Thấp nhất</span><b>{digestData.avgSpo2 ?? '—'}% / {digestData.minSpo2 ?? '—'}%</b></div>
                <div className="kv"><span>Dao động nhẹ (Vàng) / Nguy kịch (Đỏ)</span><b>{digestData.mildAnomalyCount} / {digestData.criticalAnomalyCount}</b></div>
                <div className="kv"><span>TB hôm qua (đối chiếu)</span><b>{digestData.previousDayAvgHeartRate ?? '—'} bpm</b></div>
              </div>
            ) : (
              <p className="muted" style={{ marginTop: 10 }}>Chọn bệnh nhân để xem bản tin tổng hợp chỉ số gần nhất.</p>
            )}
          </section>
        </div>
      )}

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
