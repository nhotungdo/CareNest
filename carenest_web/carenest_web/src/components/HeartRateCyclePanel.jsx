import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Badge, Button, Tabs } from './ui.jsx';
import { carenestApi } from '../data/api.js';
import { formatDateTime, toLocalIso } from '../pages/VitalsHistory.jsx';
import { useStore } from '../store.jsx';

function formatDateOnly(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${pad(date.getDate())}/${pad(date.getMonth() + 1)}`;
}

function buildHeartRateCycleStats(records, range, hrLow, hrHigh, spo2Min) {
  const groups = new Map();
  const pad = (n) => String(n).padStart(2, '0');

  for (const r of records || []) {
    const d = new Date(r.measuredAt);
    if (Number.isNaN(d.getTime())) continue;
    const dayKey = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
    const shortDay = formatDateOnly(d);
    let key;
    let label;
    let shortLabel;
    let sortTs;

    if (range === 'today') {
      const h = d.getHours();
      key = `${dayKey}-${pad(h)}`;
      label = `${pad(h)}:00 – ${pad(h + 1)}:00 · ${shortDay}`;
      shortLabel = `${pad(h)}h`;
      sortTs = new Date(d.getFullYear(), d.getMonth(), d.getDate(), h, 0, 0).getTime();
    } else if (range === '30d' || range === 'all') {
      key = dayKey;
      label = `Ngày ${shortDay}/${d.getFullYear()}`;
      shortLabel = shortDay;
      sortTs = new Date(d.getFullYear(), d.getMonth(), d.getDate(), 0, 0, 0).getTime();
    } else {
      const slotStart = Math.floor(d.getHours() / 4) * 4;
      const slotEnd = slotStart + 4;
      key = `${dayKey}-${pad(slotStart)}`;
      label = `${pad(slotStart)}:00 – ${pad(slotEnd)}:00 · ${shortDay}`;
      shortLabel = `${shortDay} ${pad(slotStart)}h`;
      sortTs = new Date(d.getFullYear(), d.getMonth(), d.getDate(), slotStart, 0, 0).getTime();
    }

    if (!groups.has(key)) {
      groups.set(key, { key, label, shortLabel, sortTs, items: [] });
    }
    groups.get(key).items.push(r);
  }

  return Array.from(groups.values())
    .sort((a, b) => a.sortTs - b.sortTs)
    .map((g) => {
      const hrs = g.items.map((x) => Number(x.heartRate)).filter((n) => Number.isFinite(n) && n > 0);
      const spo2s = g.items.map((x) => Number(x.spo2)).filter((n) => Number.isFinite(n) && n > 0);
      const avgHr = hrs.length ? Math.round(hrs.reduce((s, v) => s + v, 0) / hrs.length) : null;
      const minHr = hrs.length ? Math.min(...hrs) : null;
      const maxHr = hrs.length ? Math.max(...hrs) : null;
      const avgSpo2 = spo2s.length ? Math.round(spo2s.reduce((s, v) => s + v, 0) / spo2s.length) : null;
      const warnCount = g.items.filter((x) => {
        const hr = Number(x.heartRate);
        const sp = Number(x.spo2);
        return (
          Boolean(x.isViolated || x.isAbnormal) ||
          (Number.isFinite(hr) && hr > 0 && (hr < hrLow || hr > hrHigh)) ||
          (Number.isFinite(sp) && sp > 0 && sp < spo2Min)
        );
      }).length;
      const isAbnormal =
        warnCount > 0 ||
        (avgHr != null && (avgHr < hrLow || avgHr > hrHigh)) ||
        (avgSpo2 != null && avgSpo2 < spo2Min);
      return {
        key: g.key,
        label: g.label,
        shortLabel: g.shortLabel,
        count: g.items.length,
        avgHr,
        minHr,
        maxHr,
        avgSpo2,
        warnCount,
        isAbnormal,
      };
    });
}

function HeartRateCycleChart({ buckets, hrLow, hrHigh }) {
  const points = useMemo(() => buckets.filter((b) => b.avgHr != null), [buckets]);
  const width = 680;
  const height = 190;
  const padLeft = 40;
  const padRight = 18;
  const padTop = 16;
  const padBottom = 30;
  const plotW = width - padLeft - padRight;
  const plotH = height - padTop - padBottom;

  const { minScale, maxScale, ticks } = useMemo(() => {
    const vals = [hrLow, hrHigh];
    for (const p of points) {
      if (p.minHr != null) vals.push(p.minHr);
      if (p.maxHr != null) vals.push(p.maxHr);
    }
    const rawMin = Math.min(...vals);
    const rawMax = Math.max(...vals);
    const lo = Math.max(30, Math.floor((rawMin - 10) / 10) * 10);
    const hi = Math.min(200, Math.ceil((rawMax + 10) / 10) * 10);
    const step = Math.max(10, Math.round((hi - lo) / 4 / 10) * 10);
    const t = [];
    for (let v = lo; v <= hi; v += step) t.push(v);
    if (t[t.length - 1] !== hi) t.push(hi);
    return { minScale: lo, maxScale: hi, ticks: t };
  }, [points, hrLow, hrHigh]);

  const yFor = useCallback(
    (val) => {
      const norm = Math.max(0, Math.min(1, (val - minScale) / Math.max(1, maxScale - minScale)));
      return padTop + plotH - norm * plotH;
    },
    [minScale, maxScale, padTop, plotH]
  );

  const xFor = useCallback(
    (idx) => {
      if (points.length <= 1) return padLeft + plotW / 2;
      return padLeft + (idx / (points.length - 1)) * plotW;
    },
    [points.length, padLeft, plotW]
  );

  if (points.length === 0) {
    return (
      <div className="info-box" style={{ textAlign: 'center', padding: 18 }}>
        Chưa có bản ghi nhịp tim nào trong chu kỳ đã chọn (ngưỡng cấu hình: {hrLow}–{hrHigh} bpm).
      </div>
    );
  }

  const linePath = points
    .map((pt, i) => `${i === 0 ? 'M' : 'L'}${xFor(i).toFixed(1)},${yFor(pt.avgHr).toFixed(1)}`)
    .join(' ');
  const labelStride = Math.max(1, Math.ceil(points.length / 8));
  const safeTop = yFor(hrHigh);
  const safeBottom = yFor(hrLow);

  return (
    <div style={{ width: '100%', overflowX: 'auto' }}>
      <svg viewBox={`0 0 ${width} ${height}`} style={{ width: '100%', minWidth: 460, height: 195, display: 'block' }}>
        {/* Vùng ngưỡng nhịp tim an toàn */}
        <rect
          x={padLeft}
          y={safeTop}
          width={plotW}
          height={Math.max(0, safeBottom - safeTop)}
          fill="rgba(16, 185, 129, 0.08)"
        />
        {ticks.map((t) => {
          const y = yFor(t);
          return (
            <g key={t}>
              <line x1={padLeft} y1={y} x2={width - padRight} y2={y} stroke="#e2e8f0" strokeDasharray="4 4" />
              <text x={padLeft - 6} y={y + 4} textAnchor="end" fontSize="10.5" fill="#64748b">
                {t}
              </text>
            </g>
          );
        })}
        <line x1={padLeft} y1={safeTop} x2={width - padRight} y2={safeTop} stroke="#f59e0b" strokeWidth="1.2" strokeDasharray="6 4" />
        <line x1={padLeft} y1={safeBottom} x2={width - padRight} y2={safeBottom} stroke="#f59e0b" strokeWidth="1.2" strokeDasharray="6 4" />

        {/* Dải Min-Max cho từng chu kỳ */}
        {points.map((pt, i) => {
          const x = xFor(i);
          if (pt.minHr == null || pt.maxHr == null || pt.minHr === pt.maxHr) return null;
          return (
            <line
              key={`bar-${pt.key}`}
              x1={x}
              y1={yFor(pt.maxHr)}
              x2={x}
              y2={yFor(pt.minHr)}
              stroke={pt.isAbnormal ? 'rgba(220, 38, 38, 0.35)' : 'rgba(13, 148, 136, 0.35)'}
              strokeWidth="6"
              strokeLinecap="round"
            />
          );
        })}

        {/* Đường trung bình nhịp tim theo chu kỳ */}
        <path d={linePath} fill="none" stroke="#0f766e" strokeWidth="2.4" strokeLinejoin="round" strokeLinecap="round" />

        {/* Điểm dữ liệu & nhãn trục X */}
        {points.map((pt, i) => {
          const x = xFor(i);
          const y = yFor(pt.avgHr);
          const showLabel = i === 0 || i === points.length - 1 || i % labelStride === 0;
          return (
            <g key={pt.key}>
              <circle
                cx={x}
                cy={y}
                r="4"
                fill={pt.isAbnormal ? '#dc2626' : '#0f766e'}
                stroke="#ffffff"
                strokeWidth="1.5"
              >
                <title>
                  {`${pt.label}: TB ${pt.avgHr} bpm (Min ${pt.minHr} – Max ${pt.maxHr}, ${pt.count} lần đo)`}
                </title>
              </circle>
              {showLabel && (
                <text x={x} y={height - 8} textAnchor="middle" fontSize="10" fill="#64748b">
                  {pt.shortLabel}
                </text>
              )}
            </g>
          );
        })}
      </svg>
      <div className="row wrap" style={{ gap: 12, fontSize: 11.5, color: 'var(--muted)', marginTop: 4 }}>
        <span>— Đường nhịp tim TB (bpm)</span>
        <span>▮ Biên độ Min–Max mỗi chu kỳ</span>
        <span style={{ color: '#d97706' }}>--- Ngưỡng an toàn ({hrLow}–{hrHigh} bpm)</span>
        <span style={{ color: '#dc2626' }}>● Chu kỳ có vượt ngưỡng</span>
      </div>
    </div>
  );
}

/**
 * Panel thống kê & đồ thị đo nhịp tim theo chu kỳ (1 giờ / 4 giờ / 1 ngày) dùng chung
 * cho cả màn hình "Hộ được giao" (StaffFamilies) và "Chỉ số sức khỏe" (StaffVitals).
 */
export default function HeartRateCyclePanel({ elder, watchConfig }) {
  const { lastVitalEvent } = useStore();
  const [range, setRange] = useState('today');
  const [records, setRecords] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const autoExpandedRef = useRef('');

  const elderId = elder?.id;
  const hrLow = Number(watchConfig?.minHeartRateSetup ?? 50);
  const hrHigh = Number(watchConfig?.maxHeartRateSetup ?? 120);
  const spo2Min = Number(watchConfig?.minSpo2Setup ?? 92);

  const loadVitals = useCallback(async () => {
    if (!elderId) return;
    setLoading(true);
    setError('');
    try {
      const now = new Date();
      let queryOpts = {};
      if (range !== 'all') {
        const from = new Date(now);
        if (range === 'today') {
          from.setHours(0, 0, 0, 0);
        } else if (range === '30d') {
          from.setDate(now.getDate() - 30);
        } else {
          from.setDate(now.getDate() - 7);
        }
        queryOpts = { from: toLocalIso(from), to: toLocalIso(now) };
      }

      const firstPage = await carenestApi.listVitalRecords(elderId, 0, 100, queryOpts);
      const firstItems = Array.isArray(firstPage?.items) ? firstPage.items : [];

      // Khi mới mở modal mà hôm nay chưa có mẫu đo nào -> tự mở rộng sang khoảng gần nhất có dữ liệu (7d / 30d / all)
      if (range === 'today' && firstItems.length === 0 && autoExpandedRef.current !== elderId) {
        autoExpandedRef.current = elderId;
        const fallbackPage = await carenestApi.listVitalRecords(elderId, 0, 100);
        const fallbackItems = Array.isArray(fallbackPage?.items) ? fallbackPage.items : [];
        if (fallbackItems.length > 0) {
          const newestTs = new Date(fallbackItems[0]?.measuredAt).getTime();
          const ageDays = Number.isFinite(newestTs) ? (now.getTime() - newestTs) / 86400000 : 999;
          const nextRange = ageDays <= 7 ? '7d' : ageDays <= 30 ? '30d' : 'all';
          setRecords(fallbackItems);
          setRange(nextRange);
          return;
        }
      }

      const totalPages = Math.min(Number(firstPage?.totalPages || 1), 10);
      if (totalPages > 1) {
        const extraPages = await Promise.all(
          Array.from({ length: totalPages - 1 }, (_, i) =>
            carenestApi.listVitalRecords(elderId, i + 1, 100, queryOpts)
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
      setError(err?.message || 'Không tải được dữ liệu nhịp tim từ đồng hồ.');
    } finally {
      setLoading(false);
    }
  }, [elderId, range]);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadVitals();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadVitals]);

  // Cập nhật live biểu đồ chu kỳ nhịp tim ngay khi đồng hồ gửi mẫu đo mới
  useEffect(() => {
    const v = lastVitalEvent?.payload;
    if (!v || !elderId || v.elderId !== elderId) return undefined;
    const timer = setTimeout(() => {
      setRecords((prev) => {
        if (v.id && prev.some((r) => r.id === v.id)) return prev;
        return [
          {
            id: v.id || `live-${Date.now()}`,
            heartRate: v.heartRate,
            spo2: v.spo2,
            isViolated: Boolean(v.isViolated),
            measuredAt: v.measuredAt || new Date().toISOString(),
          },
          ...prev,
        ];
      });
    }, 0);
    return () => clearTimeout(timer);
  }, [lastVitalEvent, elderId]);

  const buckets = useMemo(
    () => buildHeartRateCycleStats(records, range, hrLow, hrHigh, spo2Min),
    [records, range, hrLow, hrHigh, spo2Min]
  );

  const summary = useMemo(() => {
    const hrs = records.map((r) => Number(r.heartRate)).filter((n) => Number.isFinite(n) && n > 0);
    const warnCount = records.filter((r) => {
      const hr = Number(r.heartRate);
      const sp = Number(r.spo2);
      return (
        Boolean(r.isViolated || r.isAbnormal) ||
        (Number.isFinite(hr) && hr > 0 && (hr < hrLow || hr > hrHigh)) ||
        (Number.isFinite(sp) && sp > 0 && sp < spo2Min)
      );
    }).length;
    const latest = records[0] || null;
    return {
      total: records.length,
      avgHr: hrs.length ? Math.round(hrs.reduce((s, v) => s + v, 0) / hrs.length) : null,
      maxHr: hrs.length ? Math.max(...hrs) : null,
      minHr: hrs.length ? Math.min(...hrs) : null,
      warnCount,
      latestMeasuredAt: latest?.measuredAt || null,
    };
  }, [records, hrLow, hrHigh, spo2Min]);

  const cycleDesc =
    range === 'today'
      ? 'Chu kỳ 1 giờ (Hôm nay)'
      : range === '7d'
        ? 'Chu kỳ 4 giờ (7 ngày qua)'
        : range === '30d'
          ? 'Chu kỳ theo ngày (30 ngày qua)'
          : 'Toàn bộ lịch sử (Theo ngày)';

  return (
    <div className="stack" style={{ gap: 12 }}>
      <div className="row between wrap" style={{ gap: 8 }}>
        <Tabs
          value={range}
          onChange={setRange}
          items={[
            ['today', 'Hôm nay (1 giờ)'],
            ['7d', '7 ngày (4 giờ)'],
            ['30d', '30 ngày (Theo ngày)'],
            ['all', 'Tất cả'],
          ]}
        />
        <Button variant="outline" icon="refresh" disabled={loading} onClick={loadVitals}>
          {loading ? 'Đang tải...' : 'Cập nhật'}
        </Button>
      </div>

      {error && <div className="alert-box danger">{error}</div>}

      <div className="grid-4">
        <div className="card" style={{ padding: 12 }}>
          <small>Nhịp tim TB</small>
          <strong style={{ display: 'block', fontSize: 20, marginTop: 2 }}>
            {summary.avgHr != null ? `${summary.avgHr} bpm` : '--'}
          </strong>
          <small>Ngưỡng: {hrLow}–{hrHigh} bpm</small>
        </div>
        <div className="card" style={{ padding: 12 }}>
          <small>Cao nhất</small>
          <strong
            className={summary.maxHr != null && summary.maxHr > hrHigh ? 'danger-text' : ''}
            style={{ display: 'block', fontSize: 20, marginTop: 2 }}
          >
            {summary.maxHr != null ? `${summary.maxHr} bpm` : '--'}
          </strong>
          <small>{summary.total} lần đo</small>
        </div>
        <div className="card" style={{ padding: 12 }}>
          <small>Thấp nhất</small>
          <strong
            className={summary.minHr != null && summary.minHr < hrLow ? 'danger-text' : ''}
            style={{ display: 'block', fontSize: 20, marginTop: 2 }}
          >
            {summary.minHr != null ? `${summary.minHr} bpm` : '--'}
          </strong>
          <small>SpO2 ≥ {spo2Min}%</small>
        </div>
        <div className="card" style={{ padding: 12 }}>
          <small>Lần vượt ngưỡng</small>
          <strong
            className={summary.warnCount > 0 ? 'danger-text' : 'ok-text'}
            style={{ display: 'block', fontSize: 20, marginTop: 2 }}
          >
            {summary.warnCount}
          </strong>
          <small>{summary.latestMeasuredAt ? `Gần nhất: ${formatDateTime(summary.latestMeasuredAt)}` : 'Chưa có dữ liệu'}</small>
        </div>
      </div>

      <div className="card" style={{ padding: 14 }}>
        <div className="row between wrap" style={{ marginBottom: 8 }}>
          <b>Đồ thị nhịp tim theo chu kỳ</b>
          <Badge tone="teal">{cycleDesc}</Badge>
        </div>
        <HeartRateCycleChart buckets={buckets} hrLow={hrLow} hrHigh={hrHigh} />
      </div>

      <div>
        <b style={{ display: 'block', marginBottom: 6 }}>
          Bảng thống kê đo nhịp tim theo chu kỳ ({buckets.length} chu kỳ)
        </b>
        {buckets.length === 0 ? (
          <div className="info-box">Chưa có chu kỳ đo nào trong khoảng thời gian này.</div>
        ) : (
          <div style={{ maxHeight: 230, overflowY: 'auto' }}>
            <table className="tbl">
              <thead>
                <tr>
                  <th>Chu kỳ đo</th>
                  <th>Số lần đo</th>
                  <th>TB (bpm)</th>
                  <th>Thấp nhất</th>
                  <th>Cao nhất</th>
                  <th>SpO2 TB</th>
                  <th>Vượt ngưỡng</th>
                  <th>Đánh giá</th>
                </tr>
              </thead>
              <tbody>
                {[...buckets].reverse().map((b) => (
                  <tr key={b.key}>
                    <td><b>{b.label}</b></td>
                    <td>{b.count}</td>
                    <td><b>{b.avgHr != null ? b.avgHr : '--'}</b></td>
                    <td className={b.minHr != null && b.minHr < hrLow ? 'danger-text' : ''}>
                      {b.minHr != null ? b.minHr : '--'}
                    </td>
                    <td className={b.maxHr != null && b.maxHr > hrHigh ? 'danger-text' : ''}>
                      {b.maxHr != null ? b.maxHr : '--'}
                    </td>
                    <td className={b.avgSpo2 != null && b.avgSpo2 < spo2Min ? 'danger-text' : ''}>
                      {b.avgSpo2 != null ? `${b.avgSpo2}%` : '--'}
                    </td>
                    <td>{b.warnCount}</td>
                    <td>
                      <Badge tone={b.isAbnormal ? 'red' : 'green'}>
                        {b.isAbnormal ? 'Cảnh báo' : 'Ổn định'}
                      </Badge>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
