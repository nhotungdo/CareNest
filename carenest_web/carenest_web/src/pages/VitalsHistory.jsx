import { useCallback, useEffect, useMemo, useState } from 'react';
import { ElderSelectorBar } from '../components/DeviceShared.jsx';
import { Badge, Icon, PageHead } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { useDeviceScope } from '../data/useDeviceScope.js';

export function toLocalIso(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

export function formatDateTime(iso) {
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

function formatDateOnly(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()}`;
}

export function buildAverageBuckets(records, range, hrLow, hrHigh, spo2Min) {
  const groups = new Map();
  const pad = (n) => String(n).padStart(2, '0');

  records.forEach((r) => {
    const d = new Date(r.measuredAt);
    if (Number.isNaN(d.getTime())) return;
    const dayKey = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
    const dayLabel = formatDateOnly(d);
    let key;
    let label;
    let sortTs;

    if (range === 'today') {
      const h = d.getHours();
      key = `${dayKey}-${pad(h)}`;
      label = `${pad(h)}:00–${pad(h + 1)}:00 · ${dayLabel}`;
      sortTs = new Date(d.getFullYear(), d.getMonth(), d.getDate(), h, 0, 0).getTime();
    } else if (range === '30d') {
      key = dayKey;
      label = `Ngày ${dayLabel}`;
      sortTs = new Date(d.getFullYear(), d.getMonth(), d.getDate(), 0, 0, 0).getTime();
    } else {
      const slotStart = Math.floor(d.getHours() / 4) * 4;
      const slotEnd = slotStart + 4;
      key = `${dayKey}-${pad(slotStart)}`;
      label = `${pad(slotStart)}:00–${pad(slotEnd)}:00 · ${dayLabel}`;
      sortTs = new Date(d.getFullYear(), d.getMonth(), d.getDate(), slotStart, 0, 0).getTime();
    }

    if (!groups.has(key)) {
      groups.set(key, { key, label, sortTs, items: [] });
    }
    groups.get(key).items.push(r);
  });

  return Array.from(groups.values())
    .sort((a, b) => b.sortTs - a.sortTs)
    .map((g) => {
      const hrs = g.items.map((x) => Number(x.heartRate)).filter((n) => Number.isFinite(n) && n > 0);
      const spo2s = g.items.map((x) => Number(x.spo2)).filter((n) => Number.isFinite(n) && n > 0);
      const avgHr = hrs.length ? Math.round(hrs.reduce((s, v) => s + v, 0) / hrs.length) : null;
      const avgSpo2 = spo2s.length ? Math.round(spo2s.reduce((s, v) => s + v, 0) / spo2s.length) : null;
      const warnCount = g.items.filter((x) => {
        const hr = Number(x.heartRate);
        const sp = Number(x.spo2);
        return Boolean(x.isViolated || x.isAbnormal) || (Number.isFinite(hr) && (hr < hrLow || hr > hrHigh)) || (Number.isFinite(sp) && sp < spo2Min);
      }).length;
      const simCount = g.items.filter((x) => x.isSimulated).length;
      const sourceBase = simCount === 0 ? 'Đồng hồ AI' : simCount === g.items.length ? 'Mô phỏng' : 'Hỗn hợp';
      return {
        key: g.key,
        label: g.label,
        avgHr,
        avgSpo2,
        count: g.items.length,
        warnCount,
        warn: warnCount > 0 || (avgHr != null && (avgHr < hrLow || avgHr > hrHigh)) || (avgSpo2 != null && avgSpo2 < spo2Min),
        sourceLabel: `${sourceBase} (${g.items.length} lần)`,
      };
    });
}

export function SingleVitalChart({ title, unit, points, valueKey, minScale, maxScale, ticks, color, warnCheck, thresholdLow, thresholdHigh, compact = false }) {
  const ordered = useMemo(() => [...points].reverse(), [points]);
  const width = compact ? 430 : 480;
  const height = compact ? 78 : 105;
  const padLeft = compact ? 28 : 34;
  const padRight = compact ? 8 : 12;
  const padTop = compact ? 8 : 10;
  const padBottom = compact ? 8 : 14;
  const plotW = width - padLeft - padRight;
  const plotH = height - padTop - padBottom;

  const yFor = useCallback(
    (val) => {
      const norm = Math.max(0, Math.min(1, (val - minScale) / (maxScale - minScale)));
      return padTop + plotH - norm * plotH;
    },
    [minScale, maxScale, padTop, plotH]
  );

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
  }, [ordered, valueKey, padLeft, plotW, yFor]);

  return (
    <div className="panel" style={{ marginBottom: 0, padding: compact ? '5px 8px' : '8px 10px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: compact ? 2 : 4 }}>
        <h3 style={{ margin: 0, fontSize: compact ? 12 : 13 }}>{title}</h3>
        <span style={{ fontSize: 11, color: 'var(--muted)' }}>{unit}</span>
      </div>
      <div style={{ width: '100%', overflowX: 'auto' }}>
        <svg viewBox={`0 0 ${width} ${height}`} style={{ width: '100%', height: compact ? 'auto' : 105, maxHeight: compact ? 82 : undefined, display: 'block' }}>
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

export function VitalTrendSvg({ points, hrLow, hrHigh, spo2Min, compact = false }) {
  return (
    <div style={{ display: 'grid', gridTemplateColumns: '1fr', gap: compact ? 6 : 10 }}>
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
        compact={compact}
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
        compact={compact}
      />
    </div>
  );
}

export default function VitalsHistory({ elderId = '', hideElderSelector = false, isModal = false } = {}) {
  const {
    isLive, elders, selectedElderId, setSelectedElderId, activeElder, activeWatch,
  } = useDeviceScope();

  useEffect(() => {
    if (elderId && selectedElderId !== elderId) {
      setSelectedElderId(elderId);
    }
  }, [elderId, selectedElderId, setSelectedElderId]);

  const [range, setRange] = useState('7d');
  const [detailMode, setDetailMode] = useState('avg');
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
      const queryOpts = { from: toLocalIso(from), to: toLocalIso(now) };
      const firstPage = await carenestApi.listVitalRecords(selectedElderId, 0, 100, queryOpts);
      const firstItems = Array.isArray(firstPage?.items) ? firstPage.items : [];
      const totalPages = Math.min(Number(firstPage?.totalPages || 1), 10);
      if (totalPages > 1) {
        const extraPages = await Promise.all(
          Array.from({ length: totalPages - 1 }, (_, i) =>
            carenestApi.listVitalRecords(selectedElderId, i + 1, 100, queryOpts)
          )
        );
        const allItems = [...firstItems];
        extraPages.forEach((p) => {
          if (Array.isArray(p?.items)) allItems.push(...p.items);
        });
        setRecords(allItems);
      } else {
        setRecords(firstItems);
      }
    } catch (err) {
      setError(err?.message || 'Không tải được lịch sử sinh hiệu');
    } finally {
      setLoading(false);
    }
  }, [isLive, selectedElderId, range]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      loadVitals();
    }, 0);
    return () => window.clearTimeout(timer);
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

  const bucketRows = useMemo(
    () => buildAverageBuckets(records, range, hrLow, hrHigh, spo2Min),
    [records, range, hrLow, hrHigh, spo2Min]
  );

  const rangeControls = (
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
    </div>
  );

  return (
    <>
      {isModal ? (
        <div className="row between wrap" style={{ gap: 8, marginBottom: 8 }}>
          <small style={{ color: 'var(--muted)' }}>
            Theo dõi nhịp tim, SpO2 và xu hướng vượt ngưỡng · Ngưỡng: {hrLow}–{hrHigh} bpm · SpO2 ≥ {spo2Min}%
          </small>
          {rangeControls}
        </div>
      ) : (
        <PageHead
          title="Lịch sử Sinh hiệu"
          sub={`Theo dõi nhịp tim, SpO2 và xu hướng vượt ngưỡng cho ${activeElder?.fullName || 'Người cao tuổi'}`}
        >
          {rangeControls}
        </PageHead>
      )}

      {!hideElderSelector && (
        <ElderSelectorBar
          elders={elders}
          selectedElderId={selectedElderId}
          onChangeElder={setSelectedElderId}
          isLive={isLive}
          loading={loading}
          onRefresh={loadVitals}
          subtitle={`Ngưỡng hiện tại: ${hrLow}–${hrHigh} bpm · SpO2 ≥ ${spo2Min}%`}
        />
      )}

      {error && (
        <div className="card" style={{ padding: 10, borderColor: '#fecaca', background: '#fef2f2', color: '#b91c1c', marginBottom: 8 }}>
          {error}
        </div>
      )}

      <div
        style={{
          display: 'grid',
          gridTemplateColumns: isModal ? 'minmax(190px, 215px) minmax(0, 1fr)' : 'repeat(2, minmax(0, 1fr))',
          gap: isModal ? 10 : 16,
          alignItems: 'stretch',
          marginBottom: isModal ? 6 : 16,
        }}
      >
        {/* Bên trái: 4 thẻ thông số */}
        <div
          className={isModal ? '' : 'grid-2'}
          style={isModal ? { display: 'grid', gridTemplateColumns: '1fr', gap: 5 } : { gap: 12, height: '100%', gridAutoRows: '1fr' }}
        >
          <div className="card stat" style={isModal ? { boxShadow: 'none', padding: '5px 8px', gap: 6, borderRadius: 9 } : undefined}>
            <div>
              <small style={isModal ? { fontSize: 10, lineHeight: 1.2 } : undefined}>Nhịp tim mới nhất</small>
              <strong style={isModal ? { fontSize: 14, lineHeight: 1.15 } : undefined}>{stats.latest?.heartRate ?? '—'} bpm</strong>
              <small style={isModal ? { fontSize: 9.5, lineHeight: 1.2 } : undefined}>Ngưỡng: {hrLow}–{hrHigh} bpm</small>
            </div>
            <span className="square red" style={isModal ? { width: 22, height: 22, borderRadius: 6 } : undefined}><Icon name="favorite" size={isModal ? 13 : undefined} /></span>
          </div>
          <div className="card stat" style={isModal ? { boxShadow: 'none', padding: '5px 8px', gap: 6, borderRadius: 9 } : undefined}>
            <div>
              <small style={isModal ? { fontSize: 10, lineHeight: 1.2 } : undefined}>SpO2 mới nhất</small>
              <strong style={isModal ? { fontSize: 14, lineHeight: 1.15 } : undefined}>{stats.latest?.spo2 != null ? `${stats.latest.spo2}%` : '—'}</strong>
              <small style={isModal ? { fontSize: 9.5, lineHeight: 1.2 } : undefined}>Ngưỡng tối thiểu: {spo2Min}%</small>
            </div>
            <span className="square teal" style={isModal ? { width: 22, height: 22, borderRadius: 6 } : undefined}><Icon name="water_drop" size={isModal ? 13 : undefined} /></span>
          </div>
          <div className="card stat" style={isModal ? { boxShadow: 'none', padding: '5px 8px', gap: 6, borderRadius: 9 } : undefined}>
            <div>
              <small style={isModal ? { fontSize: 10, lineHeight: 1.2 } : undefined}>Trung bình kỳ</small>
              <strong style={isModal ? { fontSize: 14, lineHeight: 1.15 } : undefined}>{stats.avgHr} bpm</strong>
              <small style={{ ...(isModal ? { fontSize: 9.5, lineHeight: 1.2 } : {}), display: 'block' }}>Dao động {stats.minHr}–{stats.maxHr} · TB SpO2 {stats.avgSpo2}</small>
            </div>
            <span className="square green" style={isModal ? { width: 22, height: 22, borderRadius: 6 } : undefined}><Icon name="query_stats" size={isModal ? 13 : undefined} /></span>
          </div>
          <div className="card stat" style={isModal ? { boxShadow: 'none', padding: '5px 8px', gap: 6, borderRadius: 9 } : undefined}>
            <div>
              <small style={isModal ? { fontSize: 10, lineHeight: 1.2 } : undefined}>Lần vượt ngưỡng</small>
              <strong style={{ ...(isModal ? { fontSize: 14, lineHeight: 1.15 } : {}), color: stats.abnormalCount > 0 ? '#dc2626' : 'var(--text)' }}>{stats.abnormalCount}</strong>
              <small style={isModal ? { fontSize: 9.5, lineHeight: 1.2 } : undefined}>Trên tổng {records.length} lần đo</small>
            </div>
            <span className="square orange" style={isModal ? { width: 22, height: 22, borderRadius: 6 } : undefined}><Icon name="warning" size={isModal ? 13 : undefined} /></span>
          </div>
        </div>

        {/* Bên phải: Biểu đồ xu hướng */}
        <div className="card" style={{ padding: isModal ? '8px 10px' : 14, height: '100%', display: 'flex', flexDirection: 'column', boxShadow: isModal ? 'none' : undefined }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: isModal ? 4 : 8 }}>
            <h3 style={{ margin: 0, fontSize: isModal ? 14 : 15 }}>Biểu đồ xu hướng</h3>
            <Badge tone={isLive ? 'green' : 'orange'}>{isLive ? 'Dữ liệu thực tế' : 'Chưa đăng nhập Live'}</Badge>
          </div>
          {records.length === 0 ? (
            <div style={{ padding: isModal ? '14px 0' : '26px 0', textAlign: 'center', color: 'var(--muted)', fontSize: 13 }}>
              Chưa có bản ghi sinh hiệu trong khoảng thời gian đã chọn.
            </div>
          ) : (
            <VitalTrendSvg points={records} hrLow={hrLow} hrHigh={hrHigh} spo2Min={spo2Min} compact={isModal} />
          )}
        </div>
      </div>

      {/* Dưới cùng: Chi tiết các lần đo */}
      <div className="card" style={{ padding: isModal ? '8px 12px' : 18, boxShadow: isModal ? 'none' : undefined }}>
        <div className="row between wrap" style={{ gap: 8, marginBottom: isModal ? 4 : 10 }}>
          <h3 style={{ margin: 0, fontSize: isModal ? 14 : undefined }}>Chi tiết các lần đo</h3>
          <div style={{ display: 'flex', gap: 4 }}>
            <button
              type="button"
              className={detailMode === 'avg' ? 'btn primary' : 'btn soft'}
              style={{ padding: '2px 8px', fontSize: 11 }}
              onClick={() => setDetailMode('avg')}
            >
              TB theo quãng
            </button>
            <button
              type="button"
              className={detailMode === 'raw' ? 'btn primary' : 'btn soft'}
              style={{ padding: '2px 8px', fontSize: 11 }}
              onClick={() => setDetailMode('raw')}
            >
              Từng lần đo
            </button>
          </div>
        </div>
        <div style={{ overflowX: 'auto' }}>
          <table className={isModal ? 'modal-vitals-table' : undefined} style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr>
                <th>{detailMode === 'avg' ? 'Khoảng thời gian' : 'Thời gian đo'}</th>
                <th>{detailMode === 'avg' ? 'Nhịp tim TB' : 'Nhịp tim'}</th>
                <th>{detailMode === 'avg' ? 'SpO2 TB' : 'SpO2'}</th>
                <th>Nguồn</th>
                <th>Trạng thái</th>
              </tr>
            </thead>
            <tbody>
              {records.length === 0 ? (
                <tr>
                  <td colSpan={5} style={{ textAlign: 'center', color: 'var(--muted)' }}>
                    Không có dữ liệu.
                  </td>
                </tr>
              ) : detailMode === 'avg' ? (
                bucketRows.slice(0, 10).map((b) => (
                  <tr key={b.key}>
                    <td>{b.label}</td>
                    <td><strong>{b.avgHr ?? '—'}</strong> bpm</td>
                    <td><strong>{b.avgSpo2 != null ? `${b.avgSpo2}%` : '—'}</strong></td>
                    <td>{b.sourceLabel}</td>
                    <td>
                      <Badge tone={b.warn ? 'red' : 'green'}>
                        {b.warn ? (b.warnCount > 0 ? `Vượt ngưỡng (${b.warnCount}/${b.count})` : 'Vượt ngưỡng') : 'Bình thường'}
                      </Badge>
                    </td>
                  </tr>
                ))
              ) : (
                records.slice(0, 10).map((r) => {
                  const hr = Number(r.heartRate);
                  const sp = Number(r.spo2);
                  const warn = Boolean(r.isViolated || r.isAbnormal) || (Number.isFinite(hr) && (hr < hrLow || hr > hrHigh)) || (Number.isFinite(sp) && sp < spo2Min);
                  return (
                    <tr key={r.id}>
                      <td>{formatDateTime(r.measuredAt)}</td>
                      <td><strong>{r.heartRate ?? '—'}</strong> bpm</td>
                      <td><strong>{r.spo2 != null ? `${r.spo2}%` : '—'}</strong></td>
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
