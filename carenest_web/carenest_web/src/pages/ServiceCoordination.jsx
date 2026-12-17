import { useCallback, useEffect, useState } from 'react';
import { Badge, Button, PageHead, Pagination, Table } from '../components/ui.jsx';
import { apiRequest } from '../services/apiClient.js';
import { useStore } from '../store.jsx';

const base = '/manager/service-coordination';
const serviceGroups = {
  PERSONAL_CARE: 'Chăm sóc cá nhân',
  DAILY_LIVING: 'Hỗ trợ sinh hoạt',
  EMOTIONAL_SUPPORT: 'Chăm sóc tinh thần',
  OUTSIDE_SUPPORT: 'Hỗ trợ bên ngoài',
};

const statuses = {
  DRAFT_WAITING_FAMILY: 'Chờ gia đình duyệt',
  FAMILY_APPROVED: 'Gia đình đã duyệt',
  FAMILY_REJECTED: 'Gia đình từ chối',
  ASSIGNED: 'Đã phân công',
  COMPLETED: 'Đã hoàn thành',
};

const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' });
const workTime = new Intl.DateTimeFormat('vi-VN', {
  timeZone: 'Asia/Ho_Chi_Minh', dateStyle: 'short', timeStyle: 'short',
});

function formatWorkTime(value) {
  return value ? workTime.format(new Date(value + '+07:00')) : '—';
}

function usePage(path, search = '', filters = '') {
  const scope = JSON.stringify([search, filters]);
  const [cursor, setCursor] = useState({ scope, index: 0 });
  const index = cursor.scope === scope ? cursor.index : 0;
  const setIndex = useCallback((next) => setCursor({ scope, index: next }), [scope]);
  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState(null);
  const query = `${base}/${path}?page=${index}&size=20&search=${encodeURIComponent(search)}${filters}`;
  const key = `${query}:${revision}`;

  useEffect(() => {
    const controller = new AbortController();
    apiRequest(query, { signal: controller.signal })
      .then((data) => setResult({ key, data }))
      .catch((error) => {
        if (!controller.signal.aborted) setResult({ key, error: error.message });
      });
    return () => controller.abort();
  }, [key, query]);

  return {
    data: result?.key === key ? result.data : null,
    error: result?.key === key ? result.error : null,
    loading: result?.key !== key,
    setIndex,
    reload: () => setRevision((value) => value + 1),
  };
}

function ListState({ list, empty }) {
  if (list.loading) return <p role="status">Đang tải…</p>;
  if (list.error) {
    return <p role="alert">{list.error} <Button onClick={list.reload}>Tải lại</Button></p>;
  }
  return list.data?.items.length ? null : <p>{empty}</p>;
}

function Pages({ list }) {
  const data = list.data;
  if (!data || data.totalPages < 2) return null;
  return (
    <nav className="row between" aria-label="Phân trang">
      <Button disabled={data.page === 0} onClick={() => list.setIndex(data.page - 1)}>Trang trước</Button>
      <span>Trang {data.page + 1} / {data.totalPages}</span>
      <Button disabled={data.page + 1 >= data.totalPages} onClick={() => list.setIndex(data.page + 1)}>Trang sau</Button>
    </nav>
  );
}

