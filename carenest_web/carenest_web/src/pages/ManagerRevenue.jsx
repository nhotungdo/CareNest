import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, PageHead } from '../components/ui.jsx';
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
  CARE_BOOKING: 'Đặt lịch chăm sóc (Online)',
  CARE_BOOKING_DIRECT: 'Thu trực tiếp (Trừ ví)',
  CARE_BOOKING_REFUND: 'Hoàn tiền đặt lịch',
  CAREGIVER_TOPUP: 'Caregiver nạp ví',
  CAREGIVER_WITHDRAW: 'Caregiver rút ví',
  TRIAL_RETURN_REFUND: 'Hoàn trả & Khấu hao',
  MONTHLY_SUBSCRIPTION: 'Phí duy trì tháng',
  SUPPLIER_PURCHASE: 'Chi nhập kho thiết bị',
  CAREGIVER_PAYOUT: 'Chi trả Caregiver / Nhân sự',
  OPERATIONAL_EXPENSE: 'Chi phí vận hành / Bảo trì',
  OTHER: 'Khác',
};

const CAREGIVER_SIDE_CATEGORIES = new Set([
  'CAREGIVER_TOPUP',
  'CAREGIVER_WITHDRAW',
  'CARE_BOOKING',
  'CARE_BOOKING_DIRECT',
  'BOOKING_PAYMENT',
  'CARE_BOOKING_REFUND',
]);

const STATUS_META = {
  COMPLETED: { label: 'Hoàn tất', tone: 'green' },
  PENDING: { label: 'Chờ xác nhận', tone: 'orange' },
  REFUNDED: { label: 'Đã hoàn tiền', tone: 'blue' },
  CANCELLED: { label: 'Đã hủy', tone: 'red' },
};

