import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import PackageCancelRequestsPanel from '../components/PackageCancelRequestsPanel.jsx';
import { carenestApi } from '../data/api.js';
import { useStore } from '../store.jsx';

function formatVnd(amount) {
  const num = Number(amount) || 0;
  return `${Math.round(num).toLocaleString('vi-VN')}đ`;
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

function formatShortUserId(id) {
  const clean = String(id || '').trim();
  if (!clean) return '';
  const m = clean.match(/^e0{7}-0{4}-0{4}-0{4}-0*(\d+)$/i);
  if (m) return `u${String(Number(m[1])).padStart(3, '0')}`;
  let h = 0;
  const lower = clean.toLowerCase();
  for (let i = 0; i < lower.length; i += 1) {
    h = (Math.imul(31, h) + lower.charCodeAt(i)) | 0;
  }
  return `u${(((h % 900) + 900) % 900) + 100}`;
}

const GRADE_META = {
  A: { label: 'Loại A · Như mới', tone: 'green' },
  B: { label: 'Loại B · Lỗi nhẹ', tone: 'orange' },
  C: { label: 'Loại C · Hư hỏng nặng', tone: 'red' },
  LOST: { label: 'Mất thiết bị', tone: 'red' },
};

const STATUS_META = {
  PENDING_INSPECTION: { label: 'Chờ kiểm tra', tone: 'orange' },
  INSPECTED_READY: { label: 'Đủ SL · Sẵn sàng hoàn tiền', tone: 'blue' },
  REFUNDED: { label: 'Đã hoàn tiền', tone: 'green' },
};

const LEGACY_PENDING_NOTE = 'Chờ Manager kiểm tra tình trạng thiết bị và xác nhận đủ số lượng.';

function InspectReturnModal({ item, policy, onUpdated, onClose }) {
  const isAlreadyInspected = Boolean(item.inspectedAt);
  const initialNote =
    !isAlreadyInspected || !item.inspectionNote || item.inspectionNote === LEGACY_PENDING_NOTE
      ? ''
      : item.inspectionNote;
  const [receivedCameraCount, setReceivedCameraCount] = useState(
    item.receivedCameraCount ?? item.expectedCameraCount
  );
  const [receivedWatchCount, setReceivedWatchCount] = useState(
    item.receivedWatchCount ?? item.expectedWatchCount
  );
  const [conditionGrade, setConditionGrade] = useState(isAlreadyInspected ? (item.conditionGrade || '') : '');
  const [inspectionNote, setInspectionNote] = useState(initialNote);
  const [preview, setPreview] = useState(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const returnReason = item.returnReason || 'EARLY_CANCEL';
  const monthsUsed = item.monthsUsed || 1;
  const quantityOk =
    Number(receivedCameraCount) >= (item.expectedCameraCount || 0) &&
    Number(receivedWatchCount) >= (item.expectedWatchCount || 0);
  const canRefund = Boolean(conditionGrade) && quantityOk;

  useEffect(() => {
    let cancelled = false;
    carenestApi
      .previewPackageDepreciation({
        devicePriceVnd: item.devicePriceVnd || policy?.devicePriceVnd || 6000000,
        monthsUsed: Number(monthsUsed) || 1,
        conditionGrade: conditionGrade || 'A',
        missingAccessories: 0,
      })
      .then((res) => {
        if (!cancelled) setPreview(res);
      })
      .catch(() => {
        if (!cancelled) setPreview(null);
      });
    return () => {
      cancelled = true;
    };
  }, [item.devicePriceVnd, policy?.devicePriceVnd, monthsUsed, conditionGrade]);

  const invoice = preview || {
    devicePriceVnd: item.devicePriceVnd || policy?.devicePriceVnd || 6000000,
    monthsUsed,
    trialMonths: policy?.trialMonths || 3,
    remainingRatePercent: item.remainingRatePercent ?? 70,
    depreciationVnd: item.depreciationVnd ?? 0,
    conditionGrade: conditionGrade || '',
    damageDeductionPercent: item.damageDeductionPercent ?? 0,
    damageDeductionVnd: item.damageDeductionVnd ?? 0,
    netRefundVnd: item.netRefundVnd ?? 0,
  };

  const submitInspection = async (refundNow) => {
    if (!conditionGrade) {
      setError('Vui lòng chọn tình trạng thiết bị trước khi lưu kiểm tra.');
      return;
    }
    setSaving(true);
    setError('');
    try {
      const updated = await carenestApi.inspectDeviceReturn(item.id, {
        receivedCameraCount: Number(receivedCameraCount) || 0,
        receivedWatchCount: Number(receivedWatchCount) || 0,
        returnReason,
        monthsUsed: Number(monthsUsed) || 1,
        conditionGrade,
        missingAccessories: 0,
        inspectionNote: inspectionNote.trim() || null,
        refundNow,
      });
      onUpdated(updated, refundNow);
    } catch (err) {
      setError(err?.message || 'Không thể lưu kết quả kiểm tra.');
      setSaving(false);
    }
  };

  const serialList = String(item.returnedSerials || '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);

  const gradeOptions = [
    {
      code: 'A',
      title: 'Loại A',
      sub: 'Như mới',
      deduct: `${policy?.gradeADeductionPercent ?? 0}%`,
      accent: '#15803d',
      bg: '#f0fdf4',
      border: '#86efac',
      icon: 'verified',
    },
    {
      code: 'B',
      title: 'Loại B',
      sub: 'Lỗi nhẹ',
      deduct: `-${policy?.gradeBDeductionPercent ?? 5}%`,
      accent: '#b45309',
      bg: '#fffbeb',
      border: '#fcd34d',
      icon: 'build',
    },
    {
      code: 'C',
      title: 'Loại C',
      sub: 'Hư hỏng nặng',
      deduct: `-${policy?.gradeCDeductionPercent ?? 50}%`,
      accent: '#b91c1c',
      bg: '#fef2f2',
      border: '#fca5a5',
      icon: 'report_problem',
    },
  ];

  return (
    <div className="stack" style={{ gap: 14 }}>
      {/* Header summary card */}
      <div
        style={{
          background: 'linear-gradient(135deg, #f0fdfa 0%, #f8fafc 100%)',
          border: '1px solid #ccfbf1',
          borderRadius: 14,
          padding: '12px 14px',
        }}
      >
        <div className="row between wrap" style={{ gap: 10, alignItems: 'flex-start' }}>
          <div className="row" style={{ gap: 10, alignItems: 'flex-start' }}>
            <span className="square teal" style={{ marginTop: 2 }}>
              <Icon name="person" size={18} />
            </span>
            <div>
              <div style={{ fontSize: 15, fontWeight: 700, color: '#0f172a' }}>
                {item.elderName}{' '}
                <span style={{ fontWeight: 600, fontSize: 13, color: '#0f766e' }}>
                  ({formatShortUserId(item.elderId)})
                </span>
              </div>
              <div className="row wrap" style={{ gap: 6, marginTop: 6 }}>
                <Badge tone={returnReason === 'EARLY_CANCEL' ? 'orange' : 'teal'}>
                  {returnReason === 'EARLY_CANCEL' ? 'Hủy sớm so với gói' : 'Hết chu kỳ sử dụng'}
                </Badge>
                <Badge tone="blue">{monthsUsed} tháng sử dụng</Badge>
                {serialList.map((sn) => (
                  <span
                    key={sn}
                    style={{
                      fontSize: 12,
                      fontWeight: 600,
                      padding: '2px 8px',
                      borderRadius: 99,
                      background: '#ffffff',
                      border: '1px solid #cbd5e1',
                      color: '#334155',
                    }}
                  >
                    {sn}
                  </span>
                ))}
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Received counts */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(2, minmax(0, 1fr))',
          gap: 10,
        }}
      >
        {[
          {
            key: 'camera',
            label: 'Camera',
            icon: 'videocam',
            expected: item.expectedCameraCount,
            value: receivedCameraCount,
            onChange: setReceivedCameraCount,
          },
          {
            key: 'watch',
            label: 'Smartwatch',
            icon: 'watch',
            expected: item.expectedWatchCount,
            value: receivedWatchCount,
            onChange: setReceivedWatchCount,
          },
        ].map((field) => (
          <div
            key={field.key}
            style={{
              background: '#ffffff',
              border: '1px solid #e2e8f0',
              borderRadius: 12,
              padding: '10px 12px',
            }}
          >
            <div className="row between" style={{ marginBottom: 8 }}>
              <span className="row" style={{ gap: 6, fontSize: 13, fontWeight: 700, color: '#1e293b' }}>
                <Icon name={field.icon} size={16} />
                {field.label}
              </span>
              <span
                style={{
                  fontSize: 12,
                  fontWeight: 600,
                  color: '#64748b',
                  background: '#f1f5f9',
                  padding: '2px 8px',
                  borderRadius: 99,
                }}
              >
                Cần trả: {field.expected}
              </span>
            </div>
            <input
              type="number"
              min={0}
              max={field.expected}
              value={field.value}
              onChange={(e) => field.onChange(e.target.value)}
              style={{
                width: '100%',
                boxSizing: 'border-box',
                padding: '8px 12px',
                borderRadius: 10,
                border: '1px solid #cbd5e1',
                background: '#f8fafc',
                fontSize: 14,
                fontWeight: 600,
                fontFamily: 'inherit',
                color: '#0f172a',
                outline: 'none',
              }}
            />
          </div>
        ))}
      </div>

      {/* Condition grade tactile cards */}
      <div>
        <div className="row between" style={{ marginBottom: 8 }}>
          <span style={{ fontSize: 13, fontWeight: 700, color: '#1e293b' }}>
            Tình trạng thiết bị (tự trừ % cấu hình gói)
          </span>
          {!conditionGrade && (
            <small style={{ color: '#d97706', fontWeight: 600 }}>Chưa chọn đánh giá</small>
          )}
        </div>
        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(3, minmax(0, 1fr))',
            gap: 10,
          }}
        >
          {gradeOptions.map((opt) => {
            const active = conditionGrade === opt.code;
            return (
              <button
                key={opt.code}
                type="button"
                onClick={() => {
                  setConditionGrade(opt.code);
                  setError('');
                }}
                style={{
                  textAlign: 'left',
                  padding: '10px 12px',
                  borderRadius: 12,
                  border: active ? `2px solid ${opt.accent}` : '1px solid #e2e8f0',
                  background: active ? opt.bg : '#ffffff',
                  cursor: 'pointer',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: 8,
                  transition: 'all 0.15s ease',
                }}
              >
                <div className="row" style={{ gap: 8 }}>
                  <Icon name={opt.icon} size={18} />
                  <div>
                    <div style={{ fontSize: 13, fontWeight: 700, color: active ? opt.accent : '#0f172a' }}>
                      {opt.title}
                    </div>
                    <small style={{ color: '#64748b', display: 'block', lineHeight: 1.25 }}>
                      {opt.sub}
                    </small>
                  </div>
                </div>
                <span
                  style={{
                    fontSize: 12,
                    fontWeight: 700,
                    padding: '2px 8px',
                    borderRadius: 99,
                    background: active ? '#ffffff' : '#f1f5f9',
                    color: active ? opt.accent : '#475569',
                    whiteSpace: 'nowrap',
                  }}
                >
                  {opt.deduct}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Note */}
      <div>
        <div style={{ fontSize: 13, fontWeight: 700, color: '#1e293b', marginBottom: 6 }}>
          Ghi chú
        </div>
        <textarea
          rows={2}
          value={inspectionNote}
          onChange={(e) => setInspectionNote(e.target.value)}
          placeholder="Nhập ghi chú kiểm tra tình trạng thiết bị (nếu có)..."
          style={{
            width: '100%',
            boxSizing: 'border-box',
            padding: '10px 14px',
            borderRadius: 12,
            border: '1px solid #cbd5e1',
            background: '#f8fafc',
            fontSize: 13.5,
            fontFamily: 'inherit',
            color: '#0f172a',
            resize: 'none',
            outline: 'none',
            lineHeight: 1.45,
          }}
        />
      </div>

      {/* Refund invoice card */}
      <div
        style={{
          borderRadius: 14,
          border: '1px solid #a7f3d0',
          background: 'linear-gradient(180deg, #f0fdf4 0%, #ecfdf5 100%)',
          padding: '12px 14px',
        }}
      >
        <div
          className="row between"
          style={{
            fontSize: 12,
            fontWeight: 700,
            textTransform: 'uppercase',
            letterSpacing: '0.04em',
            color: '#047857',
            marginBottom: 8,
          }}
        >
          <span>Hóa đơn hoàn trả theo cấu hình gói</span>
          <span>{item.requestCode}</span>
        </div>
        <div className="stack" style={{ gap: 6, fontSize: 13.5, fontVariantNumeric: 'tabular-nums' }}>
          <div className="row between">
            <span style={{ color: '#334155' }}>Giá bộ thiết bị gốc theo gói</span>
            <b>{formatVnd(invoice.devicePriceVnd)}</b>
          </div>
          <div className="row between">
            <span style={{ color: '#334155' }}>
              Khấu hao chu kỳ ({invoice.monthsUsed} / {invoice.trialMonths} tháng · còn {invoice.remainingRatePercent}%)
            </span>
            <b>-{formatVnd(invoice.depreciationVnd)}</b>
          </div>
          <div className="row between">
            <span style={{ color: '#334155' }}>
              Trừ lỗi / hư hỏng (
              {conditionGrade
                ? `Loại ${invoice.conditionGrade} · ${invoice.damageDeductionPercent}%`
                : 'Chưa chọn tình trạng'}
              )
            </span>
            <b style={{ color: conditionGrade && invoice.damageDeductionVnd > 0 ? '#dc2626' : '#475569' }}>
              -{formatVnd(conditionGrade ? invoice.damageDeductionVnd : 0)}
            </b>
          </div>
          <div
            className="row between"
            style={{
              marginTop: 6,
              paddingTop: 10,
              borderTop: '1px dashed #6ee7b7',
              alignItems: 'center',
            }}
          >
            <b style={{ fontSize: 14, color: '#064e3b' }}>Số tiền hoàn lại cho khách</b>
            <b style={{ fontSize: 20, color: '#059669' }}>{formatVnd(invoice.netRefundVnd)}</b>
          </div>
        </div>
      </div>

      {error && <div className="import-error">{error}</div>}
      {!quantityOk && (
        <div className="import-error">
          Số lượng thiết bị nhận lại chưa đủ ({Number(receivedCameraCount) + Number(receivedWatchCount)}/{item.expectedTotalDevices}).
        </div>
      )}

      <div
        className="row between wrap"
        style={{ gap: 8, paddingTop: 10, borderTop: '1px solid #e2e8f0' }}
      >
        <Button variant="outline" onClick={onClose} disabled={saving}>Đóng</Button>
        <Button
          variant="primary"
          icon="payments"
          disabled={saving || !canRefund}
          onClick={() => submitInspection(true)}
        >
          {saving ? 'Đang xử lý...' : 'Kiểm tra xong & Hoàn tiền ngay'}
        </Button>
      </div>
    </div>
  );
}

export default function DeviceConditionManagement() {
  const { match, notify, setModal } = useStore();
  const [summary, setSummary] = useState(null);
  const [policy, setPolicy] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const pageSize = 4;

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [retRes, polRes] = await Promise.allSettled([
        carenestApi.listDeviceReturns(),
        carenestApi.getPackagePolicy(),
      ]);
      if (retRes.status === 'fulfilled') {
        setSummary(retRes.value || null);
      } else {
        setError(retRes.reason?.message || 'Không thể tải danh sách kiểm tra thiết bị.');
      }
      if (polRes.status === 'fulfilled') {
        setPolicy(polRes.value?.policy || null);
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadData();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadData]);

  const filteredItems = useMemo(() => {
    const list = summary?.items || [];
    return list.filter((item) => {
      if (statusFilter !== 'ALL' && item.status !== statusFilter) return false;
      return match(
        item.requestCode,
        item.elderName || '',
        formatShortUserId(item.elderId),
        item.returnedSerials || '',
        item.conditionGrade || '',
        item.status || ''
      );
    });
  }, [summary, statusFilter, match]);

  const totalPages = Math.max(1, Math.ceil(filteredItems.length / pageSize));
  const currentPage = Math.min(page, totalPages);
  const pagedItems = useMemo(
    () => filteredItems.slice((currentPage - 1) * pageSize, currentPage * pageSize),
    [filteredItems, currentPage]
  );

  const openInspectModal = (item) => {
    setModal({
      title: `Kiểm tra tình trạng thiết bị · ${item.requestCode}`,
      className: 'modal-wide',
      hideFooter: true,
      content: (
        <InspectReturnModal
          item={item}
          policy={policy}
          onClose={() => setModal(null)}
          onUpdated={async (updated, refunded) => {
            setModal(null);
            notify(
              refunded
                ? `Đã hoàn tất kiểm tra & hoàn ${formatVnd(updated?.netRefundVnd)} cho ${updated?.elderName}.`
                : `Đã lưu kết quả kiểm tra phiếu ${updated?.requestCode}.`
            );
            await loadData();
          }}
        />
      ),
    });
  };

  const handleCompleteRefund = async (item) => {
    if (!window.confirm(`Xác nhận đã nhận đủ thiết bị và hoàn ${formatVnd(item.netRefundVnd)} cho ${item.elderName}?`)) {
      return;
    }
    try {
      const updated = await carenestApi.refundDeviceReturn(item.id);
      notify(`Đã hoàn ${formatVnd(updated?.netRefundVnd)} theo đúng cấu hình gói.`);
      await loadData();
    } catch (err) {
      notify(err?.message || 'Không thể xác nhận hoàn tiền.');
    }
  };

  return (
    <>
      <PageHead
        title="Quản lý tình trạng thiết bị"
        sub="Tự động tiếp nhận phiếu khi khách hủy sớm trên App hoặc đến hạn hết chu kỳ theo ngày đăng ký"
      />

      <div className="stack">

        <div
          className="grid-2"
          style={{ gridTemplateColumns: 'minmax(0, 0.9fr) minmax(0, 1.1fr)', gap: 14, alignItems: 'stretch' }}
        >
          <PackageCancelRequestsPanel onResolved={loadData} />

          <div
            className="card flush"
            style={{ display: 'flex', flexDirection: 'column', height: '100%' }}
          >
            <div className="card-head pad" style={{ flexWrap: 'wrap', gap: 10, minHeight: 58 }}>
              <h2>Danh sách kiểm tra &amp; hoàn trả thiết bị</h2>
              <select
                className="compact-select"
                value={statusFilter}
                onChange={(e) => {
                  setStatusFilter(e.target.value);
                  setPage(1);
                }}
              >
                <option value="ALL">Tất cả trạng thái</option>
                <option value="PENDING_INSPECTION">Chờ kiểm tra</option>
                <option value="REFUNDED">Đã hoàn tiền</option>
              </select>
            </div>

            {error ? (
              <div className="empty" style={{ padding: 24, color: '#b91c1c' }}>{error}</div>
            ) : (
              <>
                <div className="equal-cols-table" style={{ flex: 1 }}>
                  <Table
                    head={[
                      'Mã phiếu & Lý do',
                      'Người dùng & Serial',
                      'Số lượng',
                      'Tình trạng',
                    ]}
                    empty={loading ? 'Đang tải phiếu kiểm tra...' : 'Chưa có yêu cầu trả thiết bị nào.'}
                  >
                    {pagedItems.map((item) => {
                    const gradeMeta = GRADE_META[item.conditionGrade] || GRADE_META.A;
                    const statusMeta = STATUS_META[item.status] || { label: item.status, tone: 'teal' };
                    const qtyTone = !item.inspectedAt ? 'orange' : (item.quantityComplete ? 'green' : 'red');
                    const qtyLabel = !item.inspectedAt
                      ? `${item.receivedTotalDevices}/${item.expectedTotalDevices} Chờ kiểm`
                      : `${item.receivedTotalDevices}/${item.expectedTotalDevices} ${item.quantityComplete ? 'Đủ SL' : 'Chưa đủ'}`;
                    return (
                      <tr key={item.id}>
                        <td>
                          <b>{item.requestCode}</b>
                          <div style={{ marginTop: 4 }}>
                            <Badge tone={item.returnReason === 'EARLY_CANCEL' ? 'orange' : 'teal'}>
                              {item.returnReason === 'EARLY_CANCEL' ? 'Hủy sớm' : 'Hết chu kỳ'} · {item.monthsUsed} tháng
                            </Badge>
                          </div>
                        </td>
                        <td>
                          <div style={{ fontWeight: 700, fontSize: 13.5, lineHeight: 1.3 }}>
                            {item.elderName}{' '}
                            <span style={{ fontWeight: 600, fontSize: 12.5, opacity: 0.7 }}>
                              ({formatShortUserId(item.elderId)})
                            </span>
                          </div>
                          <small style={{ display: 'block', opacity: 0.75 }}>{item.returnedSerials || '—'}</small>
                          <small style={{ display: 'block', opacity: 0.6 }}>{formatDateTime(item.createdAt)}</small>
                        </td>
                        <td>
                          <Badge tone={qtyTone}>{qtyLabel}</Badge>
                          <small style={{ display: 'block', opacity: 0.7, marginTop: 4 }}>
                            Cam: {item.receivedCameraCount}/{item.expectedCameraCount} · Watch: {item.receivedWatchCount}/{item.expectedWatchCount}
                          </small>
                        </td>
                        <td>
                          <div
                            style={{
                              display: 'flex',
                              flexDirection: 'column',
                              alignItems: 'flex-start',
                              gap: 5,
                            }}
                          >
                            {item.inspectedAt ? (
                              <Badge tone={gradeMeta.tone}>{gradeMeta.label}</Badge>
                            ) : (
                              <Badge tone="orange">Chưa kiểm tra</Badge>
                            )}
                            {item.status === 'REFUNDED' ? (
                              <Badge tone={statusMeta.tone}>{statusMeta.label}</Badge>
                            ) : (
                              <div className="row wrap" style={{ gap: 6 }}>
                                <Button variant="soft" icon="fact_check" onClick={() => openInspectModal(item)}>
                                  Kiểm tra
                                </Button>
                                {item.status === 'INSPECTED_READY' && (item.quantityComplete || item.conditionGrade === 'LOST') && (
                                  <Button variant="primary" icon="payments" onClick={() => handleCompleteRefund(item)}>
                                    Hoàn tiền
                                  </Button>
                                )}
                              </div>
                            )}
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                  </Table>
                </div>
                <div
                  className="row between"
                  style={{
                    marginTop: 'auto',
                    padding: '10px 14px',
                    borderTop: '1px solid var(--line)',
                    background: '#fafafa',
                  }}
                >
                  <small style={{ color: '#64748b', fontWeight: 600 }}>
                    Trang {currentPage} / {totalPages}
                  </small>
                  <div className="row" style={{ gap: 6 }}>
                    <Button
                      variant="outline"
                      icon="chevron_left"
                      disabled={currentPage <= 1}
                      onClick={() => setPage((p) => Math.max(1, p - 1))}
                    >
                      Trước
                    </Button>
                    <Button
                      variant="outline"
                      disabled={currentPage >= totalPages}
                      onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                    >
                      Sau <Icon name="chevron_right" size={16} />
                    </Button>
                  </div>
                </div>
              </>
            )}
          </div>
        </div>
      </div>
    </>
  );
}