export function ServiceCatalog() {
  const { notify, search, setSearch, setModal } = useStore();
  const [group, setGroup] = useState('');
  const [status, setStatus] = useState('');
  const [busy, setBusy] = useState(false);
  const filters = (group ? '&serviceGroup=' + group : '') + (status ? '&active=' + status : '');
  const list = usePage('catalog', search, filters);
  const { data, setIndex } = list;
  const outdatedApi = data && (!Number.isInteger(data.activeCount) || !Number.isInteger(data.inactiveCount));

  useEffect(() => {
    if (data?.page > 0 && data.page >= data.totalPages) {
      setIndex(Math.max(0, data.totalPages - 1));
    }
  }, [data, setIndex]);

  async function showDetails(item) {
    setBusy(true);
    try {
      const details = await apiRequest(base + '/catalog/' + item.id);
      setModal({
        title: details.name,
        rows: [
          ['Mã dịch vụ', details.code],
          ['Nhóm dịch vụ', serviceGroups[details.serviceGroup]],
          ['Mô tả', details.description],
          ['Giá/lượt', money.format(details.priceVnd)],
          ['Thời lượng', details.durationMinutes + ' phút'],
          ['Trạng thái', <ServiceBadge active={details.active} />],
        ],
      });
    } catch (error) {
      notify(error.message);
    } finally {
      setBusy(false);
    }
  }

  function openEditor(item = {}) {
    setModal({
      title: item.id ? 'Chỉnh sửa dịch vụ' : 'Thêm dịch vụ',
      className: 'caregiver-details-modal',
      content: (
        <ServiceEditor
          key={item.id || 'new'}
          item={item}
          onClose={() => setModal(null)}
          onSaved={() => {
            setModal(null);
            list.reload();
            notify(item.id ? 'Đã cập nhật dịch vụ.' : 'Đã thêm dịch vụ.');
          }}
        />
      ),
    });
  }

  async function changeStatus(item) {
    const message = item.active
      ? 'Bạn có chắc chắn muốn ngừng cung cấp dịch vụ này? Dịch vụ sẽ không còn xuất hiện trong danh mục đặt mới. Dữ liệu lịch sử vẫn được giữ nguyên.'
      : 'Bạn có muốn kích hoạt lại dịch vụ này?';
    if (!window.confirm(message)) return;
    setBusy(true);
    try {
      await apiRequest(base + '/catalog/' + item.id + '/status', {
        method: 'PUT',
        body: { active: !item.active },
      });
      list.reload();
      notify(item.active ? 'Đã ngừng cung cấp dịch vụ.' : 'Đã kích hoạt lại dịch vụ.');
    } catch (error) {
      notify(error.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <PageHead title="Quản lý dịch vụ">
        <Button variant="primary" icon="add" disabled={busy || outdatedApi} onClick={() => openEditor()}>
          Thêm dịch vụ
        </Button>
      </PageHead>
      <section className="card service-catalog" aria-label="Danh sách dịch vụ">
        {data && !outdatedApi && (
          <dl className="service-catalog-summary">
            <div><dt>Tổng số dịch vụ</dt><dd>{data.activeCount + data.inactiveCount}</dd></div>
            <div><dt>Đang hoạt động</dt><dd>{data.activeCount}</dd></div>
            <div><dt>Ngừng cung cấp</dt><dd>{data.inactiveCount}</dd></div>
          </dl>
        )}
        <div className="service-catalog-filters">
          <label className="field">
            <input
              aria-label="Tìm theo tên dịch vụ"
              placeholder="Tìm theo tên dịch vụ"
              value={search}
              onChange={(event) => setSearch(event.target.value)}
            />
          </label>
          <select className="compact-select" aria-label="Nhóm dịch vụ" value={group} disabled={outdatedApi}
            onChange={(event) => setGroup(event.target.value)}>
            <option value="">Tất cả nhóm</option>
            {Object.entries(serviceGroups).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
          <select className="compact-select" aria-label="Trạng thái" value={status} disabled={outdatedApi}
            onChange={(event) => setStatus(event.target.value)}>
            <option value="">Tất cả trạng thái</option>
            <option value="true">Đang hoạt động</option>
            <option value="false">Ngừng cung cấp</option>
          </select>
          {(search || group || status) && (
            <Button onClick={() => { setSearch(''); setGroup(''); setStatus(''); }}>
              Xóa bộ lọc
            </Button>
          )}
        </div>
        {!data && <ListState list={list} empty="Không tìm thấy dịch vụ." />}
        {outdatedApi && (
          <p role="alert">
            Backend đang chạy bản cũ. Hãy khởi động lại backend để tải danh mục và bộ lọc.
            {' '}<Button onClick={list.reload}>Tải lại</Button>
          </p>
        )}
        {data && !outdatedApi && (
          <>
            <Table head={['STT', 'Mã dịch vụ', 'Tên dịch vụ', 'Nhóm dịch vụ', 'Giá/lượt', 'Thời lượng', 'Trạng thái', 'Thao tác']}
              empty="Không có dịch vụ phù hợp với bộ lọc.">
              {data.items.map((item, index) => (
                <tr key={item.id}>
                  <td>{data.page * data.size + index + 1}</td>
                  <td className="service-catalog-code">{item.code}</td>
                  <td><strong>{item.name}</strong></td>
                  <td><Badge>{serviceGroups[item.serviceGroup] ?? item.serviceGroup ?? '—'}</Badge></td>
                  <td className="service-catalog-number">{money.format(item.priceVnd)}</td>
                  <td className="service-catalog-number">{item.durationMinutes} phút</td>
                  <td><ServiceBadge active={item.active} /></td>
                  <td>
                    <div className="service-catalog-actions">
                      <Button variant="outline" icon="visibility" aria-label="Xem chi tiết" title="Xem chi tiết"
                        disabled={busy} onClick={() => showDetails(item)} />
                      <Button variant="outline" icon="edit" aria-label="Chỉnh sửa" title="Chỉnh sửa"
                        disabled={busy} onClick={() => openEditor(item)} />
                      <Button variant={item.active ? 'warn' : 'tint'}
                        aria-label={item.active ? 'Ngừng cung cấp' : 'Kích hoạt lại'}
                        title={item.active ? 'Ngừng cung cấp' : 'Kích hoạt lại'}
                        disabled={busy} onClick={() => changeStatus(item)}>
                        {item.active ? 'Ngừng' : 'Kích hoạt'}
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </Table>
            <Pagination page={data.page + 1} pageSize={data.size} totalItems={data.totalElements}
              label="dịch vụ" onPageChange={(page) => list.setIndex(page - 1)} />
          </>
        )}
      </section>
    </>
  );
}

function ServiceBadge({ active }) {
  return <Badge tone={active ? 'green' : 'orange'}>{active ? 'Đang hoạt động' : 'Ngừng cung cấp'}</Badge>;
}

function ServiceEditor({ item, onClose, onSaved }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function save(event) {
    event.preventDefault();
    if (busy) return;
    const fields = new FormData(event.currentTarget);
    const service = {
      name: fields.get('name').trim(),
      description: fields.get('description').trim(),
      durationMinutes: Number(fields.get('durationMinutes')),
      priceVnd: Number(fields.get('priceVnd')),
    };
    if (!service.name || !service.description) {
      setError('Vui lòng nhập tên và mô tả dịch vụ.');
      return;
    }
    setBusy(true);
    setError('');
    try {
      await apiRequest(item.id ? base + '/catalog/' + item.id : base + '/catalog', {
        method: item.id ? 'PUT' : 'POST',
        body: item.id ? service : {
          code: fields.get('code').trim().toUpperCase(),
          serviceGroup: fields.get('serviceGroup'),
          active: fields.has('active'),
          service,
        },
      });
      onSaved();
    } catch (failure) {
      setError(failure.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="coordination-form" onSubmit={save}>
      <fieldset disabled={busy}>
        <label>Mã dịch vụ
          <input name="code" required maxLength={40} pattern="[A-Za-z0-9_\-]+"
            defaultValue={item.code || ''} readOnly={Boolean(item.id)} />
        </label>
        <label>Nhóm dịch vụ
          <select name="serviceGroup" required disabled={Boolean(item.id)} defaultValue={item.serviceGroup || ''}>
            <option value="">Chọn nhóm dịch vụ</option>
            {Object.entries(serviceGroups).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        </label>
        <label>Tên dịch vụ<input name="name" required maxLength={120} defaultValue={item.name || ''} /></label>
        <label>Giá/lượt (VNĐ)
          <input type="number" name="priceVnd" required min="1" max="999999999999" step="1" defaultValue={item.priceVnd ?? ''} />
        </label>
        <label>Thời lượng tiêu chuẩn (phút)
          <input type="number" name="durationMinutes" required min="1" max="1440" step="1" defaultValue={item.durationMinutes ?? ''} />
        </label>
        <label className="coordination-wide">Mô tả
          <textarea name="description" required maxLength={1000} defaultValue={item.description || ''} />
        </label>
        {item.id ? <ServiceBadge active={item.active} /> : (
          <label className="coordination-checkbox">
            <input name="active" type="checkbox" defaultChecked /> Đang hoạt động
          </label>
        )}
      </fieldset>
      {error && <p role="alert">{error}</p>}
      <div className="row">
        <Button variant="primary" type="submit" disabled={busy}>{busy ? 'Đang lưu…' : 'Lưu'}</Button>
        <Button onClick={onClose} disabled={busy}>Hủy</Button>
      </div>
    </form>
  );
}

export function CaregiverCoordination() {
  const { refreshFromApi, search } = useStore();
  const list = usePage('jobs', search);
  const [selected, setSelected] = useState(null);
  const [monitoring, setMonitoring] = useState(null);
  const [message, setMessage] = useState('');

  function assigned(booking) {
    setSelected(null);
    setMessage(`Đã phân công ${booking.caregiverName} cho ca ${booking.serviceName}.`);
    list.reload();
    void refreshFromApi();
  }

  return (
    <section className="card" aria-label="Phân công caregiver">
      <div className="card-head"><h2>Phân công caregiver</h2></div>
      {message && <p role="status">{message}</p>}
      <ListState list={list} empty="Chưa có yêu cầu dịch vụ thuộc phạm vi quản lý." />
      {list.data?.items.map((job) => (
        <div key={job.id} className="slot">
          <div className="row between">
            <div>
              <b>{job.serviceName} · {job.elderName}</b>
              <small>{formatWorkTime(job.startsAt)}{job.endsAt ? ` – ${formatWorkTime(job.endsAt)}` : ''}</small>
              {job.familyMemberName && <small>Gia đình · {job.familyMemberName}</small>}
              {job.priceVnd != null && <small>Giá đã chốt · {money.format(job.priceVnd)}</small>}
              {job.caregiverName && <small>Caregiver · {job.caregiverName}</small>}
              {!job.caregiverName && job.blockingReason && <small>{job.blockingReason}</small>}
            </div>
            <Badge tone={job.status === 'ASSIGNED' ? 'teal' : 'blue'}>{statuses[job.status] || job.status}</Badge>
          </div>
          <div className="row wrap">
            {job.matchingState && <Badge>{matchingStates[job.matchingState]}</Badge>}
            {(!job.blockingReason || job.matchingState === 'CONFIRMED' || job.matchingState === 'NEEDS_MANAGER'
              || job.matchingState === 'INVITING' || job.matchingState === 'MATCHING_FAILED') && (
              <Button onClick={() => setMonitoring(monitoring === job.id ? null : job.id)}>
                {monitoring === job.id ? 'Ẩn theo dõi' : 'Theo dõi phân công'}
              </Button>
            )}
            {!job.blockingReason && job.matchingState !== 'INVITING' && (
              <Button onClick={() => { setSelected(job.id); setMessage(''); }} disabled={selected !== null}>
                Chọn caregiver
              </Button>
            )}
          </div>
          {monitoring === job.id && <MatchingMonitor job={job} onChanged={list.reload} />}
          {selected === job.id && <CandidatePicker job={job} onClose={() => setSelected(null)} onAssigned={assigned} />}
        </div>
      ))}
      {selected === null && <Pages list={list} />}
    </section>
  );
}

const matchingStates = {
  RETRY_WAIT: 'Chờ tự động tìm lại',
  MATCHING_FAILED: 'Đã hết hạn tìm người',
  NOT_STARTED: 'Chưa tìm người',
  INVITING: 'Đang chờ phản hồi',
  NEEDS_MANAGER: 'Cần Manager xử lý',
  CONFIRMED: 'Đã xác nhận',
};

const matchingReasons = {
  MATCHING_DEADLINE_REACHED: 'Đã đến hạn chót trước ca 1 giờ.',
  NO_ELIGIBLE_CAREGIVERS: 'Không có Caregiver đủ điều kiện.',
  CANDIDATES_EXHAUSTED: 'Đã mời hết ứng viên.',
  BOOKING_NO_LONGER_READY: 'Booking không còn đủ điều kiện.',
  TECHNICAL_ERROR: 'Có lỗi kỹ thuật khi xử lý phân công.',
};

const offerStates = {
  PENDING: 'Đang chờ',
  ACCEPTED: 'Đã chấp nhận',
  REJECTED: 'Đã từ chối',
  EXPIRED: 'Hết hạn',
  UNAVAILABLE: 'Không còn khả dụng',
};

function MatchingMonitor({ job, onChanged }) {
  const path = `${base}/jobs/${job.id}/matching`;
  const [progress, setProgress] = useState(null);
  const [failure, setFailure] = useState('');
  const [busy, setBusy] = useState(false);
  const state = progress?.state;
  const canStart = !job.blockingReason && state === 'NOT_STARTED';
  const points = (value) => new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 }).format(value);

  useEffect(() => {
    const controller = new AbortController();
    async function load() {
      try {
        setProgress(await apiRequest(path, { signal: controller.signal }));
        setFailure('');
      } catch (error) {
        if (!controller.signal.aborted) setFailure(error.message);
      }
    }
    void load();
    const interval = setInterval(load, 10000);
    return () => {
      controller.abort();
      clearInterval(interval);
    };
  }, [path]);

  async function start() {
    setBusy(true);
    setFailure('');
    try {
      setProgress(await apiRequest(path, { method: 'POST' }));
      onChanged();
    } catch (error) {
      setFailure(error.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-label="Theo dõi phân công tự động">
      {failure && <p role="alert">{failure}</p>}
      {!progress && !failure && <p role="status">Đang tải lịch sử lời mời…</p>}
      {progress && (
        <>
          <p role="status">{matchingStates[state]} {matchingReasons[progress.reason]}</p>
          {canStart && (
            <Button variant="primary" onClick={start} disabled={busy}>
              Bắt đầu tìm Caregiver
            </Button>
          )}
          <Table head={['Lượt', 'Caregiver', 'Điểm', 'Khoảng cách', 'Phản hồi', 'Hạn phản hồi']}
            empty="Chưa có lời mời.">
            {progress.history.map((offer) => (
              <tr key={offer.id}>
                <td>{offer.round}</td>
                <td>{offer.caregiverName}</td>
                <td>
                  <strong>{points(offer.score)}/100</strong>
                  <small>Loại việc {offer.preferencePoints}, nhóm {offer.specialtyPoints},
                    khoảng cách {points(offer.distancePoints)}, kinh nghiệm {offer.experiencePoints}</small>
                </td>
                <td>{offer.distanceKm == null ? 'Thiếu dữ liệu vị trí'
                  : `${points(offer.distanceKm)} km${offer.estimatedDistance ? ' (ước tính)' : ''}`}</td>
                <td>{offerStates[offer.state]}</td>
                <td>{formatWorkTime(offer.expiresAt)}</td>
              </tr>
            ))}
          </Table>
        </>
      )}
    </section>
  );
}

function CandidatePicker({ job, onClose, onAssigned }) {
  const path = `${base}/jobs/${job.id}`;
  const [candidates, setCandidates] = useState(null);
  const [choice, setChoice] = useState('');
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    apiRequest(`${path}/candidates`, { signal: controller.signal })
      .then(setCandidates)
      .catch((failure) => {
        if (!controller.signal.aborted) setError(failure.message);
      });
    return () => controller.abort();
  }, [path]);

  async function confirm() {
    if (!choice || saving) return;
    setSaving(true);
    setError('');
    try {
      const assigned = await apiRequest(`${path}/assignment`, {
        method: 'PUT', body: { caregiverId: choice },
      });
      onAssigned(assigned);
    } catch (failure) {
      setError(failure.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="coordination-form">
      {!candidates && !error && <p role="status">Đang tìm caregiver phù hợp…</p>}
      {error && <p role="alert">{error}</p>}
      {candidates?.length === 0 && <p>Chưa có caregiver đáp ứng kỹ năng và lịch cho ca này.</p>}
      {candidates?.length > 0 && (
        <label>Caregiver phù hợp
          <select value={choice} onChange={(event) => setChoice(event.target.value)} disabled={saving}>
            <option value="">Chọn caregiver</option>
            {candidates.map((candidate) => (
              <option key={candidate.id} value={candidate.id}>
                {[candidate.fullName, candidate.preferredWorkArea, candidate.prefersService && 'Ưu tiên loại việc này'].filter(Boolean).join(' · ')}
              </option>
            ))}
          </select>
        </label>
      )}
      <div className="row">
        <Button onClick={confirm} disabled={!choice || saving}>Xác nhận phân công</Button>
        <Button onClick={onClose} disabled={saving}>Đóng</Button>
      </div>
    </div>
  );
}
