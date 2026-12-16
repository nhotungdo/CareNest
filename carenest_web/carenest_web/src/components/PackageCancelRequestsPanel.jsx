import { useCallback, useEffect, useState } from 'react';
import { Badge, Button, Icon, Table } from './ui.jsx';
import { carenestApi } from '../data/api.js';
import { useStore } from '../store.jsx';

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

function ResolveCancelModal({ item, initialOutcome, onDone, onClose }) {
  const [outcome, setOutcome] = useState(initialOutcome || 'RETAINED');
  const [staffNote, setStaffNote] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const handleSubmit = async (e) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    try {
      const updated = await carenestApi.resolvePackageCancelRequest(item.id, {
        outcome,
        staffNote: staffNote.trim() || null,
      });
      onDone(updated, outcome);
    } catch (err) {
      setError(err?.message || 'Không thể lưu kết quả cuộc gọi.');
      setSaving(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} className="stack" style={{ gap: 14 }}>
      <div
        style={{
          background: '#f8fafc',
          border: '1px solid #e2e8f0',
          borderRadius: 12,
          padding: '10px 14px',
        }}
      >
        <div style={{ fontWeight: 700, fontSize: 14.5, color: '#0f172a' }}>
          {item.requestCode} · {item.elderName}
        </div>
        <div style={{ fontSize: 13, color: '#475569', marginTop: 4 }}>
          SĐT liên hệ gọi khách: <b style={{ color: '#0f766e' }}>{item.contactPhone || '—'}</b> · Serial:{' '}
          <b>{item.deviceSerials || '—'}</b>
        </div>
        {item.customerReason && (
          <div style={{ fontSize: 12.5, color: '#64748b', marginTop: 4 }}>
            Lý do khách gửi: {item.customerReason}
          </div>
        )}
      </div>

      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(2, minmax(0, 1fr))',
          gap: 10,
        }}
      >
        <button
          type="button"
          onClick={() => setOutcome('RETAINED')}
          style={{
            textAlign: 'left',
            padding: '12px',
            borderRadius: 12,
            border: outcome === 'RETAINED' ? '2px solid #15803d' : '1px solid #e2e8f0',
            background: outcome === 'RETAINED' ? '#f0fdf4' : '#ffffff',
            cursor: 'pointer',
          }}
        >
          <div style={{ fontWeight: 700, fontSize: 13.5, color: '#15803d' }}>
            Thuyết phục thành công · Giữ gói
          </div>
          <small style={{ color: '#64748b', display: 'block', marginTop: 4 }}>
            Khách đồng ý tiếp tục dùng gói 24 tháng, giữ nguyên thiết bị hoạt động.
          </small>
        </button>

        <button
          type="button"
          onClick={() => setOutcome('APPROVE_CANCEL')}
          style={{
            textAlign: 'left',
            padding: '12px',
            borderRadius: 12,
            border: outcome === 'APPROVE_CANCEL' ? '2px solid #dc2626' : '1px solid #e2e8f0',
            background: outcome === 'APPROVE_CANCEL' ? '#fef2f2' : '#ffffff',
            cursor: 'pointer',
          }}
        >
          <div style={{ fontWeight: 700, fontSize: 13.5, color: '#dc2626' }}>
            Khách vẫn muốn hủy · Duyệt hủy gói
          </div>
          <small style={{ color: '#64748b', display: 'block', marginTop: 4 }}>
            Khách không đồng ý giữ gói; thu hồi thiết bị và chuyển sang phiếu kiểm tra hoàn trả.
          </small>
        </button>
      </div>

      <div>
        <div style={{ fontSize: 13, fontWeight: 700, color: '#1e293b', marginBottom: 6 }}>
          Ghi chú sau cuộc gọi thuyết phục
        </div>
        <textarea
          rows={2}
          value={staffNote}
          onChange={(e) => setStaffNote(e.target.value)}
          placeholder="VD: Đã gọi tư vấn ưu đãi gia hạn, khách đồng ý tiếp tục sử dụng / khách xác nhận ngừng sử dụng..."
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
          }}
        />
      </div>

      {error && <div className="import-error">{error}</div>}

      <div className="row between" style={{ gap: 8 }}>
        <Button variant="outline" onClick={onClose} disabled={saving}>
          Đóng
        </Button>
        <Button
          type="submit"
          variant={outcome === 'RETAINED' ? 'primary' : 'soft'}
          icon={outcome === 'RETAINED' ? 'verified' : 'assignment_return'}
          disabled={saving}
        >
          {saving
            ? 'Đang xử lý...'
            : outcome === 'RETAINED'
              ? 'Xác nhận khách giữ gói'
              : 'Xác nhận hủy gói & tạo phiếu thu hồi'}
        </Button>
      </div>
    </form>
  );
}

const DEFAULT_CUSTOMER_REASON = 'Khách hàng gửi yêu cầu hủy gói 24 tháng từ ứng dụng';
const DEFAULT_STAFF_NOTES = new Set([
  'Nhân viên đã gọi điện thuyết phục thành công, khách đồng ý giữ gói 24 tháng.',
  'Nhân viên đã gọi điện trao đổi nhưng khách không đồng ý giữ gói, chấp nhận hủy gói.',
]);

