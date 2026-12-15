import { useCallback, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Avatar, Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import {
  ALERT_SOURCES,
  ALERT_STATUS_META,
  SEVERITY_META,
  SHIFT_TYPES,
  statusTone,
} from '../data/constants.js';
import { formatRelativeTime, formatTimeHHMM } from '../services/alertService.js';
import { getAssignedElderlyForStaff } from '../services/shiftService.js';
import { useStore } from '../store.jsx';
import camera from '../assets/camera.jpg';

// Hook cung cấp các thao tác nhanh trên từng hộ người cao tuổi (xem hồ sơ, gọi người thân, mở Camera)
function useFamilyActions() {
  const { families, setModal, notify } = useStore();
  // Mở modal xem chi tiết hồ sơ y tế, thiết bị và SĐT khẩn cấp của người cao tuổi
  const detail = (id) => {
    const f = families.find((x) => x.id === id);
    if (!f) return;
    setModal({
      title: f.name,
      rows: [
        ['Địa chỉ', f.address],
        ['Người thân', `${f.relative} (${f.relation})`],
        ['Số điện thoại', f.phone],
        ['Camera', `${f.cam} · ${f.room}`],
        ['Đồng hồ', `${f.bpm} bpm · SpO2 ${f.spo2}% · Pin ${f.watchBattery}%`],
        ['Tiền sử y tế', f.medicalHistory],
        ['Trạng thái', f.status],
      ],
    });
  };

  // Mở modal gọi nhanh SĐT Người giám hộ của người cao tuổi
  const call = (id) => {
    const f = families.find((x) => x.id === id);
    if (f) notify(`Đang gọi ${f.relative} · ${f.phone}`);
  };

  // Chuyển hướng nhanh sang Camera Wall để xem trực tiếp hộ người cao tuổi
  const watch = (id) => {
    const f = families.find((x) => x.id === id);
    if (!f) return;
    setModal({
      title: `${f.cam} · ${f.room}`,
      content: (
        <div className="cam-view">
          <img src={camera} alt="Xem trực tiếp Camera" />
          <small>Hình ảnh Camera giám sát ({f.cam || 'N/A'}) đọc trực tiếp từ hệ thống.</small>
        </div>
      ),
    });
  };

  return { detail, call, watch };
}

// Trang Cảnh báo & SOS Thời gian thực dành cho Nhân viên trực ca (UC-16)
export function StaffAlerts() {
  const {
    alerts,
    families,
    staffs,
    shifts,
    currentStaff,
    liveConnected,
    acknowledgeAlert,
    refreshFromApi,
    match,
    notify,
  } = useStore();
  const { detail, call, watch } = useFamilyActions();
  const navigate = useNavigate();

  const [sourceTab, setSourceTab] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('OPEN');
  const [sortMode, setSortMode] = useState('PRIORITY'); // PRIORITY | LATEST
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(6);
  const [ackingId, setAckingId] = useState(null);

  const isMyActiveAlert = useCallback(
    (a) => {
      if (a.status !== 'ACKNOWLEDGED' || !currentStaff) return false;
      if (a.acknowledgedById && currentStaff.id) {
        return a.acknowledgedById === currentStaff.id;
      }
      return Boolean(a.acknowledgedBy && a.acknowledgedBy === currentStaff.fullName);
    },
    [currentStaff]
  );

  const myElderly = useMemo(
    () => getAssignedElderlyForStaff(currentStaff?.id, shifts, families),
    [currentStaff, shifts, families]
  );

  const openAlerts = useMemo(
    () => alerts.filter((a) => a.status === 'NEW' || a.status === 'ACKNOWLEDGED'),
    [alerts]
  );
  const newAlerts = useMemo(
    () =>
      alerts
        .filter((a) => a.status === 'NEW')
        .sort((a, b) => {
          const sevRank = (s) => (s === 'CRITICAL' ? 3 : s === 'HIGH' ? 2 : 1);
          const diff = sevRank(b.severity) - sevRank(a.severity);
          if (diff !== 0) return diff;
          return new Date(b.lastTriggeredAt || b.createdAt || 0) - new Date(a.lastTriggeredAt || a.createdAt || 0);
        }),
    [alerts]
  );
  const myProcessingAlerts = useMemo(
    () => alerts.filter((a) => isMyActiveAlert(a)),
    [alerts, isMyActiveAlert]
  );
  const closedCount = useMemo(
    () => alerts.filter((a) => a.status === 'RESOLVED' || a.status === 'FALSE_ALARM').length,
    [alerts]
  );

  const statusScopedAlerts = useMemo(
    () =>
      alerts.filter((a) => {
        if (statusFilter === 'OPEN' && !(a.status === 'NEW' || a.status === 'ACKNOWLEDGED')) return false;
        if (statusFilter === 'NEW' && a.status !== 'NEW') return false;
        if (statusFilter === 'MINE' && !isMyActiveAlert(a)) return false;
        if (statusFilter === 'ACKNOWLEDGED' && a.status !== 'ACKNOWLEDGED') return false;
        if (statusFilter === 'CLOSED' && !(a.status === 'RESOLVED' || a.status === 'FALSE_ALARM')) return false;

        const f = families.find((x) => x.id === a.elderlyId);
        const assigned = staffs.find((s) => s.id === a.assignedStaffId);
        return match(
          a.id,
          a.title,
          a.description,
          a.sourceType,
          f?.name,
          f?.cam,
          f?.phone,
          f?.relative,
          f?.address,
          assigned?.fullName
        );
      }),
    [alerts, statusFilter, families, staffs, isMyActiveAlert, match]
  );

  const sourceCounts = useMemo(() => {
    const counts = { ALL: statusScopedAlerts.length, WATCH_SOS: 0, WATCH_VITAL: 0, CAMERA_STROKE: 0, NO_RESPONSE: 0 };
    statusScopedAlerts.forEach((a) => {
      if (counts[a.sourceType] != null) counts[a.sourceType] += 1;
    });
    return counts;
  }, [statusScopedAlerts]);

  const list = useMemo(() => {
    const filtered =
      sourceTab === 'ALL'
        ? statusScopedAlerts
        : statusScopedAlerts.filter((a) => a.sourceType === sourceTab);

    return [...filtered].sort((a, b) => {
      const timeA = new Date(a.lastTriggeredAt || a.createdAt || 0).getTime();
      const timeB = new Date(b.lastTriggeredAt || b.createdAt || 0).getTime();
      if (sortMode === 'LATEST') {
        return timeB - timeA;
      }
      const statusRank = (st) => (st === 'NEW' ? 3 : st === 'ACKNOWLEDGED' ? 2 : 1);
      const sDiff = statusRank(b.status) - statusRank(a.status);
      if (sDiff !== 0) return sDiff;
      const sevRank = (sv) => (sv === 'CRITICAL' ? 3 : sv === 'HIGH' ? 2 : 1);
      const vDiff = sevRank(b.severity) - sevRank(a.severity);
      if (vDiff !== 0) return vDiff;
      return timeB - timeA;
    });
  }, [statusScopedAlerts, sourceTab, sortMode]);

  const totalPages = Math.max(1, Math.ceil(list.length / pageSize));
  const safePage = Math.min(page, totalPages);
  const pagedList = useMemo(() => {
    const start = (safePage - 1) * pageSize;
    return list.slice(start, start + pageSize);
  }, [list, safePage, pageSize]);

  const sortedMyElderly = useMemo(() => {
    const openElderIds = new Set(openAlerts.map((a) => a.elderlyId));
    return [...myElderly].sort((a, b) => {
      const aHas = openElderIds.has(a.id) ? 1 : 0;
      const bHas = openElderIds.has(b.id) ? 1 : 0;
      return bHas - aHas;
    });
  }, [myElderly, openAlerts]);

  const topUrgent = newAlerts[0] || null;
  const topUrgentElder = topUrgent ? families.find((x) => x.id === topUrgent.elderlyId) : null;
  const topUrgentSrc = topUrgent ? ALERT_SOURCES[topUrgent.sourceType] || ALERT_SOURCES.WATCH_SOS : null;

  // Đổi bộ lọc trạng thái (NEW / MINE / OPEN / CLOSED) từ 4 thẻ KPI và đưa về trang 1
  const changeStatusFilter = (next) => {
    setStatusFilter(next);
    setPage(1);
  };

  // Đổi tab lọc theo nguồn cảnh báo (SOS Đồng hồ / Sinh tồn / Camera / Không phản hồi)
  const changeSourceTab = (next) => {
    setSourceTab(next);
    setPage(1);
  };

  // Tiếp nhận xử lý cảnh báo (PATCH /api/v1/emergency-alerts/{id}/acknowledge) để khóa ca về Staff hiện tại và mở màn chi tiết
  const handleAck = async (alertId) => {
    if (ackingId) return;
    setAckingId(alertId);
    try {
      await acknowledgeAlert(alertId);
      navigate(`/staff/alerts/${alertId}`);
    } catch (err) {
      notify(err?.message || 'Không thể tiếp nhận xử lý cảnh báo.');
      await refreshFromApi();
    } finally {
      setAckingId(null);
    }
  };

  return (
    <>
      <PageHead
        title="Cảnh báo & SOS Thời gian thực"
        sub="Tiếp nhận tín hiệu SOS, sinh tồn và điều phối hỗ trợ người cao tuổi theo mức độ ưu tiên"
      >
        <div className="row wrap">
          <Badge tone={liveConnected ? 'green' : 'orange'}>
            {liveConnected ? 'Trực tuyến (SSE)' : 'Đang kết nối lại...'}
          </Badge>
        </div>
      </PageHead>

      {/* Tầng 1: Dải phản ứng khẩn cấp 1 chạm khi có cảnh báo chờ tiếp nhận */}
      {topUrgent && (
        <div className="urgent-sos-strip" role="alert">
          <div className="urgent-sos-info">
            <span className="urgent-sos-icon">
              <Icon name="emergency_home" size={22} />
            </span>
            <div className="grow">
              <div className="row tight wrap">
                <b className="danger-text" style={{ fontSize: 14.5 }}>
                  Đang có {newAlerts.length} cảnh báo CHỜ TIẾP NHẬN
                </b>
                <Badge tone="red">{topUrgentSrc?.short || 'Khẩn cấp'}</Badge>
                <small className="strong">
                  {formatTimeHHMM(topUrgent.lastTriggeredAt)} · {formatRelativeTime(topUrgent.lastTriggeredAt)}
                </small>
              </div>
              <div style={{ fontSize: 13.2, marginTop: 2, color: 'var(--text)' }}>
                Ưu tiên nhất: <b>{topUrgentElder?.name || topUrgent.elderFullName || 'Người cao tuổi'}</b> —{' '}
                {topUrgent.title}
                {topUrgentElder?.address ? ` · ${topUrgentElder.address}` : ''}
              </div>
            </div>
          </div>
          <div className="row tight wrap">
            <Button
              variant="danger"
              icon="how_to_reg"
              className="lg"
              disabled={ackingId === topUrgent.id}
              onClick={() => handleAck(topUrgent.id)}
            >
              {ackingId === topUrgent.id ? 'Đang tiếp nhận...' : 'Tiếp nhận xử lý ngay'}
            </Button>
            {statusFilter !== 'NEW' && (
              <Button variant="outline" icon="filter_list" className="lg" onClick={() => changeStatusFilter('NEW')}>
                Xem {newAlerts.length} ca chờ
              </Button>
            )}
          </div>
        </div>
      )}

      {/* Tầng 2: 4 KPI bấm lọc nhanh */}
      <div className="grid-4">
        <button
          type="button"
          className={`card voice-kpi kpi-btn ${statusFilter === 'NEW' ? 'active' : ''}`}
          onClick={() => changeStatusFilter(statusFilter === 'NEW' ? 'OPEN' : 'NEW')}
        >
          <span className={`square lg ${newAlerts.length > 0 ? 'red' : 'green'}`}>
            <Icon name="notifications_active" size={22} />
          </span>
          <div>
            <small>Chờ tiếp nhận</small>
            <strong>{newAlerts.length}</strong>
            <small className={newAlerts.length > 0 ? 'danger-text' : 'ok-text'}>
              {newAlerts.length > 0 ? 'Cần nhận xử lý ngay' : 'Không có ca chờ mới'}
            </small>
          </div>
        </button>

        <button
          type="button"
          className={`card voice-kpi kpi-btn ${statusFilter === 'MINE' ? 'active' : ''}`}
          onClick={() => changeStatusFilter(statusFilter === 'MINE' ? 'OPEN' : 'MINE')}
        >
          <span className="square lg orange">
            <Icon name="person_play" size={22} />
          </span>
          <div>
            <small>Của tôi đang xử lý</small>
            <strong>{myProcessingAlerts.length}</strong>
            <small>{currentStaff?.fullName || 'Ca trực hiện tại'}</small>
          </div>
        </button>

        <button
          type="button"
          className={`card voice-kpi kpi-btn ${statusFilter === 'OPEN' ? 'active' : ''}`}
          onClick={() => changeStatusFilter('OPEN')}
        >
          <span className="square lg teal">
            <Icon name="pending_actions" size={22} />
          </span>
          <div>
            <small>Tổng ca đang mở</small>
            <strong>{openAlerts.length}</strong>
            <small>Chờ nhận &amp; Đang xử lý</small>
          </div>
        </button>

        <button
          type="button"
          className={`card voice-kpi kpi-btn ${statusFilter === 'CLOSED' ? 'active' : ''}`}
          onClick={() => changeStatusFilter(statusFilter === 'CLOSED' ? 'OPEN' : 'CLOSED')}
        >
          <span className="square lg green">
            <Icon name="task_alt" size={22} />
          </span>
          <div>
            <small>Đã xử lý / Đóng</small>
            <strong>{closedCount}</strong>
            <small>Hoàn tất hoặc báo động giả</small>
          </div>
        </button>
      </div>

      {/* Thanh lọc nguồn & sắp xếp */}
      <div className="row between wrap">
        <Tabs
          value={sourceTab}
          onChange={changeSourceTab}
          items={[
            ['ALL', `Tất cả (${sourceCounts.ALL})`],
            ['WATCH_SOS', `SOS Đồng hồ (${sourceCounts.WATCH_SOS})`],
            ['WATCH_VITAL', `Sinh tồn (${sourceCounts.WATCH_VITAL})`],
            ['CAMERA_STROKE', `Camera (${sourceCounts.CAMERA_STROKE})`],
            ['NO_RESPONSE', `Không phản hồi (${sourceCounts.NO_RESPONSE})`],
          ]}
        />
        <div className="row tight">
          <small className="strong">Sắp xếp:</small>
          <select
            className="compact-select"
            value={sortMode}
            onChange={(e) => {
              setSortMode(e.target.value);
              setPage(1);
            }}
            aria-label="Sắp xếp cảnh báo"
          >
            <option value="PRIORITY">Ưu tiên khẩn cấp (Chờ nhận → SOS)</option>
            <option value="LATEST">Mới nhất lên đầu</option>
          </select>
        </div>
      </div>

      {/* Tầng 3: Bố cục 2 cột 72/28 */}
      <div className="alert-grid alert-grid-v2">
        <div className="stack">
          {!list.length && (
            <div className="card empty" style={{ padding: '44px 24px' }}>
              <Icon name="verified_user" size={40} />
              <h3 style={{ marginTop: 8 }}>Chưa có cảnh báo nào khớp bộ lọc</h3>
              <p style={{ marginTop: 4, color: 'var(--muted)' }}>
                Trạm trực đang kết nối realtime (SSE). Khi người cao tuổi bấm <b>SOS trên Đồng hồ</b>, cảnh báo sẽ tự xuất hiện ngay tại đây.
              </p>
            </div>
          )}

          {pagedList.map((a) => {
            const elder = families.find((x) => x.id === a.elderlyId);
            const assigned = staffs.find((s) => s.id === a.assignedStaffId);
            const srcMeta = ALERT_SOURCES[a.sourceType] || ALERT_SOURCES.WATCH_SOS;
            const sevMeta = SEVERITY_META[a.severity] || SEVERITY_META.HIGH;
            const stMeta = ALERT_STATUS_META[a.status] || ALERT_STATUS_META.NEW;
            const isClosed = a.status === 'RESOLVED' || a.status === 'FALSE_ALARM';
            const isCriticalOpen = a.severity === 'CRITICAL' && a.status === 'NEW';
            const lockedByOther =
              a.status === 'ACKNOWLEDGED' &&
              a.acknowledgedById &&
              currentStaff &&
              a.acknowledgedById !== currentStaff.id;
            const lockedByMe = isMyActiveAlert(a);
            const cardToneClass = isClosed
              ? 'sev-closed'
              : a.severity === 'CRITICAL'
                ? 'sev-critical'
                : 'sev-high';

            const bpm = a.vitalsSnapshot?.bpm ?? elder?.bpm;
            const spo2 = a.vitalsSnapshot?.spo2 ?? elder?.spo2;
            const hrAbnormal = typeof bpm === 'number' && (bpm >= 105 || bpm <= 50);
            const spo2Abnormal = typeof spo2 === 'number' && spo2 <= 93;

            return (
              <article className={`card alert-card alert-card-v2 ${cardToneClass} ${isCriticalOpen ? 'sos' : ''}`} key={a.id}>
                <div className={isCriticalOpen ? 'sos-top' : 'alert-row'}>
                  {isCriticalOpen ? (
                    <button
                      type="button"
                      className="snapshot snapshot-compact"
                      onClick={() => navigate(`/staff/alerts/${a.id}`)}
                      aria-label={`Xem chi tiết cảnh báo ${a.id}`}
                    >
                      <img src={camera} alt={elder?.room || 'Camera giám sát'} />
                      <span className="cam-id">{elder?.cam || 'CAM'}</span>
                      <span className="cam-time">{formatTimeHHMM(a.lastTriggeredAt)}</span>
                      <span className="cam-caption">{elder?.room || 'Camera phòng'}</span>
                    </button>
                  ) : (
                    <span className={`square lg ${srcMeta.tone}`}>
                      <Icon name={srcMeta.icon} size={22} />
                    </span>
                  )}

                  <div className="sos-body grow">
                    <div className="row between wrap">
                      <div className="row tight wrap">
                        <Badge tone={srcMeta.tone}>{srcMeta.short}</Badge>
                        <Badge tone={sevMeta.tone}>{sevMeta.label}</Badge>
                        <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
                        {a.occurrenceCount > 1 && (
                          <Badge tone="purple">×{a.occurrenceCount} lần</Badge>
                        )}
                        {a.isSimulated && <Badge tone="orange">Mô phỏng</Badge>}
                      </div>
                      <small className="strong">
                        {formatTimeHHMM(a.lastTriggeredAt)} · {formatRelativeTime(a.lastTriggeredAt)}
                      </small>
                    </div>

                    <h3 style={{ marginTop: 6, fontSize: 16 }}>
                      {elder?.name || a.elderFullName || a.elderlyId}{' '}
                      <span className="alert-sub">— {a.title}</span>
                    </h3>
                    <p style={{ marginTop: 3, color: 'var(--muted)', fontSize: 13.5 }}>{a.description}</p>

                    {/* Hộp thông số nhanh 1 ánh nhìn: Sinh tồn, Camera, Địa chỉ, SĐT người thân, Staff */}
                    <div className="alert-meta-bar alert-vitals-row">
                      {bpm != null && (
                        <span className={hrAbnormal ? 'danger-text' : ''}>
                          <Icon name="favorite" size={14} />
                          Nhịp tim: <b>{bpm} bpm</b>
                        </span>
                      )}
                      {spo2 != null && (
                        <span className={spo2Abnormal ? 'danger-text' : ''}>
                          <Icon name="spo2" size={14} />
                          SpO2: <b>{spo2}%</b>
                        </span>
                      )}
                      {elder?.address && (
                        <span>
                          <Icon name="location_on" size={14} />
                          <b className="dark">{elder.address}</b>
                        </span>
                      )}
                      {elder && (
                        <span>
                          <Icon name="call" size={14} />
                          Người thân: <b className="dark">{elder.relative}</b> ({elder.phone})
                        </span>
                      )}
                      <span>
                        <Icon name="badge" size={14} />
                        Phụ trách:{' '}
                        <b className="dark">
                          {assigned ? `${assigned.fullName} (${assigned.staffCode})` : (a.assignedStaffName || 'Chưa gán')}
                        </b>
                      </span>
                      {a.acknowledgedBy && (
                        <span className={lockedByOther ? 'warn-text' : 'ok-text'}>
                          <Icon name="lock" size={14} />
                          Đang khóa: <b>{a.acknowledgedBy}</b>
                        </span>
                      )}
                    </div>
                  </div>
                </div>

                {/* Thanh hành động phân cấp rõ ràng */}
                <div className="card-actions between">
                  <div className="row tight wrap">
                    {a.status === 'NEW' ? (
                      <Button
                        variant="danger"
                        icon="how_to_reg"
                        className="lg"
                        disabled={ackingId === a.id}
                        onClick={() => handleAck(a.id)}
                      >
                        {ackingId === a.id ? 'Đang tiếp nhận...' : 'Tiếp nhận xử lý ngay'}
                      </Button>
                    ) : lockedByMe ? (
                      <Link to={`/staff/alerts/${a.id}`} className="btn primary lg">
                        <Icon name="e911_emergency" size={16} />
                        Tiếp tục xử lý / Gọi 115
                      </Link>
                    ) : lockedByOther ? (
                      <Button variant="ghost" icon="lock" className="lg" disabled>
                        Đã khóa bởi {a.acknowledgedBy}
                      </Button>
                    ) : (
                      <Badge tone={stMeta.tone}>{stMeta.label}</Badge>
                    )}

                    {elder && (
                      <Button variant="outline" icon="call" className="lg" onClick={() => call(elder.id)}>
                        Gọi người thân
                      </Button>
                    )}
                  </div>

                  <div className="row tight">
                    {elder && (
                      <Button variant="tint" icon="person" className="lg" onClick={() => detail(elder.id)}>
                        Hồ sơ nhanh
                      </Button>
                    )}
                    {!lockedByMe && (
                      <Link to={`/staff/alerts/${a.id}`} className="btn outline lg">
                        <Icon name="open_in_new" size={16} />
                        {isClosed ? 'Xem báo cáo' : 'Xem chi tiết'}
                      </Link>
                    )}
                  </div>
                </div>
              </article>
            );
          })}

          {/* Phân trang gọn */}
          {list.length > 0 && (
            <div className="card flush">
              <div className="pagination">
                <div className="pagination-info">
                  <span>
                    Hiển thị {(safePage - 1) * pageSize + 1}–{Math.min(safePage * pageSize, list.length)} / {list.length} cảnh báo
                  </span>
                  <select
                    className="compact-select"
                    value={pageSize}
                    onChange={(e) => {
                      setPageSize(Number(e.target.value));
                      setPage(1);
                    }}
                    aria-label="Số cảnh báo mỗi trang"
                  >
                    <option value={6}>6 / trang</option>
                    <option value={10}>10 / trang</option>
                    <option value={20}>20 / trang</option>
                  </select>
                </div>
                <div className="pagination-controls">
                  <button
                    type="button"
                    className="page-btn"
                    disabled={safePage <= 1}
                    onClick={() => setPage((p) => Math.max(1, p - 1))}
                  >
                    ‹ Trước
                  </button>
                  {Array.from({ length: totalPages }, (_, idx) => idx + 1)
                    .filter((p) => p === 1 || p === totalPages || Math.abs(p - safePage) <= 1)
                    .map((p, i, arr) => (
                      <span key={p} className="row tight">
                        {i > 0 && p - arr[i - 1] > 1 && <span style={{ padding: '0 4px', color: 'var(--muted)' }}>…</span>}
                        <button
                          type="button"
                          className={`page-btn num ${p === safePage ? 'active' : ''}`}
                          onClick={() => setPage(p)}
                        >
                          {p}
                        </button>
                      </span>
                    ))}
                  <button
                    type="button"
                    className="page-btn"
                    disabled={safePage >= totalPages}
                    onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                  >
                    Sau ›
                  </button>
                </div>
              </div>
            </div>
          )}
        </div>

        {/* Cột phải (28%, sticky): Bảng Hỗ trợ nhanh */}
        <aside className="stack staff-side-sticky">
          {myProcessingAlerts.length > 0 && (
            <section className="card flush">
              <div className="card-head line">
                <h2><Icon name="person_play" size={19} />Ca tôi đang xử lý</h2>
                <Badge tone="orange">{myProcessingAlerts.length}</Badge>
              </div>
              {myProcessingAlerts.slice(0, 3).map((a) => {
                const elder = families.find((x) => x.id === a.elderlyId);
                const srcMeta = ALERT_SOURCES[a.sourceType] || ALERT_SOURCES.WATCH_SOS;
                return (
                  <div className="family alert-highlight" key={a.id}>
                    <div className="row between tight">
                      <b style={{ fontSize: 13.5 }}>{elder?.name || a.elderFullName || 'Người cao tuổi'}</b>
                      <Badge tone={srcMeta.tone}>{srcMeta.short}</Badge>
                    </div>
                    <small style={{ marginTop: 2 }}>
                      {formatTimeHHMM(a.lastTriggeredAt)} · {formatRelativeTime(a.lastTriggeredAt)}
                    </small>
                    <div className="row tight" style={{ marginTop: 8 }}>
                      <Link to={`/staff/alerts/${a.id}`} className="btn primary" style={{ flex: 1, justifyContent: 'center' }}>
                        <Icon name="open_in_new" size={14} />
                        Vào xử lý
                      </Link>
                      {elder && (
                        <Button variant="outline" onClick={() => call(elder.id)}>Gọi</Button>
                      )}
                    </div>
                  </div>
                );
              })}
            </section>
          )}

          <section className="card flush">
            <div className="card-head line">
              <h2><Icon name="family_restroom" size={19} />Hộ đang trực ({currentStaff?.staffCode})</h2>
              <Badge tone="teal">{sortedMyElderly.length} hộ</Badge>
            </div>
            {!sortedMyElderly.length ? (
              <div className="empty" style={{ padding: '18px 16px' }}>
                <small style={{ display: 'block', marginBottom: 10 }}>
                  <b>{currentStaff?.fullName}</b> hiện chưa có hộ nào trong ca trực đang mở.
                </small>
                <div className="stack" style={{ gap: 8 }}>
                  <Link to="/staff/camera-wall" className="btn tint" style={{ justifyContent: 'center' }}>
                    <Icon name="grid_view" size={15} />
                    Mở Camera Wall
                  </Link>
                  <Link to="/staff/families" className="btn outline" style={{ justifyContent: 'center' }}>
                    <Icon name="family_restroom" size={15} />
                    Xem tất cả hộ gia đình
                  </Link>
                </div>
              </div>
            ) : (
              sortedMyElderly.map((f) => {
                const hasAlert = openAlerts.some((a) => a.elderlyId === f.id);
                return (
                  <div className={`family ${hasAlert ? 'alert-highlight' : ''}`} key={f.id}>
                    <div className="row">
                      <Avatar src={f.avatar} letter={f.letter} tone={f.tone} />
                      <div className="grow">
                        <b>{f.name}</b>
                        <small>
                          {f.bpm} bpm · SpO2 {f.spo2}% · Ca {f.activeShift.shiftStart}–{f.activeShift.shiftEnd}
                        </small>
                      </div>
                      <Badge tone={hasAlert ? 'red' : statusTone[f.status]}>
                        {hasAlert ? 'Có cảnh báo' : f.status}
                      </Badge>
                    </div>
                    <div className="row between" style={{ marginTop: 6 }}>
                      <small>{f.relative} · {f.phone}</small>
                      <div className="row tight">
                        <Button variant="outline" onClick={() => detail(f.id)}>Hồ sơ</Button>
                        <Button variant="tint" onClick={() => watch(f.id)}>Cam</Button>
                        <Button variant="primary" onClick={() => call(f.id)}>Gọi</Button>
                      </div>
                    </div>
                  </div>
                );
              })
            )}
          </section>
        </aside>
      </div>
    </>
  );
}

// Trang danh sách Người cao tuổi được phân công trong ca trực của Staff
export function StaffFamilies() {
  const { families, shifts, currentStaff, match } = useStore();
  const { detail, call, watch } = useFamilyActions();
  const [scopeTab, setScopeTab] = useState('mine');

  const assignedList = useMemo(
    () => getAssignedElderlyForStaff(currentStaff?.id, shifts, families),
    [currentStaff, shifts, families]
  );

  const sourceList = scopeTab === 'mine' ? assignedList : families;
  const list = sourceList.filter((f) => match(f.name, f.cam, f.phone, f.relative, f.address));
  const vital = { red: 'danger-text', orange: 'warn-text', blue: 'ok-text', green: 'ok-text' };

  return (
    <>
      <PageHead
        title="Danh sách Người cao tuổi được phân công"
        sub={`Hiển thị các hộ gia đình theo lịch ca trực của ${currentStaff?.fullName} (${currentStaff?.staffCode}).`}
      >
        <Tabs
          value={scopeTab}
          onChange={setScopeTab}
          items={[
            ['mine', `Được giao cho tôi (${assignedList.length})`],
            ['all', `Toàn bộ hệ thống (${families.length})`],
          ]}
        />
      </PageHead>

      <div className="card flush">
        <Table
          head={['Người cao tuổi & Địa chỉ', 'Người thân khẩn cấp', 'Camera & Đồng hồ', 'Ca trực phụ trách', 'Trạng thái', 'Thao tác']}
          empty={
            scopeTab === 'mine'
              ? `${currentStaff?.fullName} hiện chưa được phân công hộ gia đình nào trong ca đang mở.`
              : 'Không có hồ sơ phù hợp.'
          }
        >
          {list.map((f) => {
            const activeShift = f.activeShift || shifts.find((s) => (s.status === 'ACTIVE' || s.status === 'SCHEDULED') && s.elderlyIds.includes(f.id));
            const shMeta = activeShift ? SHIFT_TYPES[activeShift.shiftType] : null;
            return (
              <tr key={f.id}>
                <td>
                  <div className="row">
                    <Avatar src={f.avatar} letter={f.letter} tone={f.tone} />
                    <div>
                      <b>{f.name}</b>
                      <small>{f.address}</small>
                    </div>
                  </div>
                </td>
                <td>
                  <b>{f.relative} ({f.relation})</b>
                  <small>{f.phone}</small>
                </td>
                <td>
                  {f.cam} · {f.room}
                  <small className={vital[statusTone[f.status]]}>
                    {f.bpm} bpm · SpO2 {f.spo2}% · Pin {f.watchBattery}%
                  </small>
                </td>
                <td>
                  {activeShift ? (
                    <>
                      <Badge tone={shMeta?.tone || 'teal'}>{shMeta?.label || activeShift.shiftType}</Badge>
                      <small>{activeShift.shiftStart} – {activeShift.shiftEnd}</small>
                    </>
                  ) : (
                    <Badge tone="orange">Chưa phân ca</Badge>
                  )}
                </td>
                <td><Badge tone={statusTone[f.status]}>{f.status}</Badge></td>
                <td>
                  <div className="row tight right">
                    <Button variant="outline" onClick={() => detail(f.id)}>Hồ sơ</Button>
                    <Button variant="tint" onClick={() => watch(f.id)}>Camera</Button>
                    <Button variant="primary" onClick={() => call(f.id)}>Gọi người thân</Button>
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
