import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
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

const CATEGORY_LABELS = {
  DEVICE_PACKAGE: 'Gói thiết bị',
  CARE_BOOKING: 'Đặt lịch chăm sóc',
  TRIAL_RETURN_REFUND: 'Hoàn trả & Khấu hao',
  MONTHLY_SUBSCRIPTION: 'Phí duy trì tháng',
  SUPPLIER_PURCHASE: 'Chi nhập kho thiết bị',
  CAREGIVER_PAYOUT: 'Chi trả Caregiver / Nhân sự',
  OPERATIONAL_EXPENSE: 'Chi phí vận hành / Bảo trì',
  OTHER: 'Khác',
};

const OUTFLOW_CATEGORIES = new Set([
  'TRIAL_RETURN_REFUND',
  'SUPPLIER_PURCHASE',
  'CAREGIVER_PAYOUT',
  'OPERATIONAL_EXPENSE',
]);

const STATUS_META = {
  COMPLETED: { label: 'Hoàn tất', tone: 'green' },
  PENDING: { label: 'Chờ xác nhận', tone: 'orange' },
  REFUNDED: { label: 'Đã hoàn tiền', tone: 'blue' },
  CANCELLED: { label: 'Đã hủy', tone: 'red' },
};

function CreateTransactionModal({ elders, onCreated, onClose }) {
  const [category, setCategory] = useState('SUPPLIER_PURCHASE');
  const [elderId, setElderId] = useState(elders[0]?.id || '');
  const [title, setTitle] = useState('Chi nhập kho thiết bị từ nhà cung cấp');
  const [grossAmountVnd, setGrossAmountVnd] = useState(6000000);
  const [monthsUsed, setMonthsUsed] = useState(3);
  const [conditionGrade, setConditionGrade] = useState('A');
  const [missingAccessories, setMissingAccessories] = useState(0);
  const [paymentMethod, setPaymentMethod] = useState('BANK_TRANSFER');
  const [note, setNote] = useState('');
  const [preview, setPreview] = useState(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const isRefund = category === 'TRIAL_RETURN_REFUND';
  const isOutflow = OUTFLOW_CATEGORIES.has(category);
  const direction = isRefund ? 'REFUND' : isOutflow ? 'OUTFLOW' : 'INFLOW';

  useEffect(() => {
    if (!isRefund) {
      return undefined;
    }
    let cancelled = false;
    carenestApi
      .previewPackageDepreciation({
        devicePriceVnd: Number(grossAmountVnd) || 6000000,
        monthsUsed: Number(monthsUsed) || 3,
        conditionGrade,
        missingAccessories: Number(missingAccessories) || 0,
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
  }, [isRefund, grossAmountVnd, monthsUsed, conditionGrade, missingAccessories]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!title.trim()) {
      setError('Vui lòng nhập nội dung giao dịch.');
      return;
    }
    setSaving(true);
    setError('');
    try {
      const created = await carenestApi.createManagerTransaction({
        elderId: elderId || null,
        category,
        direction,
        title: title.trim(),
        grossAmountVnd: Number(grossAmountVnd) || 0,
        monthsUsed: isRefund ? Number(monthsUsed) || 3 : null,
        conditionGrade: isRefund ? conditionGrade : 'A',
        missingAccessories: isRefund ? Number(missingAccessories) || 0 : 0,
        paymentMethod,
        note: note.trim() || null,
      });
      onCreated(created);
    } catch (err) {
      setError(err?.message || 'Không thể tạo giao dịch.');
      setSaving(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} className="stack">
      <div className="grid-2 form">
        <label>
          Loại dòng tiền &amp; Giao dịch
          <select
            value={category}
            onChange={(e) => {
              const next = e.target.value;
              setCategory(next);
              if (next === 'SUPPLIER_PURCHASE') {
                setTitle('Chi nhập kho thiết bị từ nhà cung cấp');
                setPaymentMethod('BANK_TRANSFER');
                setElderId('');
              } else if (next === 'CAREGIVER_PAYOUT') {
                setTitle('Chi trả công Caregiver / Nhân sự');
                setPaymentMethod('BANK_TRANSFER');
                setElderId('');
              } else if (next === 'OPERATIONAL_EXPENSE') {
                setTitle('Chi phí vận hành / Bảo trì hệ thống');
                setPaymentMethod('BANK_TRANSFER');
                setElderId('');
              } else if (next === 'TRIAL_RETURN_REFUND') {
                setTitle('Hoàn trả thiết bị dùng thử');
                setPaymentMethod('BANK_REFUND');
              } else if (next === 'DEVICE_PACKAGE') {
                setTitle('Thu tiền gói thiết bị mới');
                setPaymentMethod('QR_TRANSFER');
              } else if (next === 'MONTHLY_SUBSCRIPTION') {
                setTitle('Thu phí dịch vụ hàng tháng');
                setPaymentMethod('QR_TRANSFER');
              } else if (next === 'CARE_BOOKING') {
                setTitle('Thu phí đặt lịch chăm sóc');
                setPaymentMethod('QR_TRANSFER');
              }
            }}
          >
            <optgroup label="Dòng tiền ĐI (Chi phí &amp; Hoàn trả)">
              <option value="SUPPLIER_PURCHASE">Chi nhập kho thiết bị (Nhà cung cấp)</option>
              <option value="CAREGIVER_PAYOUT">Chi trả Caregiver / Nhân sự</option>
              <option value="OPERATIONAL_EXPENSE">Chi phí vận hành / Bảo trì</option>
              <option value="TRIAL_RETURN_REFUND">Hoàn trả thiết bị (Tính khấu hao Backend)</option>
            </optgroup>
            <optgroup label="Dòng tiền ĐẾN (Doanh thu)">
              <option value="DEVICE_PACKAGE">Thu tiền gói thiết bị</option>
              <option value="MONTHLY_SUBSCRIPTION">Thu phí dịch vụ hàng tháng</option>
              <option value="CARE_BOOKING">Thu phí đặt lịch chăm sóc</option>
            </optgroup>
          </select>
        </label>
        <label>
          Hồ sơ người cao tuổi
          <select value={elderId} onChange={(e) => setElderId(e.target.value)}>
            <option value="">-- Không gắn hồ sơ cụ thể --</option>
            {elders.map((el) => (
              <option key={el.id} value={el.id}>
                {el.fullName}
              </option>
            ))}
          </select>
        </label>
        <label>
          Nội dung giao dịch *
          <input value={title} onChange={(e) => setTitle(e.target.value)} />
        </label>
        <label>
          {isRefund
            ? 'Giá trị bộ thiết bị gốc (VNĐ)'
            : isOutflow
              ? 'Số tiền chi đi (VNĐ)'
              : 'Số tiền thu đến (VNĐ)'}
          <input
            type="number"
            min={0}
            step={50000}
            value={grossAmountVnd}
            onChange={(e) => setGrossAmountVnd(Number(e.target.value))}
          />
        </label>
      </div>

      {isRefund && (
        <div className="stack">
          <div className="grid-3 form">
            <label>
              Số tháng đã sử dụng
              <input
                type="number"
                min={1}
                max={24}
                value={monthsUsed}
                onChange={(e) => setMonthsUsed(Number(e.target.value))}
              />
            </label>
            <label>
              Tình trạng thiết bị
              <select value={conditionGrade} onChange={(e) => setConditionGrade(e.target.value)}>
                <option value="A">Loại A — Như mới</option>
                <option value="B">Loại B — Trầy xước nhẹ</option>
                <option value="C">Loại C — Hư hại nặng</option>
                <option value="LOST">Mất thiết bị</option>
              </select>
            </label>
            <label>
              Số phụ kiện/sạc thiếu
              <input
                type="number"
                min={0}
                max={10}
                value={missingAccessories}
                onChange={(e) => setMissingAccessories(Number(e.target.value))}
              />
            </label>
          </div>

          {preview && (
            <div className="info-box">
              <div className="row between">
                <span>Tỷ lệ còn lại ({preview.monthsUsed} / {preview.trialMonths} tháng · mốc {preview.refundRatePercent}%)</span>
                <b>{preview.remainingRatePercent}%</b>
              </div>
              <div className="row between">
                <span>Khấu hao theo thời gian sử dụng</span>
                <b>-{formatVnd(preview.depreciationVnd)}</b>
              </div>
              <div className="row between">
                <span>Khấu trừ hư hại (Loại {preview.conditionGrade} · {preview.damageDeductionPercent}%)</span>
                <b>-{formatVnd(preview.damageDeductionVnd)}</b>
              </div>
              <div className="row between">
                <span>Phí thiếu phụ kiện ({preview.missingAccessories} món)</span>
                <b>-{formatVnd(preview.accessoryDeductionVnd)}</b>
              </div>
              <div className="row between" style={{ marginTop: 4 }}>
                <b>Số tiền hoàn trả thực tế</b>
                <b className="ok-text">{formatVnd(preview.netRefundVnd)}</b>
              </div>
            </div>
          )}
        </div>
      )}

      <div className="grid-2 form">
        <label>
          Phương thức thanh toán
          <select value={paymentMethod} onChange={(e) => setPaymentMethod(e.target.value)}>
            <option value="QR_TRANSFER">Chuyển khoản QR</option>
            <option value="BANK_TRANSFER">Chuyển khoản ngân hàng (Chi / NCC)</option>
            <option value="BANK_REFUND">Chuyển khoản hoàn tiền</option>
            <option value="CASH">Tiền mặt tại trung tâm</option>
          </select>
        </label>
        <label>
          Ghi chú
          <input value={note} onChange={(e) => setNote(e.target.value)} placeholder="Ghi chú nội bộ Manager..." />
        </label>
      </div>

      {error && <div className="import-error">{error}</div>}

      <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
        <Button variant="outline" onClick={onClose} disabled={saving}>
          Hủy
        </Button>
        <Button type="submit" variant="primary" icon="save" disabled={saving}>
          {saving ? 'Đang lưu...' : 'Ghi nhận giao dịch'}
        </Button>
      </div>
    </form>
  );
}

export default function ManagerRevenue() {
  const { elders, match, notify, setModal } = useStore();
  const [summary, setSummary] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('ALL');
  const [directionFilter, setDirectionFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');

  const loadRevenue = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await carenestApi.getManagerRevenue();
      setSummary(data || null);
    } catch (err) {
      setError(err?.message || 'Không thể tải dữ liệu doanh thu từ Backend.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      loadRevenue();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [loadRevenue]);

  const transactions = useMemo(() => {
    const list = summary?.transactions || [];
    return list.filter((tx) => {
      if (directionFilter === 'INFLOW' && tx.direction !== 'INFLOW') return false;
      if (directionFilter === 'OUTFLOW' && tx.direction === 'INFLOW') return false;
      if (categoryFilter !== 'ALL' && tx.category !== categoryFilter) return false;
      if (statusFilter !== 'ALL' && tx.status !== statusFilter) return false;
      return match(
        tx.transactionCode,
        tx.title,
        tx.elderName || '',
        tx.category,
        tx.direction,
        tx.status,
        tx.note || ''
      );
    });
  }, [summary, directionFilter, categoryFilter, statusFilter, match]);

  const openCreateModal = () => {
    setModal({
      title: 'Ghi nhận giao dịch / Tính khấu hao hoàn trả',
      className: 'modal-wide',
      content: (
        <CreateTransactionModal
          elders={elders || []}
          onClose={() => setModal(null)}
          onCreated={async (tx) => {
            setModal(null);
            notify(`Đã ghi nhận giao dịch ${tx?.transactionCode || ''}.`);
            await loadRevenue();
          }}
        />
      ),
    });
  };

  const handleStatusChange = async (tx, nextStatus) => {
    try {
      await carenestApi.updateTransactionStatus(tx.id, { status: nextStatus });
      notify(`Đã cập nhật trạng thái giao dịch ${tx.transactionCode}.`);
      await loadRevenue();
    } catch (err) {
      notify(err?.message || 'Không thể cập nhật trạng thái giao dịch.');
    }
  };

  return (
    <>
      <PageHead
        title="Quản lý Doanh thu &amp; Dòng tiền"
        sub="Nắm bắt lợi nhuận ròng, dòng tiền đến (gói thiết bị, đặt lịch) và dòng tiền đi (nhập thiết bị nhà cung cấp, chi trả Caregiver, hoàn trả khấu hao)"
      >
        <Button variant="primary" icon="add" className="lg" onClick={openCreateModal}>
          Ghi nhận Thu / Chi
        </Button>
      </PageHead>

      <div className="stack">
        <div className="grid-4">
          <section className="card">
            <small>Dòng tiền ĐẾN (Đã thu)</small>
            <h2 className="ok-text" style={{ marginTop: 6 }}>
              +{formatVnd(summary?.totalGrossRevenueVnd)}
            </h2>
            <small>
              {summary?.completedCount ?? 0} giao dịch hoàn tất
              {summary?.pendingInflowVnd > 0 ? ` · Chờ thu: ${formatVnd(summary.pendingInflowVnd)}` : ''}
            </small>
          </section>
          <section className="card">
            <small>Dòng tiền ĐI (Chi &amp; Hoàn)</small>
            <h2 style={{ marginTop: 6, color: '#dc2626' }}>
              -{formatVnd(summary?.totalOutflowVnd ?? summary?.totalRefundsVnd)}
            </h2>
            <small>
              Chi kho/vận hành: {formatVnd(summary?.totalOperatingOutflowVnd)} · Hoàn: {formatVnd(summary?.totalRefundsVnd)}
            </small>
          </section>
          <section className="card">
            <small>Lợi nhuận ròng (Đến - Đi)</small>
            <h2
              style={{
                marginTop: 6,
                color: (summary?.netRevenueVnd ?? 0) >= 0 ? '#0f766e' : '#dc2626',
              }}
            >
              {formatVnd(summary?.netRevenueVnd)}
            </h2>
            <small>{summary?.pendingCount ?? 0} giao dịch chờ xử lý</small>
          </section>
          <section className="card">
            <small>Quỹ nâng cấp thiết bị</small>
            <h2 style={{ marginTop: 6, color: '#0f766e' }}>
              {formatVnd(summary?.totalUpgradeFundVnd)}
            </h2>
            <small>Khấu hao ghi nhận: {formatVnd(summary?.totalDepreciationVnd)}</small>
          </section>
        </div>

        <div className="card flush">
          <div className="card-head pad" style={{ flexWrap: 'wrap', gap: 10 }}>
            <h2>Sổ dòng tiền đi &amp; đến ({transactions.length})</h2>
            <div className="row wrap" style={{ gap: 8 }}>
              <select
                className="compact-select"
                value={directionFilter}
                onChange={(e) => setDirectionFilter(e.target.value)}
                aria-label="Lọc chiều dòng tiền"
              >
                <option value="ALL">Tất cả dòng tiền</option>
                <option value="INFLOW">Tiền đến (Thu)</option>
                <option value="OUTFLOW">Tiền đi (Chi &amp; Hoàn trả)</option>
              </select>
              <select
                className="compact-select"
                value={categoryFilter}
                onChange={(e) => setCategoryFilter(e.target.value)}
              >
                <option value="ALL">Tất cả loại</option>
                <option value="DEVICE_PACKAGE">Gói thiết bị (Đến)</option>
                <option value="CARE_BOOKING">Đặt lịch chăm sóc (Đến)</option>
                <option value="MONTHLY_SUBSCRIPTION">Phí duy trì tháng (Đến)</option>
                <option value="SUPPLIER_PURCHASE">Chi nhập kho thiết bị (Đi)</option>
                <option value="CAREGIVER_PAYOUT">Chi trả Caregiver / Nhân sự (Đi)</option>
                <option value="OPERATIONAL_EXPENSE">Chi phí vận hành / Bảo trì (Đi)</option>
                <option value="TRIAL_RETURN_REFUND">Hoàn trả &amp; Khấu hao (Đi)</option>
              </select>
              <select
                className="compact-select"
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
              >
                <option value="ALL">Tất cả trạng thái</option>
                <option value="COMPLETED">Hoàn tất</option>
                <option value="PENDING">Chờ xác nhận</option>
                <option value="REFUNDED">Đã hoàn tiền</option>
                <option value="CANCELLED">Đã hủy</option>
              </select>
            </div>
          </div>

          {error ? (
            <div className="empty" style={{ padding: 24, color: '#b91c1c' }}>
              {error}
            </div>
          ) : (
            <Table
              head={[
                'Mã GD & Dòng tiền',
                'Nội dung & Loại',
                'Hồ sơ liên quan',
                'Giá gốc / Khấu hao',
                'Số tiền (Đến / Đi)',
                'Trạng thái',
                'Thời gian',
                'Thao tác',
              ]}
              empty={loading ? 'Đang tải dữ liệu dòng tiền...' : 'Chưa có giao dịch phù hợp.'}
            >
              {transactions.map((tx) => {
                const isRefund = tx.direction === 'REFUND';
                const isOutflow = tx.direction === 'OUTFLOW' || isRefund;
                const meta = STATUS_META[tx.status] || { label: tx.status, tone: 'teal' };
                const totalDeduction =
                  (tx.depreciationAmountVnd || 0) +
                  (tx.damageDeductionVnd || 0) +
                  (tx.accessoryDeductionVnd || 0);
                return (
                  <tr key={tx.id}>
                    <td>
                      <b>{tx.transactionCode}</b>
                      <div style={{ marginTop: 4 }}>
                        <Badge tone={isOutflow ? (isRefund ? 'blue' : 'red') : 'green'}>
                          {isRefund ? 'Hoàn trả (Đi)' : isOutflow ? 'Tiền đi' : 'Tiền đến'}
                        </Badge>
                      </div>
                    </td>
                    <td>
                      <b>{tx.title}</b>
                      <small style={{ display: 'block', opacity: 0.75 }}>
                        {CATEGORY_LABELS[tx.category] || tx.category} · {tx.paymentMethod}
                      </small>
                      {tx.note && (
                        <small style={{ display: 'block', opacity: 0.65 }}>{tx.note}</small>
                      )}
                    </td>
                    <td>{tx.elderName || <small>Nội bộ / Nhà cung cấp</small>}</td>
                    <td>
                      <div>{formatVnd(tx.grossAmountVnd)}</div>
                      {totalDeduction > 0 && (
                        <small style={{ color: '#b45309' }}>
                          Khấu hao/trừ: -{formatVnd(totalDeduction)}
                        </small>
                      )}
                    </td>
                    <td>
                      <b
                        className={isOutflow ? '' : 'ok-text'}
                        style={isOutflow ? { color: isRefund ? '#0369a1' : '#dc2626' } : undefined}
                      >
                        {isOutflow ? `-${formatVnd(tx.netAmountVnd)}` : `+${formatVnd(tx.netAmountVnd)}`}
                      </b>
                    </td>
                    <td>
                      <Badge tone={meta.tone}>{meta.label}</Badge>
                    </td>
                    <td>{formatDateTime(tx.createdAt)}</td>
                    <td>
                      <div className="row" style={{ gap: 6 }}>
                        {tx.status === 'PENDING' && (
                          <Button
                            variant="soft"
                            icon="check"
                            onClick={() => handleStatusChange(tx, 'COMPLETED')}
                          >
                            Xác nhận thu
                          </Button>
                        )}
                        {tx.status === 'COMPLETED' && tx.source === 'FINANCIAL' && (
                          <Button
                            variant="outline"
                            onClick={() => handleStatusChange(tx, 'CANCELLED')}
                          >
                            Hủy
                          </Button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </Table>
          )}
        </div>
      </div>
    </>
  );
}