const STATUS_META = {
  PENDING_RETENTION: { label: 'Chờ gọi thuyết phục', tone: 'orange' },
  RETAINED: { label: 'Khách đồng ý giữ gói', tone: 'green' },
  APPROVED_CANCEL: { label: 'Đã duyệt hủy gói', tone: 'red' },
};

export default function PackageCancelRequestsPanel({ onResolved, onlyPending = false }) {
  const { notify, setModal } = useStore();
  const [items, setItems] = useState([]);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const pageSize = 4;

  const loadRequests = useCallback(async () => {
    try {
      const list = await carenestApi.listPackageCancelRequests();
      setItems(Array.isArray(list) ? list : []);
    } catch {
      setItems([]);
    }
  }, []);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadRequests();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadRequests]);

  const visibleItems = onlyPending
    ? items.filter((it) => it.status === 'PENDING_RETENTION')
    : items.filter((it) => statusFilter === 'ALL' || it.status === statusFilter);

  if (onlyPending && !visibleItems.length) return null;

  const pendingCount = items.filter((it) => it.status === 'PENDING_RETENTION').length;
  const totalPages = Math.max(1, Math.ceil(visibleItems.length / pageSize));
  const currentPage = Math.min(page, totalPages);
  const pagedItems = visibleItems.slice((currentPage - 1) * pageSize, currentPage * pageSize);

  const openResolveModal = (item, initialOutcome) => {
    setModal({
      title: `Xử lý yêu cầu hủy gói 24 tháng · ${item.requestCode}`,
      className: 'modal-wide',
      hideFooter: true,
      content: (
        <ResolveCancelModal
          item={item}
          initialOutcome={initialOutcome}
          onClose={() => setModal(null)}
          onDone={async (updated, outcome) => {
            setModal(null);
            notify(
              outcome === 'RETAINED'
                ? `Đã ghi nhận khách ${updated?.elderName || ''} đồng ý tiếp tục gói 24 tháng.`
                : `Đã duyệt hủy gói 24 tháng của ${updated?.elderName || ''} và tạo phiếu kiểm tra thu hồi thiết bị.`
            );
            await loadRequests();
            if (onResolved) await onResolved(updated, outcome);
          }}
        />
      ),
    });
  };

  return (
    <div
      className="card flush"
      style={{
        borderColor: pendingCount > 0 ? '#fcd34d' : undefined,
        display: 'flex',
        flexDirection: 'column',
        height: '100%',
      }}
    >
      <div className="card-head pad" style={{ flexWrap: 'wrap', gap: 10, minHeight: 58 }}>
        <div className="row" style={{ gap: 8 }}>
          <h2>Yêu cầu hủy gói 24 tháng</h2>
          {pendingCount > 0 && <Badge tone="orange">{pendingCount} chờ gọi</Badge>}
        </div>
        {!onlyPending && (
          <select
            className="compact-select"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(1);
            }}
          >
            <option value="ALL">Tất cả trạng thái</option>
            <option value="PENDING_RETENTION">Chờ gọi thuyết phục</option>
            <option value="RETAINED">Khách đồng ý giữ gói</option>
            <option value="APPROVED_CANCEL">Đã duyệt hủy gói</option>
          </select>
        )}
      </div>
      <div className="equal-cols-table" style={{ flex: 1 }}>
        <Table
          head={['Mã YC & Khách', 'Gói & Serial', 'Trạng thái & Xử lý']}
          empty="Chưa có yêu cầu hủy gói 24 tháng."
        >
          {pagedItems.map((item) => {
            const st = STATUS_META[item.status] || { label: item.status, tone: 'teal' };
            const customReason =
              item.customerReason && item.customerReason.trim() !== DEFAULT_CUSTOMER_REASON
                ? item.customerReason.trim()
                : '';
            const customStaffNote =
              item.staffNote && !DEFAULT_STAFF_NOTES.has(item.staffNote.trim())
                ? item.staffNote.trim()
                : '';
            return (
              <tr key={item.id}>
                <td>
                  <b>{item.requestCode}</b>
                  <div style={{ fontWeight: 600, fontSize: 13, marginTop: 2 }}>{item.elderName}</div>
                  <small style={{ display: 'block', opacity: 0.65, marginTop: 2 }}>{formatDateTime(item.createdAt)}</small>
                </td>
                <td>
                  <span style={{ fontSize: 13 }}>{item.packageName || 'Gói Cơ bản 24 tháng'}</span>
                  <small style={{ display: 'block', opacity: 0.7 }}>{item.deviceSerials || '—'}</small>
                  {customReason && (
                    <small style={{ display: 'block', opacity: 0.65, marginTop: 2 }}>{customReason}</small>
                  )}
                </td>
                <td>
                  <Badge tone={st.tone}>{st.label}</Badge>
                  {customStaffNote && (
                    <small style={{ display: 'block', opacity: 0.7, marginTop: 4 }}>{customStaffNote}</small>
                  )}
                  {item.status === 'PENDING_RETENTION' && (
                    <div className="row wrap" style={{ gap: 6, marginTop: 6 }}>
                      <Button
                        variant="primary"
                        icon="verified"
                        onClick={() => openResolveModal(item, 'RETAINED')}
                      >
                        Giữ gói
                      </Button>
                      <Button
                        variant="soft"
                        icon="assignment_return"
                        onClick={() => openResolveModal(item, 'APPROVE_CANCEL')}
                      >
                        Duyệt hủy
                      </Button>
                    </div>
                  )}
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
    </div>
  );
}
