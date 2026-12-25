import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Badge, Button, Icon, PageHead, Tabs } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { useStore } from '../store.jsx';

function formatVnd(amount) {
  const num = Number(amount) || 0;
  return `${Math.round(num).toLocaleString('vi-VN')}đ`;
}

function getCurrentYearMonth() {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
}

function getCurrentDateKey() {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
}

function getYearMonthFromIso(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  if (!Number.isNaN(d.getTime())) {
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
  }
  const raw = String(iso).slice(0, 7);
  return /^\d{4}-\d{2}$/.test(raw) ? raw : '';
}

function getDateKeyFromIso(iso) {
  if (!iso) return '';
  const d = new Date(iso);
  if (!Number.isNaN(d.getTime())) {
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  }
  const raw = String(iso).slice(0, 10);
  return /^\d{4}-\d{2}-\d{2}$/.test(raw) ? raw : '';
}

function matchesPeriodFilter(iso, periodScope, selectedMonth, selectedDate) {
  if (periodScope === 'MONTH' && selectedMonth) {
    return getYearMonthFromIso(iso) === selectedMonth;
  }
  if (periodScope === 'DAY' && selectedDate) {
    return getDateKeyFromIso(iso) === selectedDate;
  }
  return true;
}

function formatDateKeyLabel(ymd) {
  if (!ymd || !/^\d{4}-\d{2}-\d{2}$/.test(ymd)) return ymd || '';
  const [year, month, day] = ymd.split('-');
  return `${day}/${month}/${year}`;
}

function addMonthsToDateKey(ymd, deltaMonths) {
  if (!ymd || !/^\d{4}-\d{2}-\d{2}$/.test(ymd)) return ymd || '';
  const [y, m, d] = ymd.split('-').map(Number);
  const total = y * 12 + (m - 1) + deltaMonths;
  const nextYear = Math.floor(total / 12);
  const nextMonth = (total % 12) + 1;
  const maxDay = new Date(nextYear, nextMonth, 0).getDate();
  return `${nextYear}-${String(nextMonth).padStart(2, '0')}-${String(Math.min(d, maxDay)).padStart(2, '0')}`;
}

