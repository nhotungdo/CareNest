import { useCallback, useEffect, useMemo, useState } from 'react';
import { ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Icon, PageHead } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { useDeviceScope } from '../data/useDeviceScope.js';

function toLocalIso(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

function formatDateTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  });
}

function SingleVitalChart({ title, unit, points, valueKey, minScale, maxScale, ticks, color, warnCheck, thresholdLow, thresholdHigh }) {
  const ordered = useMemo(() => [...points].reverse(), [points]);
  const width = 560;
  const height = 220;
  const padLeft = 46;
  const padRight = 18;
  const padTop = 18;
  const padBottom = 22;
  const plotW = width - padLeft - padRight;
  const plotH = height - padTop - padBottom;

  const yFor = (val) => {
    const norm = Math.max(0, Math.min(1, (val - minScale) / (maxScale - minScale)));
    return padTop + plotH - norm * plotH;
  };

  const pathD = useMemo(() => {
    const valid = ordered
      .map((p, idx) => ({ idx, v: Number(p[valueKey]) }))
      .filter((x) => Number.isFinite(x.v) && x.v > 0);
    if (valid.length === 0) return '';
    return valid
      .map((pt, i) => {
        const x = ordered.length === 1 ? padLeft + plotW / 2 : padLeft + (pt.idx / (ordered.length - 1)) * plotW;
        const y = yFor(pt.v);
        return `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`;
      })
      .join(' ');
  }, [ordered, valueKey, plotW, plotH, minScale, maxScale]);

  return (
    <div className="panel" style={{ marginBottom: 0 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        <h3 style={{ margin: 0, fontSize: 15 }}>{title}</h3>
        <span style={{ fontSize: 12, color: 'var(--muted)' }}>{unit}</span>
      </div>
      <div style={{ width: '100%', overflowX: 'auto' }}>
        <svg viewBox={`0 0 ${width} ${height}`} style={{ width: '100%', minWidth: 320, height: 220, display: 'block' }}>
          {ticks.map((t) => {
            const y = yFor(t);
            return (
              <g key={t}>
                <line x1={padLeft} y1={y} x2={width - padRight} y2={y} stroke="#e2e8f0" strokeDasharray="4 4" />
                <text x={padLeft - 8} y={y + 4} textAnchor="end" fontSize="11" fill="#64748b">
                  {t}
                </text>
              </g>
            );
          })}
          {thresholdLow != null && (
            <line
              x1={padLeft}
              y1={yFor(thresholdLow)}
              x2={width - padRight}
              y2={yFor(thresholdLow)}
              stroke="#f59e0b"
              strokeWidth="1.2"
              strokeDasharray="6 4"
            />
          )}
          {thresholdHigh != null && (
            <line
              x1={padLeft}
              y1={yFor(thresholdHigh)}
              x2={width - padRight}
              y2={yFor(thresholdHigh)}
              stroke="#f59e0b"
              strokeWidth="1.2"
              strokeDasharray="6 4"
            />
          )}
          {pathD && <path d={pathD} fill="none" stroke={color} strokeWidth="2.5" strokeLinecap="round" />}
          {ordered.map((p, idx) => {
            const val = Number(p[valueKey]);
            if (!Number.isFinite(val) || val <= 0) return null;
            const x = ordered.length === 1 ? padLeft + plotW / 2 : padLeft + (idx / (ordered.length - 1)) * plotW;
            const y = yFor(val);
            const warn = warnCheck(val);
            return (
              <circle
                key={p.id || idx}
                cx={x}
                cy={y}
                r={warn ? 4.8 : 3.2}
                fill={warn ? '#b91c1c' : color}
              >
                <title>{`${val} ${unit} (${formatDateTime(p.measuredAt)})`}</title>
              </circle>
            );
          })}
        </svg>
      </div>
    </div>
  );
}

function VitalTrendSvg({ points, hrLow, hrHigh, spo2Min }) {
  return (
    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: 16 }}>
      <SingleVitalChart
        title="Biểu đồ Nhịp tim"
        unit="bpm"
        points={points}
        valueKey="heartRate"
        minScale={0}
        maxScale={150}
        ticks={[0, 30, 60, 90, 120, 150]}
        color="#dc2626"
        warnCheck={(v) => v < hrLow || v > hrHigh}
        thresholdLow={hrLow}
        thresholdHigh={hrHigh}
      />
      <SingleVitalChart
        title="Biểu đồ Oxy máu (SpO2)"
        unit="%"
        points={points}
        valueKey="spo2"
        minScale={70}
        maxScale={100}
        ticks={[70, 80, 90, 100]}
        color="#0f766e"
        warnCheck={(v) => v < spo2Min}
        thresholdLow={spo2Min}
      />
    </div>
  );
}

