import { useCallback, useEffect, useMemo, useState } from 'react';
import { Avatar, Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import { useStore } from '../store.jsx';
import { buildAverageBuckets, formatDateTime, toLocalIso, VitalTrendSvg } from './VitalsHistory.jsx';

function isVitalOutOfRange(hr, spo2, hrLow, hrHigh, spo2Min, flagged = false) {
  if (flagged) return true;
  const hrNum = Number(hr);
  const spo2Num = Number(spo2);
  const hrBad = Number.isFinite(hrNum) && hrNum > 0 && (hrNum < hrLow || hrNum > hrHigh);
  const spo2Bad = Number.isFinite(spo2Num) && spo2Num > 0 && spo2Num < spo2Min;
  return hrBad || spo2Bad;
}

function StaffVitalDetailModal({ elder, watchConfig }) {
  const [range, setRange] = useState('today');
  const [detailMode, setDetailMode] = useState('avg');
  const [records, setRecords] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const hrLow = Number(watchConfig?.minHeartRateSetup ?? 50);
  const hrHigh = Number(watchConfig?.maxHeartRateSetup ?? 120);
  const spo2Min = Number(watchConfig?.minSpo2Setup ?? 92);

  const loadVitals = useCallback(async () => {
    if (!elder?.id) return;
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
      const firstPage = await carenestApi.listVitalRecords(elder.id, 0, 100, queryOpts);
      const firstItems = Array.isArray(firstPage?.items) ? firstPage.items : [];
      const totalPages = Math.min(Number(firstPage?.totalPages || 1), 10);
      if (totalPages > 1) {
        const extraPages = await Promise.all(
          Array.from({ length: totalPages - 1 }, (_, i) =>
            carenestApi.listVitalRecords(elder.id, i + 1, 100, queryOpts)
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
      setError(err?.message || 'Không tải được dữ liệu chỉ số sức khỏe từ đồng hồ.');
    } finally {
      setLoading(false);
    }
  }, [elder?.id, range]);

  useEffect(() => {
    loadVitals();
  }, [loadVitals]);

  const stats = useMemo(() => {
    const hrs = records.map((r) => Number(r.heartRate)).filter((n) => Number.isFinite(n) && n > 0);
    const spo2s = records.map((r) => Number(r.spo2)).filter((n) => Number.isFinite(n) && n > 0);
    const abnormalCount = records.filter((r) =>
      isVitalOutOfRange(r.heartRate, r.spo2, hrLow, hrHigh, spo2Min, Boolean(r.isViolated || r.isAbnormal))
    ).length;

    const latest = records[0] || null;
    const latestHr = latest?.heartRate ?? (elder?.bpm !== '--' ? elder?.bpm : null);
    const latestSpo2 = latest?.spo2 ?? (elder?.spo2 !== '--' ? elder?.spo2 : null);

    return {
      latest,
      latestHr,
      latestSpo2,
      avgHr: hrs.length ? Math.round(hrs.reduce((a, b) => a + b, 0) / hrs.length) : '—',
      minHr: hrs.length ? Math.min(...hrs) : '—',
      maxHr: hrs.length ? Math.max(...hrs) : '—',
      avgSpo2: spo2s.length ? `${Math.round(spo2s.reduce((a, b) => a + b, 0) / spo2s.length)}%` : '—',
      abnormalCount,
    };
  }, [records, elder, hrLow, hrHigh, spo2Min]);

  const bucketRows = useMemo(
    () => buildAverageBuckets(records, range, hrLow, hrHigh, spo2Min),
    [records, range, hrLow, hrHigh, spo2Min]
  );

  const latestHrOut =
    stats.latestHr != null &&
    Number.isFinite(Number(stats.latestHr)) &&
    (Number(stats.latestHr) < hrLow || Number(stats.latestHr) > hrHigh);
  const latestSpo2Out =
    stats.latestSpo2 != null &&
    Number.isFinite(Number(stats.latestSpo2)) &&
    Number(stats.latestSpo2) < spo2Min;

  const oldestMeasured = records.length > 0 ? formatDateTime(records[records.length - 1]?.measuredAt) : null;
  const newestMeasured = records.length > 0 ? formatDateTime(records[0]?.measuredAt) : null;

  return (
    <div className="stack" style={{ gap: 10 }}>
      <div className="row between wrap" style={{ gap: 8 }}>
        <div>
          <small style={{ color: 'var(--muted)' }}>
            Đồng hồ: <b>{watchConfig?.serialNumber || elder?.cam || 'Chưa gắn đồng hồ'}</b>
            {' · '}Ngưỡng: {hrLow}–{hrHigh} bpm · SpO2 ≥ {spo2Min}%
          </small>
          {stats.latest?.measuredAt && (
            <small style={{ display: 'block', color: 'var(--muted)' }}>
              Đo gần nhất lúc {formatDateTime(stats.latest.measuredAt)}
            </small>
          )}
        </div>
        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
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
      </div>

      {error && (
        <div className="card" style={{ padding: 10, borderColor: '#fecaca', background: '#fef2f2', color: '#b91c1c' }}>
          {error}
        </div>
      )}

      {/* 2 thẻ chỉ số lớn giống màn Sức khỏe trên điện thoại */}
      <div className="grid-2" style={{ gap: 10 }}>
        <div className="card stat" style={{ boxShadow: 'none', padding: '10px 12px' }}>
          <div>
            <small>Nhịp tim</small>
            <strong style={{ fontSize: 22, color: latestHrOut ? '#dc2626' : 'var(--text)' }}>
              {stats.latestHr ?? '--'} <span style={{ fontSize: 13, fontWeight: 600 }}>bpm</span>
            </strong>
            <small style={{ color: latestHrOut ? '#dc2626' : '#15803d', fontWeight: 600 }}>
              {stats.latestHr == null ? 'Chưa có dữ liệu' : latestHrOut ? 'Vượt ngưỡng' : 'Bình thường'}
            </small>
          </div>
          <span className="square red">
            <Icon name="favorite" size={18} />
          </span>
        </div>

        <div className="card stat" style={{ boxShadow: 'none', padding: '10px 12px' }}>
          <div>
            <small>Oxy máu (SpO2)</small>
            <strong style={{ fontSize: 22, color: latestSpo2Out ? '#dc2626' : 'var(--text)' }}>
              {stats.latestSpo2 != null ? `${stats.latestSpo2}%` : '--'}
            </strong>
            <small style={{ color: latestSpo2Out ? '#dc2626' : 'var(--muted)', fontWeight: 600 }}>
              {stats.latestSpo2 == null ? 'Chưa có dữ liệu' : latestSpo2Out ? 'SpO2 · Thấp' : 'SpO2 · Tốt'}
            </small>
          </div>
          <span className="square teal">
            <Icon name="water_drop" size={18} />
          </span>
        </div>
      </div>

      {/* 2 thẻ TB kỳ giống phần Lịch sử chỉ số & Biểu đồ trên điện thoại */}
      <div className="grid-2" style={{ gap: 10 }}>
        <div className="card" style={{ boxShadow: 'none', padding: '8px 12px' }}>
          <small>TB Nhịp tim</small>
          <strong style={{ display: 'block', fontSize: 16, marginTop: 2 }}>{stats.avgHr} bpm</strong>
          <small>Dao động {stats.minHr}–{stats.maxHr} bpm</small>
        </div>
        <div className="card" style={{ boxShadow: 'none', padding: '8px 12px' }}>
          <small>TB SpO2 · Vượt ngưỡng</small>
          <strong style={{ display: 'block', fontSize: 16, marginTop: 2 }}>{stats.avgSpo2}</strong>
          <small>Vượt ngưỡng: {stats.abnormalCount} / {records.length} lần đo</small>
        </div>
      </div>

      {/* Biểu đồ xu hướng Nhịp tim & SpO2 */}
      <div className="card" style={{ padding: '10px 12px', boxShadow: 'none' }}>
        <div className="row between wrap" style={{ gap: 8, marginBottom: 6 }}>
          <h3 style={{ margin: 0, fontSize: 14 }}>Lịch sử chỉ số &amp; Biểu đồ</h3>
          <Badge tone={watchConfig?.isConnected || elder?.watchOnline ? 'green' : 'teal'}>
            {watchConfig?.isConnected || elder?.watchOnline ? 'Đồng hồ trực tuyến' : 'Dữ liệu đồng bộ'}
          </Badge>
        </div>

        {loading ? (
          <div style={{ padding: '20px 0', textAlign: 'center', color: 'var(--muted)', fontSize: 13 }}>
            Đang tải dữ liệu nhịp tim &amp; SpO2 từ đồng hồ...
          </div>
        ) : records.length === 0 ? (
          <div style={{ padding: '18px 0', textAlign: 'center', color: 'var(--muted)', fontSize: 13 }}>
            Chưa có bản ghi sinh hiệu trong khoảng thời gian đã chọn.
            {range === 'today' && (
              <div style={{ marginTop: 8 }}>
                <Button variant="outline" onClick={() => setRange('7d')}>
                  Xem 7 ngày gần nhất
                </Button>
              </div>
            )}
          </div>
        ) : (
          <>
            <VitalTrendSvg points={records} hrLow={hrLow} hrHigh={hrHigh} spo2Min={spo2Min} compact />
            <div className="row between" style={{ marginTop: 4, fontSize: 11, color: 'var(--muted)' }}>
              <span>Từ: {oldestMeasured}</span>
              <span>Đến: {newestMeasured}</span>
            </div>
          </>
        )}
      </div>

      {/* Chi tiết các lần đo */}
      <div className="card" style={{ padding: '8px 12px', boxShadow: 'none' }}>
        <div className="row between wrap" style={{ gap: 8, marginBottom: 6 }}>
          <h3 style={{ margin: 0, fontSize: 14 }}>Chi tiết các lần đo</h3>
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
          <table className="modal-vitals-table" style={{ width: '100%', borderCollapse: 'collapse' }}>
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
                  const warn = isVitalOutOfRange(
                    r.heartRate,
                    r.spo2,
                    hrLow,
                    hrHigh,
                    spo2Min,
                    Boolean(r.isViolated || r.isAbnormal)
                  );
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
    </div>
  );
}

export default function StaffVitals() {
  const { families, shifts, currentStaff, match, setModal } = useStore();
  const [scopeTab, setScopeTab] = useState('all'); // all | mine | warn
  const [vitalMetaByElder, setVitalMetaByElder] = useState({});

  const assignedList = useMemo(
    () => getAssignedElderlyForStaff(currentStaff?.id, shifts, families, currentStaff?.assignedElderIds),
    [currentStaff, shifts, families]
  );

  const loadLatestSnapshots = useCallback(async (eldersList) => {
    if (!Array.isArray(eldersList) || eldersList.length === 0) {
      setVitalMetaByElder({});
      return;
    }
    const entries = await Promise.all(
      eldersList.map(async (elder) => {
        const [vitalRes, watchRes] = await Promise.all([
          carenestApi.listVitalRecords(elder.id, 0, 1).catch(() => null),
          carenestApi.listSmartwatches(elder.id, 0, 1).catch(() => null),
        ]);
        const latestRecord = Array.isArray(vitalRes?.items) ? vitalRes.items[0] || null : null;
        const watch = Array.isArray(watchRes?.items) ? watchRes.items[0] || null : null;
        return [elder.id, { latestRecord, watch }];
      })
    );
    setVitalMetaByElder(Object.fromEntries(entries));
  }, []);

  useEffect(() => {
    loadLatestSnapshots(families);
  }, [families, loadLatestSnapshots]);

  const enrichedRows = useMemo(() => {
    return families.map((elder) => {
      const meta = vitalMetaByElder[elder.id] || {};
      const rec = meta.latestRecord || null;
      const watch = meta.watch || null;
      const hrLow = Number(watch?.minHeartRateSetup ?? 50);
      const hrHigh = Number(watch?.maxHeartRateSetup ?? 120);
      const spo2Min = Number(watch?.minSpo2Setup ?? 92);
      const heartRate = rec?.heartRate ?? (elder.bpm !== '--' ? elder.bpm : null);
      const spo2 = rec?.spo2 ?? (elder.spo2 !== '--' ? elder.spo2 : null);
      const measuredAt = rec?.measuredAt || null;
      const hasData = heartRate != null || spo2 != null;
      const outOfRange = hasData && isVitalOutOfRange(
        heartRate,
        spo2,
        hrLow,
        hrHigh,
        spo2Min,
        Boolean(rec?.isViolated || rec?.isAbnormal)
      );
      return {
        elder,
        watch,
        hrLow,
        hrHigh,
        spo2Min,
        heartRate,
        spo2,
        measuredAt,
        hasData,
        outOfRange,
      };
    });
  }, [families, vitalMetaByElder]);

  const assignedIds = useMemo(() => new Set(assignedList.map((e) => e.id)), [assignedList]);
  const warnRows = useMemo(() => enrichedRows.filter((row) => row.outOfRange), [enrichedRows]);
  const syncedCount = useMemo(() => enrichedRows.filter((row) => row.hasData).length, [enrichedRows]);

  const filteredRows = useMemo(() => {
    const base =
      scopeTab === 'mine'
        ? enrichedRows.filter((row) => assignedIds.has(row.elder.id))
        : scopeTab === 'warn'
          ? warnRows
          : enrichedRows;
    return base.filter(({ elder, watch }) =>
      match(elder.name, elder.cam, watch?.serialNumber || '', elder.address, elder.phone, elder.relative)
    );
  }, [enrichedRows, assignedIds, warnRows, scopeTab, match]);

  const openDetail = (row) => {
    setModal({
      title: `Chỉ số sức khỏe · ${row.elder.name}`,
      className: 'modal-vitals',
      content: <StaffVitalDetailModal elder={row.elder} watchConfig={row.watch} />,
    });
  };

  return (
    <>
      <PageHead title="Chỉ số sức khỏe">
        <Tabs
          value={scopeTab}
          onChange={setScopeTab}
          items={[
            ['all', `Tất cả (${enrichedRows.length})`],
            ['mine', `Hộ được giao (${assignedList.length})`],
            ['warn', `Vượt ngưỡng (${warnRows.length})`],
          ]}
        />
      </PageHead>

      <div className="grid-3">
        <div className="card">
          <small>Người cao tuổi theo dõi</small>
          <strong style={{ display: 'block', fontSize: 24, marginTop: 4 }}>{enrichedRows.length}</strong>
          <small>Thuộc phạm vi trạm trực Staff</small>
        </div>
        <div className="card">
          <small>Đã đồng bộ chỉ số từ đồng hồ</small>
          <strong style={{ display: 'block', fontSize: 24, marginTop: 4 }}>
            {syncedCount} / {enrichedRows.length}
          </strong>
          <small>Nhịp tim (bpm) &amp; Oxy máu (SpO2)</small>
        </div>
        <div className="card">
          <small>Cảnh báo vượt ngưỡng</small>
          <strong
            className={warnRows.length > 0 ? 'danger-text' : 'ok-text'}
            style={{ display: 'block', fontSize: 24, marginTop: 4 }}
          >
            {warnRows.length}
          </strong>
          <small>{warnRows.length > 0 ? 'Cần kiểm tra chi tiết biểu đồ' : 'Các chỉ số mới nhất ổn định'}</small>
        </div>
      </div>

      <div className="card flush">
        <Table
          head={['Người cao tuổi', 'Đồng hồ', 'Nhịp tim mới nhất', 'SpO2 mới nhất', 'Thời gian đo', 'Trạng thái', 'Thao tác']}
          empty={
            scopeTab === 'warn'
              ? 'Không có người cao tuổi nào vượt ngưỡng chỉ số.'
              : 'Chưa có người cao tuổi nào trong phạm vi hiển thị.'
          }
        >
          {filteredRows.map((row) => {
            const { elder, watch, hrLow, hrHigh, spo2Min, heartRate, spo2, measuredAt, hasData, outOfRange } = row;
            const hrBad = heartRate != null && (Number(heartRate) < hrLow || Number(heartRate) > hrHigh);
            const spo2Bad = spo2 != null && Number(spo2) < spo2Min;
            const serial = watch?.serialNumber || (elder.cam && elder.cam !== 'Chưa gán Camera' ? elder.cam : null);
            const connected = watch?.isConnected ?? elder.watchOnline;
            const battery = watch?.batteryPercent ?? elder.watchBattery;

            return (
              <tr key={elder.id}>
                <td>
                  <div className="row">
                    <Avatar src={elder.avatar} letter={elder.letter} tone={elder.tone} />
                    <div>
                      <b>
                        {elder.name}
                        {elder.age != null ? ` (${elder.age}t)` : ''}
                      </b>
                      <small>{elder.address}</small>
                    </div>
                  </div>
                </td>
                <td>
                  <b>{serial || 'Chưa gắn đồng hồ'}</b>
                  <small>
                    {connected ? 'Online' : 'Offline'}
                    {battery != null && battery !== '--' ? ` · Pin ${battery}%` : ''}
                  </small>
                </td>
                <td>
                  <strong className={hrBad ? 'danger-text' : undefined} style={{ fontSize: 15 }}>
                    {heartRate != null ? `${heartRate} bpm` : '--'}
                  </strong>
                  <small>Ngưỡng {hrLow}–{hrHigh} bpm</small>
                </td>
                <td>
                  <strong className={spo2Bad ? 'danger-text' : undefined} style={{ fontSize: 15 }}>
                    {spo2 != null ? `${spo2}%` : '--'}
                  </strong>
                  <small>Ngưỡng ≥ {spo2Min}%</small>
                </td>
                <td>
                  <small style={{ color: 'var(--text)' }}>
                    {measuredAt ? formatDateTime(measuredAt) : hasData ? 'Đã đồng bộ' : 'Chưa có dữ liệu'}
                  </small>
                </td>
                <td>
                  {!hasData ? (
                    <Badge tone="teal">Chưa có dữ liệu</Badge>
                  ) : outOfRange ? (
                    <Badge tone="red">Vượt ngưỡng</Badge>
                  ) : (
                    <Badge tone="green">Bình thường</Badge>
                  )}
                </td>
                <td>
                  <div className="row tight right">
                    <Button variant="outline" icon="monitoring" onClick={() => openDetail(row)}>
                      Chi tiết
                    </Button>
                  </div>
                </td>
              </tr>
            );
          })}
        </Table>
      </div>
    </>
  );
}