function VietnameseMonthPicker({ value, onChange }) {
  const [open, setOpen] = useState(false);
  const rootRef = useRef(null);
  const parsedYear = Number((value || getCurrentYearMonth()).split('-')[0]) || new Date().getFullYear();
  const parsedMonth = Number((value || getCurrentYearMonth()).split('-')[1]) || new Date().getMonth() + 1;
  const [viewYear, setViewYear] = useState(parsedYear);

  useEffect(() => {
    if (!open) return undefined;
    const handleOutside = (e) => {
      if (rootRef.current && !rootRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [open]);

  const handleToggle = () => {
    if (!open) setViewYear(parsedYear);
    setOpen((prev) => !prev);
  };

  return (
    <div ref={rootRef} style={{ position: 'relative' }}>
      <button
        type="button"
        onClick={handleToggle}
        aria-label="Chọn tháng và năm"
        style={{
          height: 31,
          padding: '0 10px',
          borderRadius: 10,
          border: '1px solid var(--primary)',
          background: 'var(--surface)',
          color: 'var(--text)',
          fontWeight: 600,
          fontSize: 12.5,
          fontFamily: 'inherit',
          display: 'inline-flex',
          alignItems: 'center',
          gap: 6,
          cursor: 'pointer',
          whiteSpace: 'nowrap',
        }}
      >
        <Icon name="calendar_month" size={16} />
        <span>{formatYearMonthLabel(value)}</span>
      </button>

      {open && (
        <div
          role="dialog"
          aria-label="Lịch chọn tháng và năm"
          style={{
            position: 'absolute',
            top: 'calc(100% + 6px)',
            right: 0,
            zIndex: 60,
            width: 244,
            background: 'var(--surface)',
            border: '1px solid var(--line)',
            borderRadius: 12,
            padding: 12,
            boxShadow: '0 12px 28px rgba(15, 23, 42, 0.14)',
          }}
        >
          <div className="row between" style={{ marginBottom: 10 }}>
            <button
              type="button"
              className="btn outline"
              style={{ height: 28, padding: '0 8px' }}
              onClick={() => setViewYear((y) => y - 1)}
              aria-label="Năm trước"
            >
              <Icon name="chevron_left" size={16} />
            </button>
            <b>Năm {viewYear}</b>
            <button
              type="button"
              className="btn outline"
              style={{ height: 28, padding: '0 8px' }}
              onClick={() => setViewYear((y) => y + 1)}
              aria-label="Năm sau"
            >
              <Icon name="chevron_right" size={16} />
            </button>
          </div>

          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(3, minmax(0, 1fr))',
              gap: 6,
            }}
          >
            {Array.from({ length: 12 }, (_, idx) => idx + 1).map((m) => {
              const active = viewYear === parsedYear && m === parsedMonth;
              const ym = `${viewYear}-${String(m).padStart(2, '0')}`;
              return (
                <button
                  type="button"
                  key={ym}
                  onClick={() => {
                    onChange(ym);
                    setOpen(false);
                  }}
                  style={{
                    height: 32,
                    borderRadius: 8,
                    border: active ? '1px solid var(--primary)' : '1px solid var(--line)',
                    background: active ? 'var(--primary)' : 'var(--soft)',
                    color: active ? '#fff' : 'var(--text)',
                    fontSize: 12.5,
                    fontWeight: 600,
                    cursor: 'pointer',
                  }}
                >
                  Tháng {m}
                </button>
              );
            })}
          </div>

          <div className="row between" style={{ marginTop: 10, paddingTop: 8, borderTop: '1px solid var(--line)' }}>
            <button
              type="button"
              className="btn soft"
              style={{ height: 28, padding: '0 10px', fontSize: 12 }}
              onClick={() => {
                const cur = getCurrentYearMonth();
                onChange(cur);
                setOpen(false);
              }}
            >
              Tháng này
            </button>
            <button
              type="button"
              className="btn outline"
              style={{ height: 28, padding: '0 10px', fontSize: 12 }}
              onClick={() => setOpen(false)}
            >
              Đóng
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

function VietnameseDayPicker({ value, onChange, maxDate }) {
  const [open, setOpen] = useState(false);
  const rootRef = useRef(null);
  const activeKey = value || getCurrentDateKey();
  const [parsedYear, parsedMonth, parsedDay] = activeKey.split('-').map(Number);
  const [viewYear, setViewYear] = useState(parsedYear || new Date().getFullYear());
  const [viewMonth, setViewMonth] = useState(parsedMonth || new Date().getMonth() + 1);

  useEffect(() => {
    if (!open) return undefined;
    const handleOutside = (e) => {
      if (rootRef.current && !rootRef.current.contains(e.target)) {
        setOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutside);
    return () => document.removeEventListener('mousedown', handleOutside);
  }, [open]);

  const handleToggle = () => {
    if (!open) {
      setViewYear(parsedYear || new Date().getFullYear());
      setViewMonth(parsedMonth || new Date().getMonth() + 1);
    }
    setOpen((prev) => !prev);
  };

  const shiftMonth = (delta) => {
    const total = viewYear * 12 + (viewMonth - 1) + delta;
    setViewYear(Math.floor(total / 12));
    setViewMonth((total % 12) + 1);
  };

  const firstWeekday = (new Date(viewYear, viewMonth - 1, 1).getDay() + 6) % 7;
  const daysInMonth = new Date(viewYear, viewMonth, 0).getDate();
  const cells = [];
  for (let i = 0; i < firstWeekday; i += 1) cells.push(null);
  for (let d = 1; d <= daysInMonth; d += 1) cells.push(d);

  return (
    <div ref={rootRef} style={{ position: 'relative' }}>
      <button
        type="button"
        onClick={handleToggle}
        aria-label="Chọn ngày"
        style={{
          height: 31,
          padding: '0 10px',
          borderRadius: 10,
          border: '1px solid var(--primary)',
          background: 'var(--surface)',
          color: 'var(--text)',
          fontWeight: 600,
          fontSize: 12.5,
          fontFamily: 'inherit',
          display: 'inline-flex',
          alignItems: 'center',
          gap: 6,
          cursor: 'pointer',
          whiteSpace: 'nowrap',
        }}
      >
        <Icon name="calendar_today" size={15} />
        <span>{formatDateKeyLabel(activeKey)}</span>
      </button>

      {open && (
        <div
          role="dialog"
          aria-label="Lịch chọn ngày"
          style={{
            position: 'absolute',
            top: 'calc(100% + 6px)',
            right: 0,
            zIndex: 60,
            width: 274,
            background: 'var(--surface)',
            border: '1px solid var(--line)',
            borderRadius: 12,
            padding: 12,
            boxShadow: '0 12px 28px rgba(15, 23, 42, 0.14)',
          }}
        >
          <div className="row between" style={{ marginBottom: 8 }}>
            <button
              type="button"
              className="btn outline"
              style={{ height: 28, padding: '0 8px' }}
              onClick={() => shiftMonth(-1)}
              aria-label="Tháng trước"
            >
              <Icon name="chevron_left" size={16} />
            </button>
            <b>Tháng {viewMonth}/{viewYear}</b>
            <button
              type="button"
              className="btn outline"
              style={{ height: 28, padding: '0 8px' }}
              onClick={() => shiftMonth(1)}
              aria-label="Tháng sau"
            >
              <Icon name="chevron_right" size={16} />
            </button>
          </div>

          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(7, minmax(0, 1fr))',
              gap: 4,
              marginBottom: 4,
              textAlign: 'center',
            }}
          >
            {['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'].map((w) => (
              <small key={w} style={{ fontWeight: 700, color: 'var(--muted)' }}>
                {w}
              </small>
            ))}
          </div>

          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(7, minmax(0, 1fr))',
              gap: 4,
            }}
          >
            {cells.map((dayNum, idx) => {
              if (!dayNum) return <span key={`blank-${idx}`} />;
              const ymd = `${viewYear}-${String(viewMonth).padStart(2, '0')}-${String(dayNum).padStart(2, '0')}`;
              const active = viewYear === parsedYear && viewMonth === parsedMonth && dayNum === parsedDay;
              const disabled = Boolean(maxDate && ymd > maxDate);
              return (
                <button
                  type="button"
                  key={ymd}
                  disabled={disabled}
                  onClick={() => {
                    onChange(ymd);
                    setOpen(false);
                  }}
                  style={{
                    height: 30,
                    borderRadius: 8,
                    border: active ? '1px solid var(--primary)' : '1px solid transparent',
                    background: active ? 'var(--primary)' : 'transparent',
                    color: disabled ? '#cbd5e1' : active ? '#fff' : 'var(--text)',
                    fontSize: 12.5,
                    fontWeight: active ? 700 : 500,
                    cursor: disabled ? 'not-allowed' : 'pointer',
                  }}
                >
                  {dayNum}
                </button>
              );
            })}
          </div>

          <div className="row between" style={{ marginTop: 10, paddingTop: 8, borderTop: '1px solid var(--line)' }}>
            <button
              type="button"
              className="btn soft"
              style={{ height: 28, padding: '0 10px', fontSize: 12 }}
              onClick={() => {
                onChange(getCurrentDateKey());
                setOpen(false);
              }}
            >
              Hôm nay
            </button>
            <button
              type="button"
              className="btn outline"
              style={{ height: 28, padding: '0 10px', fontSize: 12 }}
              onClick={() => setOpen(false)}
            >
              Đóng
            </button>
          </div>
        </div>
      )}
    </div>
  );
}

function formatYearMonthLabel(ym) {
  if (!ym || !/^\d{4}-\d{2}$/.test(ym)) return ym || '';
  const [year, month] = ym.split('-');
  return `Tháng ${Number(month)}/${year}`;
}

function addMonthsToYearMonth(ym, deltaMonths) {
  if (!ym || !/^\d{4}-\d{2}$/.test(ym)) return ym || '';
  const [y, m] = ym.split('-').map(Number);
  const total = y * 12 + (m - 1) + deltaMonths;
  const nextYear = Math.floor(total / 12);
  const nextMonth = (total % 12) + 1;
  return `${nextYear}-${String(nextMonth).padStart(2, '0')}`;
}

function getPackageDurationMonths(tx) {
  if (!tx) return 0;
  if (tx.category === 'MONTHLY_SUBSCRIPTION') return 0;
  const codeMatch = String(tx.packageCode || '').match(/(\d+)M$/i);
  if (codeMatch) return Number(codeMatch[1]) || 0;
  const titleMatch = String(tx.title || '').match(/(\d+)\s*tháng/i);
  if (titleMatch) return Number(titleMatch[1]) || 0;
  return 0;
}

function getAvailableProfitMonths(transactions, caregivers) {
  const currentYm = getCurrentYearMonth();
  const months = new Set([currentYm]);
  for (const tx of transactions || []) {
    const ym = getYearMonthFromIso(tx.createdAt);
    if (ym && ym <= currentYm) months.add(ym);
  }
  for (const cg of caregivers || []) {
    for (const tx of cg.transactions || []) {
      const ym = getYearMonthFromIso(tx.createdAt);
      if (ym && ym <= currentYm) months.add(ym);
    }
  }
  return Array.from(months).sort((a, b) => b.localeCompare(a));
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

function ProfitReportContent({ transactions, caregivers, initialScope, initialMonth, initialDate }) {
  const availableMonths = useMemo(
    () => getAvailableProfitMonths(transactions, caregivers),
    [transactions, caregivers]
  );
  const [scope, setScope] = useState(() => (initialScope === 'DAY' ? 'DAY' : 'MONTH'));
  const [month, setMonth] = useState(() =>
    availableMonths.includes(initialMonth) ? initialMonth : availableMonths[0]
  );
  const [day, setDay] = useState(() => {
    const today = getCurrentDateKey();
    return initialDate && initialDate <= today ? initialDate : today;
  });

  const periodText = scope === 'DAY' ? `Ngày ${formatDateKeyLabel(day)}` : formatYearMonthLabel(month);

  const report = useMemo(() => {
    const matchesTargetPeriod = (iso) =>
      scope === 'DAY' ? getDateKeyFromIso(iso) === day : getYearMonthFromIso(iso) === month;
    const chrono = [...(transactions || [])].sort((a, b) =>
      String(a.createdAt || '').localeCompare(String(b.createdAt || ''))
    );
    const pkgPurchases = chrono.filter(
      (tx) => tx.category === 'DEVICE_PACKAGE' && tx.status === 'COMPLETED' && tx.direction === 'INFLOW'
    );
    const pkgReturns = chrono.filter(
      (tx) => tx.category === 'TRIAL_RETURN_REFUND' && tx.status === 'REFUNDED'
    );

    const matchedPkgToRet = new Map();
    const unmatchedReturns = [];
    for (const ret of pkgReturns) {
      const idx = pkgPurchases.findIndex(
        (pkg) =>
          !matchedPkgToRet.has(pkg.id) &&
          (!ret.elderId || pkg.elderId === ret.elderId) &&
          (!ret.packageCode || pkg.packageCode === ret.packageCode) &&
          String(pkg.createdAt || '') <= String(ret.createdAt || '')
      );
      if (idx >= 0) {
        matchedPkgToRet.set(pkgPurchases[idx].id, ret);
      } else {
        unmatchedReturns.push(ret);
      }
    }

    let maturedRevenue = 0;
    let maturedCount = 0;
    let earlyReturnedGross = 0;
    let earlyReturnedRefund = 0;
    let earlyReturnedCount = 0;
    let monthlySubRevenue = 0;
    let otherOutflow = 0;

    for (const pkg of pkgPurchases) {
      const ret = matchedPkgToRet.get(pkg.id);
      const net = Number(pkg.netAmountVnd) || 0;
      if (ret) {
        if (matchesTargetPeriod(ret.createdAt)) {
          earlyReturnedGross += net;
          earlyReturnedRefund += Number(ret.netAmountVnd) || 0;
          earlyReturnedCount += 1;
        }
        continue;
      }
      const duration = getPackageDurationMonths(pkg);
      if (scope === 'DAY') {
        const purchaseDay = getDateKeyFromIso(pkg.createdAt);
        const recognizedDay = duration > 0 ? addMonthsToDateKey(purchaseDay, duration) : purchaseDay;
        if (recognizedDay === day) {
          maturedRevenue += net;
          maturedCount += 1;
        }
      } else {
        const purchaseYm = getYearMonthFromIso(pkg.createdAt);
        const recognizedYm = duration > 0 ? addMonthsToYearMonth(purchaseYm, duration) : purchaseYm;
        if (recognizedYm === month) {
          maturedRevenue += net;
          maturedCount += 1;
        }
      }
    }

    for (const ret of unmatchedReturns) {
      if (matchesTargetPeriod(ret.createdAt)) {
        otherOutflow += Number(ret.netAmountVnd) || 0;
      }
    }

    for (const tx of chrono) {
      if (CAREGIVER_SIDE_CATEGORIES.has(tx.category)) continue;
      if (tx.category === 'DEVICE_PACKAGE' || tx.category === 'TRIAL_RETURN_REFUND') continue;
      if (!matchesTargetPeriod(tx.createdAt)) continue;
      const net = Number(tx.netAmountVnd) || 0;
      if (tx.status === 'COMPLETED' && tx.direction === 'INFLOW') {
        monthlySubRevenue += net;
      } else if ((tx.status === 'COMPLETED' && tx.direction === 'OUTFLOW') || tx.status === 'REFUNDED') {
        otherOutflow += net;
      }
    }

    let careGross = 0;
    let careCommission = 0;
    let careNet = 0;
    let careOrders = 0;

    for (const cg of caregivers || []) {
      for (const tx of cg.transactions || []) {
        if (!matchesTargetPeriod(tx.createdAt)) continue;
        if (tx.status !== 'COMPLETED') continue;
        if (tx.category === 'CARE_BOOKING' || tx.category === 'CARE_BOOKING_DIRECT') {
          careOrders += 1;
          careGross += Number(tx.grossAmountVnd) || 0;
          careCommission += Number(tx.platformFeeVnd) || 0;
          careNet += Number(tx.caregiverNetVnd) || 0;
        }
      }
    }

    const totalExpenses = earlyReturnedRefund + otherOutflow;
    const deviceRevenue = maturedRevenue + earlyReturnedGross + monthlySubRevenue;
    const deviceProfit = deviceRevenue - totalExpenses;
    const totalRevenue = deviceRevenue + careCommission;
    const totalProfit = totalRevenue - totalExpenses;

    return {
      maturedRevenue,
      maturedCount,
      earlyReturnedGross,
      earlyReturnedRefund,
      earlyReturnedCount,
      monthlySubRevenue,
      otherOutflow,
      totalExpenses,
      deviceRevenue,
      deviceProfit,
      careGross,
      careCommission,
      careNet,
      careOrders,
      totalRevenue,
      totalProfit,
    };
  }, [transactions, caregivers, scope, month, day]);

  return (
    <div className="stack">
      <div className="row between" style={{ flexWrap: 'wrap', gap: 10 }}>
        <Tabs
          items={[
            ['MONTH', 'Theo tháng'],
            ['DAY', 'Theo ngày'],
          ]}
          value={scope}
          onChange={setScope}
        />
        {scope === 'DAY' ? (
          <VietnameseDayPicker value={day} onChange={setDay} maxDate={getCurrentDateKey()} />
        ) : (
          <select
            className="compact-select"
            value={month}
            onChange={(e) => setMonth(e.target.value)}
            aria-label="Chọn tháng xem doanh thu và lợi nhuận"
          >
            {availableMonths.map((ym) => (
              <option key={ym} value={ym}>
                {formatYearMonthLabel(ym)}
              </option>
            ))}
          </select>
        )}
      </div>

      <small>
        Gói nhiều tháng chỉ tính doanh thu khi hết hạn hoặc hủy gói (≤ {scope === 'DAY' ? formatDateKeyLabel(getCurrentDateKey()) : formatYearMonthLabel(getCurrentYearMonth())})
      </small>

      <div className="grid-3">
        <div className="info-box">
          <small>Doanh thu ({periodText})</small>
          <b className="ok-text" style={{ fontSize: 17, marginTop: 4 }}>
            +{formatVnd(report.totalRevenue)}
          </b>
          <small>Gói đã hết hạn/hủy + Hoa hồng</small>
        </div>
        <div className="info-box">
          <small>Chi phí &amp; Hoàn trả</small>
          <b style={{ fontSize: 17, marginTop: 4, color: '#dc2626' }}>
            -{formatVnd(report.totalExpenses)}
          </b>
          <small>Hoàn trả thiết bị + Chi vận hành</small>
        </div>
        <div className="info-box">
          <small>Lợi nhuận ròng</small>
          <b
            style={{
              fontSize: 17,
              marginTop: 4,
              color: report.totalProfit >= 0 ? '#0f766e' : '#dc2626',
            }}
          >
            {report.totalProfit >= 0 ? `+${formatVnd(report.totalProfit)}` : `-${formatVnd(Math.abs(report.totalProfit))}`}
          </b>
          <small>Doanh thu − Chi phí</small>
        </div>
      </div>

      <div className="info-box">
        <b>1. Mảng Thiết bị &amp; Gói dịch vụ</b>
        <div className="row between" style={{ marginTop: 6 }}>
          <span>Gói hết hạn trong kỳ ({report.maturedCount} gói)</span>
          <b className="ok-text">+{formatVnd(report.maturedRevenue)}</b>
        </div>
        {report.monthlySubRevenue > 0 && (
          <div className="row between">
            <span>Phí duy trì tháng</span>
            <b className="ok-text">+{formatVnd(report.monthlySubRevenue)}</b>
          </div>
        )}
        <div className="row between">
          <span>Thu gói hủy trong kỳ ({report.earlyReturnedCount} gói)</span>
          <b className="ok-text">+{formatVnd(report.earlyReturnedGross)}</b>
        </div>
        <div className="row between">
          <span>Hoàn trả thiết bị cho khách</span>
          <b style={{ color: '#dc2626' }}>-{formatVnd(report.earlyReturnedRefund)}</b>
        </div>
        {report.otherOutflow > 0 && (
          <div className="row between">
            <span>Chi vận hành / hoàn khác</span>
            <b style={{ color: '#dc2626' }}>-{formatVnd(report.otherOutflow)}</b>
          </div>
        )}
        <div className="row between" style={{ marginTop: 6, paddingTop: 6, borderTop: '1px solid var(--line)' }}>
          <span>Lợi nhuận mảng thiết bị (Doanh thu gói − Hoàn/Chi)</span>
          <b style={{ color: report.deviceProfit >= 0 ? '#0f766e' : '#dc2626' }}>
            {report.deviceProfit >= 0
              ? `+${formatVnd(report.deviceProfit)}`
              : `-${formatVnd(Math.abs(report.deviceProfit))}`}
          </b>
        </div>
      </div>

      <div className="info-box">
        <b>2. Mảng Hoa hồng Dịch vụ Caregiver ({report.careOrders} đơn hoàn thành)</b>
        <div className="row between" style={{ marginTop: 6 }}>
          <span>Tổng tiền khách thanh toán cho dịch vụ</span>
          <b>{formatVnd(report.careGross)}</b>
        </div>
        <div className="row between">
          <span>Phần thu nhập của Caregiver</span>
          <b style={{ color: '#0369a1' }}>{formatVnd(report.careNet)}</b>
        </div>
        <div className="row between" style={{ marginTop: 6, paddingTop: 6, borderTop: '1px solid var(--line)' }}>
          <span>Doanh thu hoa hồng CareNest hưởng</span>
          <b className="ok-text">+{formatVnd(report.careCommission)}</b>
        </div>
      </div>
    </div>
  );
}

function CashFlowDetailContent({ mode, transactions, totalVnd }) {
  const isOutflow = mode === 'OUTFLOW';
  const items = (transactions || []).filter((tx) =>
    isOutflow
      ? (tx.status === 'COMPLETED' && tx.direction === 'OUTFLOW') || tx.status === 'REFUNDED'
      : tx.status === 'COMPLETED' && tx.direction === 'INFLOW'
  );
  const computedTotal = items.reduce((sum, tx) => sum + (Number(tx.netAmountVnd) || 0), 0);
  const grouped = Object.values(
    items.reduce((acc, tx) => {
      const key = tx.category || 'OTHER';
      if (!acc[key]) {
        acc[key] = {
          category: key,
          label: CATEGORY_LABELS[key] || key,
          count: 0,
          totalVnd: 0,
        };
      }
      acc[key].count += 1;
      acc[key].totalVnd += Number(tx.netAmountVnd) || 0;
      return acc;
    }, {})
  );

  return (
    <div className="stack">
      <div className="info-box">
        <small>
          {isOutflow
            ? 'Tổng hợp các giao dịch Chi ra đã hoàn tất (OUTFLOW) và Hoàn tiền (REFUNDED)'
            : 'Tổng hợp các giao dịch Tiền đến đã hoàn tất (COMPLETED · INFLOW)'}
        </small>
        <div className="stack" style={{ gap: 6, marginTop: 8 }}>
          {grouped.map((g) => (
            <div key={g.category} className="row between">
              <span>
                {g.label} <small>({g.count} giao dịch)</small>
              </span>
              <b style={{ color: isOutflow ? '#dc2626' : '#15803d' }}>
                {isOutflow ? `-${formatVnd(g.totalVnd)}` : `+${formatVnd(g.totalVnd)}`}
              </b>
            </div>
          ))}
        </div>
        <div
          className="row between"
          style={{ marginTop: 8, paddingTop: 8, borderTop: '1px solid var(--line)' }}
        >
          <b>Tổng cộng ({items.length} giao dịch)</b>
          <b style={{ fontSize: 16, color: isOutflow ? '#dc2626' : '#15803d' }}>
            {isOutflow
              ? `-${formatVnd(totalVnd ?? computedTotal)}`
              : `+${formatVnd(totalVnd ?? computedTotal)}`}
          </b>
        </div>
      </div>

      <div style={{ maxHeight: 360, overflowY: 'auto' }} className="stack">
        {items.length === 0 ? (
          <div className="empty">Chưa có giao dịch nào trong nhóm này.</div>
        ) : (
          items.map((tx) => {
            const isRefund = tx.status === 'REFUNDED' || tx.direction === 'REFUND';
            const party = tx.elderName || tx.caregiverName || 'Nội bộ / Hệ thống';
            const deduction =
              (tx.depreciationAmountVnd || 0) +
              (tx.damageDeductionVnd || 0) +
              (tx.accessoryDeductionVnd || 0);
            return (
              <div
                key={tx.id || tx.transactionCode}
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
                    <Badge tone={isRefund ? 'blue' : isOutflow ? 'orange' : 'green'}>
                      {CATEGORY_LABELS[tx.category] || tx.category}
                    </Badge>
                  </div>
                  <div style={{ marginTop: 2 }}>{tx.title}</div>
                  <small>
                    {party} · {formatDateTime(tx.createdAt)}
                  </small>
                  {isRefund && deduction > 0 && (
                    <div>
                      <small>
                        Gốc {formatVnd(tx.grossAmountVnd)} − Khấu hao/trừ {formatVnd(deduction)}
                      </small>
                    </div>
                  )}
                </div>
                <b style={{ flexShrink: 0, color: isOutflow ? '#dc2626' : '#15803d' }}>
                  {isOutflow ? `-${formatVnd(tx.netAmountVnd)}` : `+${formatVnd(tx.netAmountVnd)}`}
                </b>
              </div>
            );
          })
        )}
      </div>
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
  const orders = (item?.transactions || []).filter(
    (tx) => tx.category !== 'CAREGIVER_TOPUP' && tx.category !== 'CAREGIVER_WITHDRAW'
  );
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
          <small>Sau chiết khấu hệ thống</small>
        </div>
      </div>

      <div style={{ maxHeight: 360, overflowY: 'auto' }} className="stack">
        {orders.length === 0 ? (
          <div className="empty">Caregiver này chưa phát sinh đơn dịch vụ nào.</div>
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
  const [periodScope, setPeriodScope] = useState('ALL');
  const [selectedMonth, setSelectedMonth] = useState(getCurrentYearMonth);
  const [selectedDate, setSelectedDate] = useState(getCurrentDateKey);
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

  const periodTransactions = useMemo(() => {
    const list = summary?.transactions || [];
    return list.filter((tx) => matchesPeriodFilter(tx.createdAt, periodScope, selectedMonth, selectedDate));
  }, [summary, periodScope, selectedMonth, selectedDate]);

  const cashFlowTotals = useMemo(() => {
    if (periodScope === 'ALL') {
      return {
        inflowVnd: summary?.totalGrossRevenueVnd ?? 0,
        outflowVnd: summary?.totalOutflowVnd ?? summary?.totalRefundsVnd ?? 0,
      };
    }
    return periodTransactions.reduce(
      (acc, tx) => {
        const net = Number(tx.netAmountVnd) || 0;
        if (tx.status === 'COMPLETED' && tx.direction === 'INFLOW') {
          acc.inflowVnd += net;
        } else if ((tx.status === 'COMPLETED' && tx.direction === 'OUTFLOW') || tx.status === 'REFUNDED') {
          acc.outflowVnd += net;
        }
        return acc;
      },
      { inflowVnd: 0, outflowVnd: 0 }
    );
  }, [periodScope, summary, periodTransactions]);

  const transactions = useMemo(() => {
    return periodTransactions.filter((tx) => {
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
  }, [periodTransactions, directionFilter, match]);

  const txTotalPages = Math.max(1, Math.ceil(transactions.length / PAGE_SIZE));
  const currentTxPage = Math.min(txPage, txTotalPages);
  const pagedTransactions = useMemo(() => {
    const start = (currentTxPage - 1) * PAGE_SIZE;
    return transactions.slice(start, start + PAGE_SIZE);
  }, [transactions, currentTxPage]);

  const periodCaregivers = useMemo(() => {
    if (periodScope === 'ALL') return caregivers || [];
    return (caregivers || [])
      .map((cg) => {
        const periodTxs = (cg.transactions || []).filter((tx) =>
          matchesPeriodFilter(tx.createdAt, periodScope, selectedMonth, selectedDate)
        );
        let completedJobsCount = 0;
        let totalGrossVnd = 0;
        let totalPlatformFeeVnd = 0;
        let totalCaregiverNetVnd = 0;
        for (const tx of periodTxs) {
          if (tx.status !== 'COMPLETED') continue;
          if (tx.category === 'CARE_BOOKING' || tx.category === 'CARE_BOOKING_DIRECT') {
            completedJobsCount += 1;
            totalGrossVnd += Number(tx.grossAmountVnd) || 0;
            totalPlatformFeeVnd += Number(tx.platformFeeVnd) || 0;
            totalCaregiverNetVnd += Number(tx.caregiverNetVnd) || 0;
          }
        }
        return {
          ...cg,
          completedJobsCount,
          totalGrossVnd,
          totalPlatformFeeVnd,
          totalCaregiverNetVnd,
          transactions: periodTxs,
        };
      })
      .sort((a, b) => (b.totalGrossVnd || 0) - (a.totalGrossVnd || 0));
  }, [caregivers, periodScope, selectedMonth, selectedDate]);

  const filteredCaregivers = useMemo(() => {
    return periodCaregivers.filter((item) =>
      match(item.fullName, item.phone, item.caregiverId)
    );
  }, [periodCaregivers, match]);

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

  const periodLabel =
    periodScope === 'MONTH'
      ? formatYearMonthLabel(selectedMonth)
      : periodScope === 'DAY'
        ? `Ngày ${formatDateKeyLabel(selectedDate)}`
        : 'Tất cả thời gian';

  const openCashFlowDetail = (mode) => {
    const isOutflow = mode === 'OUTFLOW';
    setModal({
      title: `${isOutflow ? 'Chi tiết Dòng tiền ĐI (Chi & Hoàn)' : 'Chi tiết Dòng tiền ĐẾN (Đã thu)'} · ${periodLabel}`,
      className: 'modal-wide',
      content: (
        <CashFlowDetailContent
          mode={mode}
          transactions={periodTransactions}
          totalVnd={isOutflow ? cashFlowTotals.outflowVnd : cashFlowTotals.inflowVnd}
        />
      ),
    });
  };

  const openProfitModal = () => {
    setModal({
      title: 'Doanh thu & Lợi nhuận',
      className: 'modal-wide',
      content: (
        <ProfitReportContent
          transactions={summary?.transactions || []}
          caregivers={caregivers || []}
          initialScope={periodScope === 'DAY' ? 'DAY' : 'MONTH'}
          initialMonth={periodScope === 'MONTH' ? selectedMonth : getCurrentYearMonth()}
          initialDate={periodScope === 'DAY' ? selectedDate : getCurrentDateKey()}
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
      <PageHead title="Quản lý Doanh thu">
        <div className="stack" style={{ gap: 8, alignItems: 'flex-end' }}>
          <div className="row wrap" style={{ gap: 8, alignItems: 'center', justifyContent: 'flex-end' }}>
            <Tabs
              items={[
                ['ALL', 'Tất cả'],
                ['MONTH', 'Theo tháng'],
                ['DAY', 'Theo ngày'],
              ]}
              value={periodScope}
              onChange={(next) => {
                setPeriodScope(next);
                setTxPage(1);
                setCgPage(1);
              }}
            />
            {periodScope === 'MONTH' && (
              <VietnameseMonthPicker
                value={selectedMonth}
                onChange={(nextYm) => {
                  setSelectedMonth(nextYm);
                  setTxPage(1);
                  setCgPage(1);
                }}
              />
            )}
            {periodScope === 'DAY' && (
              <VietnameseDayPicker
                value={selectedDate}
                onChange={(nextDate) => {
                  setSelectedDate(nextDate);
                  setTxPage(1);
                  setCgPage(1);
                }}
              />
            )}
          </div>
          <div className="row wrap" style={{ gap: 8, justifyContent: 'flex-end' }}>
            <Button variant="primary" icon="monitoring" className="lg" onClick={openProfitModal}>
              Xem doanh thu &amp; lợi nhuận
            </Button>
            <Button variant="outline" icon="tune" className="lg" onClick={openPolicyModal}>
              Hoa hồng {policy?.commissionPercent ?? 10}% · Ví {formatVnd(policy?.minWalletVnd ?? 100000)} · Ít đơn {policy?.restrictedDailyJobLimit ?? 1}/ngày
            </Button>
          </div>
        </div>
      </PageHead>

      <div className="stack">
        <div className="grid-2">
          <section className="card">
            <div className="row between" style={{ alignItems: 'flex-start', gap: 12 }}>
              <div>
                <small>Dòng tiền ĐẾN (Đã thu) · {periodLabel}</small>
                <h2 className="ok-text" style={{ marginTop: 6 }}>
                  +{formatVnd(cashFlowTotals.inflowVnd)}
                </h2>
              </div>
              <Button variant="outline" onClick={() => openCashFlowDetail('INFLOW')}>
                Xem chi tiết
              </Button>
            </div>
          </section>
          <section className="card">
            <div className="row between" style={{ alignItems: 'flex-start', gap: 12 }}>
              <div>
                <small>Dòng tiền ĐI (Chi &amp; Hoàn) · {periodLabel}</small>
                <h2 style={{ marginTop: 6, color: '#dc2626' }}>
                  -{formatVnd(cashFlowTotals.outflowVnd)}
                </h2>
              </div>
              <Button variant="outline" onClick={() => openCashFlowDetail('OUTFLOW')}>
                Xem chi tiết
              </Button>
            </div>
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
                <h2>Dòng tiền từng Caregiver</h2>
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