export default function VitalsHistory() {
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
  } = useDeviceScope();

  const [range, setRange] = useState('7d');
  const [records, setRecords] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const hrLow = Number(activeWatch?.minHeartRateSetup ?? activeWatch?.hrLowThreshold ?? 50);
  const hrHigh = Number(activeWatch?.maxHeartRateSetup ?? activeWatch?.hrHighThreshold ?? 120);
  const spo2Min = Number(activeWatch?.minSpo2Setup ?? activeWatch?.spo2MinThreshold ?? 92);

  const loadVitals = useCallback(async () => {
    if (!isLive || !selectedElderId) {
      setRecords([]);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const now = new Date();
      const from = new Date(now);
      if (range === 'today') {
        from.setHours(0, 0, 0, 0);
      } else if (range === '30d') {
        from.setDate(now.getDate() - 30);
      } else {
        from.setDate(now.getDate() - 7);
      }
      const page = await carenestApi.listVitalRecords(selectedElderId, 0, 100, {
        from: toLocalIso(from),
        to: toLocalIso(now),
      });
      setRecords(Array.isArray(page?.items) ? page.items : []);
    } catch (err) {
      setError(err?.message || 'Không tải được lịch sử sinh hiệu');
    } finally {
      setLoading(false);
    }
  }, [isLive, selectedElderId, range]);

  useEffect(() => {
    loadVitals();
  }, [loadVitals]);

  const stats = useMemo(() => {
    const hrs = records.map((r) => Number(r.heartRate)).filter((n) => Number.isFinite(n) && n > 0);
    const spo2s = records.map((r) => Number(r.spo2)).filter((n) => Number.isFinite(n) && n > 0);
    const abnormalCount = records.filter((r) => {
      const hr = Number(r.heartRate);
      const sp = Number(r.spo2);
      return Boolean(r.isViolated || r.isAbnormal) || (Number.isFinite(hr) && (hr < hrLow || hr > hrHigh)) || (Number.isFinite(sp) && sp < spo2Min);
    }).length;
    return {
      latest: records[0] || null,
      avgHr: hrs.length ? Math.round(hrs.reduce((a, b) => a + b, 0) / hrs.length) : '—',
      minHr: hrs.length ? Math.min(...hrs) : '—',
      maxHr: hrs.length ? Math.max(...hrs) : '—',
      avgSpo2: spo2s.length ? `${Math.round(spo2s.reduce((a, b) => a + b, 0) / spo2s.length)}%` : '—',
      abnormalCount,
    };
  }, [records, hrLow, hrHigh, spo2Min]);

  return (
    <>
      <PageHead
        title="Lịch sử Sinh hiệu & Biểu đồ (UC-14)"
        sub={`Theo dõi nhịp tim, SpO2 và xu hướng vượt ngưỡng cho ${activeElder?.fullName || 'Người cao tuổi'}`}
      >
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          {[
            ['today', 'Hôm nay'],
            ['7d', '7 ngày'],
            ['30d', '30 ngày'],
          ].map(([val, label]) => (
            <button
              key={val}
              type="button"
              className={range === val ? 'btn primary' : 'btn soft'}
              onClick={() => setRange(val)}
            >
              {label}
            </button>
          ))}
          <button type="button" className="btn soft" onClick={loadVitals} disabled={loading}>
            <Icon name="refresh" /> {loading ? 'Đang tải...' : 'Làm mới'}
          </button>
        </div>
      </PageHead>

      <ElderSelectorBar
        elders={elders}
        selectedElderId={selectedElderId}
        onChangeElder={setSelectedElderId}
        isLive={isLive}
        loading={loading}
        onRefresh={loadVitals}
        subtitle={`Ngưỡng hiện tại: ${hrLow}–${hrHigh} bpm · SpO2 ≥ ${spo2Min}%`}
      />

      {error && (
        <div className="panel" style={{ borderColor: '#fecaca', background: '#fef2f2', color: '#b91c1c', marginBottom: 14 }}>
          {error}
        </div>
      )}

      <div className="grid-4" style={{ marginBottom: 16 }}>
        <div className="card stat">
          <div>
            <small>Nhịp tim mới nhất</small>
            <strong>{stats.latest?.heartRate ?? '—'} bpm</strong>
            <small>Ngưỡng: {hrLow}–{hrHigh} bpm</small>
          </div>
          <span className="square red"><Icon name="favorite" /></span>
        </div>
        <div className="card stat">
          <div>
            <small>SpO2 mới nhất</small>
            <strong>{stats.latest?.spo2 != null ? `${stats.latest.spo2}%` : '—'}</strong>
            <small>Ngưỡng tối thiểu: {spo2Min}%</small>
          </div>
          <span className="square teal"><Icon name="water_drop" /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Trung bình kỳ</small>
            <strong>{stats.avgHr} bpm</strong>
            <small>Dao động {stats.minHr}–{stats.maxHr} · TB SpO2 {stats.avgSpo2}</small>
          </div>
          <span className="square green"><Icon name="query_stats" /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Lần vượt ngưỡng</small>
            <strong style={{ color: stats.abnormalCount > 0 ? '#dc2626' : 'var(--text)' }}>{stats.abnormalCount}</strong>
            <small>Trên tổng {records.length} lần đo</small>
          </div>
          <span className="square orange"><Icon name="warning" /></span>
        </div>
      </div>

      <div className="card" style={{ padding: 18, marginBottom: 16 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
          <h3 style={{ margin: 0 }}>Biểu đồ xu hướng Nhịp tim & SpO2</h3>
          <Badge tone={isLive ? 'green' : 'orange'}>{isLive ? 'Dữ liệu thực tế' : 'Chưa đăng nhập Live'}</Badge>
        </div>
        {records.length === 0 ? (
          <div style={{ padding: '24px 0', textAlign: 'center', color: 'var(--muted)' }}>
            Chưa có bản ghi sinh hiệu trong khoảng thời gian đã chọn.
          </div>
        ) : (
          <VitalTrendSvg points={records} hrLow={hrLow} hrHigh={hrHigh} spo2Min={spo2Min} />
        )}
      </div>

      <div className="card" style={{ padding: 18 }}>
        <h3 style={{ marginTop: 0 }}>Chi tiết các lần đo ({records.length})</h3>
        <div style={{ overflowX: 'auto' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr>
                <th>Thời gian đo</th>
                <th>Nhịp tim</th>
                <th>SpO2</th>
                <th>Huyết áp</th>
                <th>Nguồn</th>
                <th>Trạng thái</th>
              </tr>
            </thead>
            <tbody>
              {records.length === 0 ? (
                <tr>
                  <td colSpan={6} style={{ textAlign: 'center', color: 'var(--muted)' }}>
                    Không có dữ liệu.
                  </td>
                </tr>
              ) : (
                records.map((r) => {
                  const hr = Number(r.heartRate);
                  const sp = Number(r.spo2);
                  const warn = Boolean(r.isViolated || r.isAbnormal) || (Number.isFinite(hr) && (hr < hrLow || hr > hrHigh)) || (Number.isFinite(sp) && sp < spo2Min);
                  return (
                    <tr key={r.id}>
                      <td>{formatDateTime(r.measuredAt)}</td>
                      <td><strong>{r.heartRate ?? '—'}</strong> bpm</td>
                      <td><strong>{r.spo2 != null ? `${r.spo2}%` : '—'}</strong></td>
                      <td>{r.bloodPressureSystolic && r.bloodPressureDiastolic ? `${r.bloodPressureSystolic}/${r.bloodPressureDiastolic}` : '—'}</td>
                      <td>{r.isSimulated ? 'Mô phỏng / Test' : 'Đồng hồ AI'}</td>
                      <td>
                        <Badge tone={warn ? 'red' : 'green'}>
                          {warn ? 'Vượt ngưỡng' : 'Bình thường'}
                        </Badge>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>
    </>
  );
}