function CaregiverPolicyModal({ initialPolicy, onSaved, onClose }) {
  const [commissionPercent, setCommissionPercent] = useState(
    initialPolicy?.commissionPercent ?? 10
  );
  const [minWalletVnd, setMinWalletVnd] = useState(
    initialPolicy?.minWalletVnd ?? 100000
  );
  const [restrictedDailyJobLimit, setRestrictedDailyJobLimit] = useState(
    initialPolicy?.restrictedDailyJobLimit ?? 1
  );
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const sampleFee = Math.round(180000 * (Number(commissionPercent) || 0) / 100);
  const sampleNet = Math.max(0, 180000 - sampleFee);

  const handleSubmit = async (e) => {
    e.preventDefault();
    const pct = Number(commissionPercent);
    const minWallet = Number(minWalletVnd);
    const dailyLimit = Number(restrictedDailyJobLimit);
    if (Number.isNaN(pct) || pct < 0 || pct > 50) {
      setError('Tỷ lệ hoa hồng phải từ 0% đến 50%.');
      return;
    }
    if (Number.isNaN(minWallet) || minWallet < 0) {
      setError('Mức ví tối thiểu không được âm.');
      return;
    }
    if (Number.isNaN(dailyLimit) || dailyLimit < 0 || dailyLimit > 20) {
      setError('Giới hạn đơn/ngày khi ví thấp phải từ 0 đến 20.');
      return;
    }
    setSaving(true);
    setError('');
    try {
      const updated = await carenestApi.updateCaregiverWalletPolicy({
        commissionPercent: Math.round(pct),
        minWalletVnd: Math.round(minWallet),
        restrictedDailyJobLimit: Math.round(dailyLimit),
      });
      onSaved(updated);
    } catch (err) {
      setError(err?.message || 'Không thể lưu chính sách hoa hồng.');
      setSaving(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} className="stack form">
      <div className="grid-3">
        <label>
          Tỷ lệ hoa hồng hệ thống (%)
          <input
            type="number"
            min={0}
            max={50}
            value={commissionPercent}
            onChange={(e) => setCommissionPercent(e.target.value)}
            required
          />
        </label>
        <label>
          Mức ví tối thiểu
          <input
            type="number"
            min={0}
            step={10000}
            value={minWalletVnd}
            onChange={(e) => setMinWalletVnd(e.target.value)}
            required
          />
        </label>
        <label>
          Giới hạn đơn/ngày khi ví dưới mức tối thiểu
          <input
            type="number"
            min={0}
            max={20}
            value={restrictedDailyJobLimit}
            onChange={(e) => setRestrictedDailyJobLimit(e.target.value)}
            required
          />
        </label>
      </div>

      <div className="info-box">
        <div className="row between">
          <span>Ví dụ đơn chăm sóc giá</span>
          <b>{formatVnd(180000)}</b>
        </div>
        <div className="row between">
          <span>Hệ thống hưởng ({Number(commissionPercent) || 0}%)</span>
          <b className="ok-text">+{formatVnd(sampleFee)}</b>
        </div>
        <div className="row between">
          <span>Caregiver thực nhận khi xong ca</span>
          <b>{formatVnd(sampleNet)}</b>
        </div>
        <div className="row between" style={{ marginTop: 4 }}>
          <span>Khi ví ≥ {formatVnd(minWalletVnd)}</span>
          <b>Nhận không giới hạn đơn/ngày</b>
        </div>
        <div className="row between">
          <span>Khi ví &lt; {formatVnd(minWalletVnd)}</span>
          <b>
            {Number(restrictedDailyJobLimit) <= 0
              ? 'Khóa nhận đơn mới'
              : `Tối đa ${Math.round(Number(restrictedDailyJobLimit) || 0)} đơn/ngày`}
          </b>
        </div>
      </div>

      {error && <div className="import-error">{error}</div>}

      <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
        <Button variant="outline" onClick={onClose} disabled={saving}>
          Hủy
        </Button>
        <Button type="submit" variant="primary" icon="save" disabled={saving}>
          {saving ? 'Đang lưu...' : 'Lưu chính sách'}
        </Button>
      </div>
    </form>
  );
}

const PAGE_SIZE = 4;

function PaginationBar({ page, totalPages, onPageChange }) {
  return (
    <div
      style={{
        padding: '10px 16px',
        borderTop: '1px solid var(--line)',
        display: 'flex',
        justifyContent: 'space-between',
        alignItems: 'center',
        gap: 8,
      }}
    >
      <Button
        variant="outline"
        icon="chevron_left"
        disabled={page <= 1}
        onClick={() => onPageChange(Math.max(1, page - 1))}
        aria-label="Trang trước"
      >
        Trước
      </Button>
      <small>
        Trang {page} / {totalPages}
      </small>
      <Button
        variant="outline"
        disabled={page >= totalPages}
        onClick={() => onPageChange(Math.min(totalPages, page + 1))}
        aria-label="Trang sau"
      >
        Sau
        <span className="material-symbols-outlined" style={{ fontSize: 16 }} aria-hidden="true">
          chevron_right
        </span>
      </Button>
    </div>
  );
}

function TransactionDetailContent({ tx }) {
  const isRefund = tx.direction === 'REFUND';
  const isOutflow = tx.direction === 'OUTFLOW' || isRefund;
  const meta = STATUS_META[tx.status] || { label: tx.status, tone: 'teal' };
  return (
    <div className="stack">
      <div className="row tight" style={{ flexWrap: 'wrap' }}>
        <b>{tx.transactionCode}</b>
        <Badge tone={isOutflow ? (isRefund ? 'blue' : 'red') : 'green'}>
          {isRefund ? 'Hoàn trả (Đi)' : isOutflow ? 'Tiền đi' : 'Tiền đến'}
        </Badge>
        <Badge tone={meta.tone}>{meta.label}</Badge>
      </div>

      <div className="info-box">
        <div className="row between">
          <span>Nội dung</span>
          <b>{tx.title}</b>
        </div>
        <div className="row between">
          <span>Loại giao dịch</span>
          <b>{CATEGORY_LABELS[tx.category] || tx.category}</b>
        </div>
        <div className="row between">
          <span>Hồ sơ liên quan</span>
          <b>{tx.elderName || 'Nội bộ / Nhà cung cấp'}</b>
        </div>
        <div className="row between">
          <span>Thời gian</span>
          <b>{formatDateTime(tx.createdAt)}</b>
        </div>
        {tx.paymentMethod && (
          <div className="row between">
            <span>Phương thức</span>
            <b>{tx.paymentMethod}</b>
          </div>
        )}
      </div>

      <div className="info-box">
        <div className="row between">
          <span>Giá gốc</span>
          <b>{formatVnd(tx.grossAmountVnd)}</b>
        </div>
        {(tx.depreciationAmountVnd || 0) > 0 && (
          <div className="row between">
            <span>Khấu hao sử dụng</span>
            <b style={{ color: '#b45309' }}>-{formatVnd(tx.depreciationAmountVnd)}</b>
          </div>
        )}
        {(tx.damageDeductionVnd || 0) > 0 && (
          <div className="row between">
            <span>Trừ hư hỏng</span>
            <b style={{ color: '#b45309' }}>-{formatVnd(tx.damageDeductionVnd)}</b>
          </div>
        )}
        {(tx.accessoryDeductionVnd || 0) > 0 && (
          <div className="row between">
            <span>Trừ thiếu phụ kiện</span>
            <b style={{ color: '#b45309' }}>-{formatVnd(tx.accessoryDeductionVnd)}</b>
          </div>
        )}
        <div className="row between" style={{ marginTop: 4, paddingTop: 6, borderTop: '1px solid var(--line)' }}>
          <span>Số tiền {isOutflow ? 'chi / hoàn' : 'thực thu'}</span>
          <b style={{ color: isOutflow ? (isRefund ? '#0369a1' : '#dc2626') : '#15803d', fontSize: 16 }}>
            {isOutflow ? `-${formatVnd(tx.netAmountVnd)}` : `+${formatVnd(tx.netAmountVnd)}`}
          </b>
        </div>
      </div>

      {tx.note && (
        <div className="info-box">
          <small>Chi tiết ghi nhận</small>
          <div>{tx.note}</div>
        </div>
      )}
    </div>
  );
}

function CaregiverDetailContent({ item }) {
  const orders = item?.transactions || [];
  return (
    <div className="stack">
      <div className="grid-3">
        <div className="info-box">
          <small>Khách thanh toán</small>
          <b style={{ fontSize: 16, marginTop: 4 }}>{formatVnd(item.totalGrossVnd)}</b>
          <small>{item.completedJobsCount} đơn hoàn thành</small>
        </div>
        <div className="info-box">
          <small>Hệ thống hưởng</small>
          <b className="ok-text" style={{ fontSize: 16, marginTop: 4 }}>
            +{formatVnd(item.totalPlatformFeeVnd)}
          </b>
          <small>Chiết khấu hệ thống</small>
        </div>
        <div className="info-box">
          <small>Caregiver thực nhận</small>
          <b style={{ fontSize: 16, marginTop: 4, color: '#0369a1' }}>
            +{formatVnd(item.totalCaregiverNetVnd)}
          </b>
          <small>Đã rút: {formatVnd(item.totalWithdrawnVnd)}</small>
        </div>
      </div>

      <div style={{ maxHeight: 360, overflowY: 'auto' }} className="stack">
        {orders.length === 0 ? (
          <div className="empty">Caregiver này chưa phát sinh đơn hàng hoặc nạp/rút ví.</div>
        ) : (
          orders.map((tx) => {
            const isOutflow = tx.direction === 'OUTFLOW';
            return (
              <div
                key={tx.transactionId}
                style={{
                  border: '1px solid var(--line)',
                  borderRadius: 10,
                  padding: '10px 12px',
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  gap: 12,
                }}
              >
                <div style={{ minWidth: 0 }}>
                  <div className="row tight" style={{ flexWrap: 'wrap' }}>
                    <b>{tx.transactionCode}</b>
                    <Badge tone={tx.category === 'CARE_BOOKING' ? 'teal' : tx.category === 'CARE_BOOKING_DIRECT' ? 'blue' : isOutflow ? 'orange' : 'green'}>
                      {CATEGORY_LABELS[tx.category] || tx.category}
                    </Badge>
                  </div>
                  <div style={{ marginTop: 2 }}>{tx.title}</div>
                  <small>
                    {tx.elderName ? `Khách: ${tx.elderName} · ` : ''}
                    {formatDateTime(tx.createdAt)}
                  </small>
                </div>
                <div style={{ textAlign: 'right', flexShrink: 0 }}>
                  {tx.category === 'CARE_BOOKING' ? (
                    <>
                      <div>Khách trả: <b>{formatVnd(tx.grossAmountVnd)}</b></div>
                      <small className="ok-text">Hệ thống: +{formatVnd(tx.platformFeeVnd)}</small>
                      <small style={{ color: '#0369a1' }}>Caregiver (cộng ví): +{formatVnd(tx.caregiverNetVnd)}</small>
                    </>
                  ) : tx.category === 'CARE_BOOKING_DIRECT' ? (
                    <>
                      <div>Thu trực tiếp: <b>{formatVnd(tx.grossAmountVnd)}</b></div>
                      <small className="ok-text">Hệ thống: +{formatVnd(tx.platformFeeVnd)} (trừ ví)</small>
                      <small style={{ color: '#0369a1' }}>Caregiver giữ: {formatVnd(tx.caregiverNetVnd)}</small>
                    </>
                  ) : (
                    <b style={{ color: isOutflow ? '#dc2626' : '#15803d' }}>
                      {isOutflow ? `-${formatVnd(tx.netAmountVnd)}` : `+${formatVnd(tx.netAmountVnd)}`}
                    </b>
                  )}
                </div>
              </div>
            );
          })
        )}
      </div>
    </div>
  );
}

export default function ManagerRevenue() {
  const { match, notify, setModal } = useStore();
  const [summary, setSummary] = useState(null);
  const [caregivers, setCaregivers] = useState([]);
  const [policy, setPolicy] = useState({ commissionPercent: 10, minWalletVnd: 100000, restrictedDailyJobLimit: 1 });
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [directionFilter, setDirectionFilter] = useState('ALL');
  const [txPage, setTxPage] = useState(1);
  const [cgPage, setCgPage] = useState(1);

  const loadRevenue = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [revData, cgData, policyData] = await Promise.all([
        carenestApi.getManagerRevenue(),
        carenestApi.getManagerCaregiverRevenue().catch(() => []),
        carenestApi.getCaregiverWalletPolicy().catch(() => ({ commissionPercent: 10, minWalletVnd: 100000, restrictedDailyJobLimit: 1 })),
      ]);
      setSummary(revData || null);
      setCaregivers(Array.isArray(cgData) ? cgData : []);
      if (policyData) setPolicy(policyData);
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
      if (CAREGIVER_SIDE_CATEGORIES.has(tx.category)) {
        return false;
      }
      if (directionFilter === 'INFLOW' && tx.direction !== 'INFLOW') return false;
      if (directionFilter === 'OUTFLOW' && tx.direction === 'INFLOW') return false;
      return match(
        tx.transactionCode,
        tx.title,
        tx.elderName || '',
        tx.caregiverName || '',
        tx.category,
        tx.direction,
        tx.status,
        tx.note || ''
      );
    });
  }, [summary, directionFilter, match]);

  const txTotalPages = Math.max(1, Math.ceil(transactions.length / PAGE_SIZE));
  const currentTxPage = Math.min(txPage, txTotalPages);
  const pagedTransactions = useMemo(() => {
    const start = (currentTxPage - 1) * PAGE_SIZE;
    return transactions.slice(start, start + PAGE_SIZE);
  }, [transactions, currentTxPage]);

  const filteredCaregivers = useMemo(() => {
    return (caregivers || []).filter((item) =>
      match(item.fullName, item.phone, item.caregiverId)
    );
  }, [caregivers, match]);

  const cgTotalPages = Math.max(1, Math.ceil(filteredCaregivers.length / PAGE_SIZE));
  const currentCgPage = Math.min(cgPage, cgTotalPages);
  const pagedCaregivers = useMemo(() => {
    const start = (currentCgPage - 1) * PAGE_SIZE;
    return filteredCaregivers.slice(start, start + PAGE_SIZE);
  }, [filteredCaregivers, currentCgPage]);

  const caregiverTotals = useMemo(() => {
    return filteredCaregivers.reduce(
      (acc, item) => ({
        gross: acc.gross + (item.totalGrossVnd || 0),
        platform: acc.platform + (item.totalPlatformFeeVnd || 0),
        caregiverNet: acc.caregiverNet + (item.totalCaregiverNetVnd || 0),
      }),
      { gross: 0, platform: 0, caregiverNet: 0 }
    );
  }, [filteredCaregivers]);

  const allCaregiverTotals = useMemo(() => {
    return (caregivers || []).reduce(
      (acc, item) => ({
        gross: acc.gross + (item.totalGrossVnd || 0),
        platform: acc.platform + (item.totalPlatformFeeVnd || 0),
        caregiverNet: acc.caregiverNet + (item.totalCaregiverNetVnd || 0),
      }),
      { gross: 0, platform: 0, caregiverNet: 0 }
    );
  }, [caregivers]);

  const openPolicyModal = () => {
    setModal({
      title: 'Cấu hình % Hoa hồng & Ký quỹ Caregiver',
      className: 'modal-wide',
      hideFooter: true,
      content: (
        <CaregiverPolicyModal
          initialPolicy={policy}
          onClose={() => setModal(null)}
          onSaved={async (updated) => {
            setModal(null);
            if (updated) setPolicy(updated);
            notify(`Đã cập nhật hoa hồng ${updated?.commissionPercent ?? 10}% · Ví tối thiểu ${formatVnd(updated?.minWalletVnd ?? 100000)} · Ít đơn ${updated?.restrictedDailyJobLimit ?? 1}/ngày.`);
            await loadRevenue();
          }}
        />
      ),
    });
  };

  const openCaregiverDetail = (item) => {
    setModal({
      title: `Dòng tiền Caregiver · ${item.fullName} (${item.phone})`,
      className: 'modal-wide',
      content: <CaregiverDetailContent item={item} />,
    });
  };

  const openTransactionDetail = (tx) => {
    setModal({
      title: `Chi tiết giao dịch · ${tx.transactionCode}`,
      className: 'modal-wide',
      content: <TransactionDetailContent tx={tx} />,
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
        title="Quản lý Doanh thu"
        sub="Theo dõi 4 chỉ số tài chính tổng hợp, dòng tiền thiết bị (trái) và đối soát hoa hồng từng Caregiver (phải)"
      >
        <Button variant="outline" icon="tune" className="lg" onClick={openPolicyModal}>
          Hoa hồng {policy?.commissionPercent ?? 10}% · Ví {formatVnd(policy?.minWalletVnd ?? 100000)} · Ít đơn {policy?.restrictedDailyJobLimit ?? 1}/ngày
        </Button>
      </PageHead>

      <div className="stack">
        <div className="grid-4">
          <section className="card">
            <small>Dòng tiền ĐẾN (Đã thu)</small>
            <h2 className="ok-text" style={{ marginTop: 6 }}>
              +{formatVnd(summary?.totalGrossRevenueVnd)}
            </h2>
          </section>
          <section className="card">
            <small>Dòng tiền ĐI (Chi &amp; Hoàn)</small>
            <h2 style={{ marginTop: 6, color: '#dc2626' }}>
              -{formatVnd(summary?.totalOutflowVnd ?? summary?.totalRefundsVnd)}
            </h2>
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
          </section>
          <section className="card">
            <small>Tiền thu từ dịch vụ Caregiver</small>
            <h2 className="ok-text" style={{ marginTop: 6 }}>
              +{formatVnd(allCaregiverTotals.platform)}
            </h2>
            <small>
              Khách trả: {formatVnd(allCaregiverTotals.gross)} · Caregiver nhận: {formatVnd(allCaregiverTotals.caregiverNet)}
            </small>
          </section>
        </div>

        <div
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(430px, 1fr))',
            gap: 17,
            alignItems: 'start',
          }}
        >
          {/* Cột Trái: Dòng tiền Gói thiết bị, Hoàn trả & Kho */}
          <div className="card flush">
            <div className="card-head pad" style={{ flexWrap: 'wrap', gap: 10, borderBottom: '1px solid var(--line)' }}>
              <div>
                <h2>Đăng ký &amp; Hoàn trả thiết bị</h2>
                <small>Gói thiết bị, khấu hao hoàn trả và thu/chi vận hành</small>
              </div>
              <div className="row wrap" style={{ gap: 6 }}>
                <select
                  className="compact-select"
                  value={directionFilter}
                  onChange={(e) => {
                    setDirectionFilter(e.target.value);
                    setTxPage(1);
                  }}
                  aria-label="Lọc chiều dòng tiền"
                >
                  <option value="ALL">Tất cả dòng tiền</option>
                  <option value="INFLOW">Tiền đến (Thu)</option>
                  <option value="OUTFLOW">Tiền đi (Chi &amp; Hoàn)</option>
                </select>
              </div>
            </div>

            {error ? (
              <div className="empty" style={{ padding: 24, color: '#b91c1c' }}>
                {error}
              </div>
            ) : transactions.length === 0 ? (
              <div className="empty" style={{ padding: 28 }}>
                {loading ? 'Đang tải dữ liệu dòng tiền...' : 'Chưa có giao dịch phù hợp.'}
              </div>
            ) : (
              <>
                <div>
                  {pagedTransactions.map((tx, index) => {
                    const isRefund = tx.direction === 'REFUND';
                    const isOutflow = tx.direction === 'OUTFLOW' || isRefund;
                    const meta = STATUS_META[tx.status] || { label: tx.status, tone: 'teal' };
                    return (
                      <div
                        key={tx.id}
                        style={{
                          padding: '12px 16px',
                          borderTop: index === 0 ? 'none' : '1px solid var(--line)',
                          display: 'flex',
                          justifyContent: 'space-between',
                          alignItems: 'flex-start',
                          gap: 12,
                        }}
                      >
                        <div style={{ minWidth: 0, flex: 1 }}>
                          <div className="row tight" style={{ flexWrap: 'wrap' }}>
                            <b>{tx.transactionCode}</b>
                            <Badge tone={isOutflow ? (isRefund ? 'blue' : 'red') : 'green'}>
                              {isRefund ? 'Hoàn trả (Đi)' : isOutflow ? 'Tiền đi' : 'Tiền đến'}
                            </Badge>
                            <Badge tone={meta.tone}>{meta.label}</Badge>
                          </div>
                          <div style={{ marginTop: 4, fontWeight: 600 }}>{tx.title}</div>
                          <small>
                            {tx.elderName || 'Nội bộ / Nhà cung cấp'} · {CATEGORY_LABELS[tx.category] || tx.category} · {formatDateTime(tx.createdAt)}
                          </small>
                        </div>

                        <div style={{ textAlign: 'right', flexShrink: 0 }}>
                          <b
                            className={isOutflow ? '' : 'ok-text'}
                            style={{
                              fontSize: 15,
                              color: isOutflow ? (isRefund ? '#0369a1' : '#dc2626') : undefined,
                            }}
                          >
                            {isOutflow ? `-${formatVnd(tx.netAmountVnd)}` : `+${formatVnd(tx.netAmountVnd)}`}
                          </b>
                          <div className="row right" style={{ gap: 6, marginTop: 8 }}>
                            {tx.status === 'PENDING' && (
                              <Button
                                variant="soft"
                                icon="check"
                                onClick={() => handleStatusChange(tx, 'COMPLETED')}
                              >
                                Xác nhận
                              </Button>
                            )}
                            <Button
                              variant="outline"
                              onClick={() => openTransactionDetail(tx)}
                            >
                              Chi tiết
                            </Button>
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>
                <PaginationBar
                  page={currentTxPage}
                  totalPages={txTotalPages}
                  onPageChange={setTxPage}
                />
              </>
            )}
          </div>

          {/* Cột Phải: Quản lý dòng tiền & hoa hồng từng Caregiver */}
          <div className="card flush">
            <div className="card-head pad" style={{ flexWrap: 'wrap', gap: 10, borderBottom: '1px solid var(--line)' }}>
              <div>
                <h2>Dòng tiền từng Caregiver ({filteredCaregivers.length})</h2>
                <small>
                  Hệ thống nhận: <b style={{ display: 'inline', color: 'var(--ok)' }}>+{formatVnd(caregiverTotals.platform)}</b>
                  {' · '}Caregiver nhận: <b style={{ display: 'inline', color: '#0369a1' }}>+{formatVnd(caregiverTotals.caregiverNet)}</b>
                </small>
              </div>
              <Badge tone="teal">Chiết khấu {policy?.commissionPercent ?? 10}%</Badge>
            </div>

            {filteredCaregivers.length === 0 ? (
              <div className="empty" style={{ padding: 28 }}>
                {loading ? 'Đang tải danh sách Caregiver...' : 'Chưa có Caregiver nào được duyệt.'}
              </div>
            ) : (
              <>
                <div>
                  {pagedCaregivers.map((cg, index) => (
                    <div
                      key={cg.caregiverId}
                      style={{
                        padding: '12px 16px',
                        borderTop: index === 0 ? 'none' : '1px solid var(--line)',
                        display: 'flex',
                        flexDirection: 'column',
                        gap: 8,
                      }}
                    >
                      <div className="row between" style={{ alignItems: 'flex-start' }}>
                        <div>
                          <div className="row tight" style={{ flexWrap: 'wrap' }}>
                            <b>{cg.fullName}</b>
                            <Badge tone={cg.eligibleForJobs ? 'green' : 'orange'}>
                              {cg.eligibleForJobs
                                ? 'Đủ mức ví'
                                : ((policy?.restrictedDailyJobLimit ?? 1) <= 0
                                    ? 'Khóa nhận đơn'
                                    : `Giới hạn ${policy?.restrictedDailyJobLimit ?? 1} đơn/ngày`)}
                            </Badge>
                          </div>
                          <small>{cg.phone} · {cg.completedJobsCount} đơn hoàn thành · Khách trả {formatVnd(cg.totalGrossVnd)}</small>
                        </div>
                        <Button variant="outline" onClick={() => openCaregiverDetail(cg)}>
                          Chi tiết
                        </Button>
                      </div>

                      <div className="grid-2" style={{ gap: 8 }}>
                        <div style={{ background: 'var(--soft)', borderRadius: 8, padding: '6px 10px' }}>
                          <small>Hệ thống được</small>
                          <b className="ok-text">+{formatVnd(cg.totalPlatformFeeVnd)}</b>
                        </div>
                        <div style={{ background: 'var(--soft)', borderRadius: 8, padding: '6px 10px' }}>
                          <small>Caregiver được</small>
                          <b style={{ color: '#0369a1' }}>+{formatVnd(cg.totalCaregiverNetVnd)}</b>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
                <PaginationBar
                  page={currentCgPage}
                  totalPages={cgTotalPages}
                  onPageChange={setCgPage}
                />
              </>
            )}
          </div>
        </div>
      </div>
    </>
  );
}
