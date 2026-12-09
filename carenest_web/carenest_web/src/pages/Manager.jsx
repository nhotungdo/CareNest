import { useEffect, useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { profiles, roleTone } from '../data/mock.js';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';
import { managerRequest } from '../managerApi.js';

const APPROVALS_PAGE_SIZE = 10;

const desiredJobLabels = {
  BATHING: 'Tắm rửa người già',
  HOUSE_CLEANING: 'Dọn dẹp nhà cửa',
  MEAL_ASSISTANCE: 'Hỗ trợ ăn uống',
  MEDICAL_ESCORT: 'Đưa đi khám bệnh',
};

const documentLabels = {
  CERTIFICATE: 'Chứng chỉ chuyên môn',
  CRIMINAL_RECORD: 'Lý lịch tư pháp',
  CV: 'CV',
  LABOR_CONTRACT: 'Hợp đồng lao động',
};

const documentPreviewTypes = {
  pdf: 'application/pdf',
  jpg: 'image/jpeg',
  jpeg: 'image/jpeg',
  png: 'image/png',
};

function DocumentPreview({ id, type, onBack }) {
  const [file, setFile] = useState(null);
  const [error, setError] = useState('');
  const label = documentLabels[type];

  useEffect(() => {
    const request = new AbortController();
    let url;
    managerRequest(`/caregiver-profiles/${id}/documents/${type}`, { download: true, signal: request.signal })
      .then(({ blob, disposition }) => {
        if (request.signal.aborted) return;
        const filename = disposition?.match(/filename="([^"]+)"/i)?.[1] ?? type;
        const extension = filename.split('.').pop().toLowerCase();
        const mimeType = Object.hasOwn(documentPreviewTypes, extension)
          ? documentPreviewTypes[extension]
          : '';
        url = URL.createObjectURL(mimeType ? blob.slice(0, blob.size, mimeType) : blob);
        setFile({ url, filename, mimeType });
      })
      .catch((failure) => {
        if (!request.signal.aborted) setError(failure.message);
      });
    return () => {
      request.abort();
      if (url) URL.revokeObjectURL(url);
    };
  }, [id, type]);

  return (
    <>
      {error && <p role="alert">{error}</p>}
      {!error && !file && <p role="status">Đang tải giấy tờ…</p>}
      {file?.mimeType === 'application/pdf' && (
        <iframe className="caregiver-document-pdf" src={file.url} title={label} />
      )}
      {file?.mimeType.startsWith('image/') && (
        <img className="caregiver-document-image" src={file.url} alt={label} />
      )}
      {file && !file.mimeType && <p>Định dạng này chỉ hỗ trợ tải xuống.</p>}
      <div className="row wrap between">
        <Button variant="outline" onClick={onBack}>Quay lại hồ sơ</Button>
        {file && <a className="btn primary" href={file.url} download={file.filename}>Tải xuống</a>}
      </div>
    </>
  );
}

async function pendingCaregivers(signal) {
  const profiles = [];
  for (let page = 0; ; page++) {
    const result = await managerRequest(`/caregiver-profiles/pending?page=${page}&size=50&sort=id`, { signal });
    profiles.push(...result.content);
    if (result.last) return profiles;
  }
}

function RejectionForm({ onSubmit }) {
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  return (
    <form onSubmit={async (event) => {
      event.preventDefault();
      if (!reason.trim() || busy) return;
      setBusy(true);
      try {
        await onSubmit(reason.trim());
      } finally {
        setBusy(false);
      }
    }}>
      <label className="label" htmlFor="rejection-reason">Lý do từ chối</label>
      <textarea className="field" id="rejection-reason" value={reason} required maxLength={1000}
        onChange={(event) => setReason(event.target.value)} rows={4} />
      <Button type="submit" variant="primary" disabled={busy || !reason.trim()}>Xác nhận từ chối</Button>
    </form>
  );
}

export function ManagerHome() {
  const { applications, careFb } = useStore();
  const pending = careFb.filter((f) => !f.done).length;
  const wait = (g) => applications.filter((a) => a.group === g).length;
  return (
    <Overview
      tag="Tổng quan điều hành Manager" tagTone="teal" title="Mô tả vai trò & Thống kê vận hành"
      text="Manager phụ trách xét duyệt hồ sơ tham gia nền tảng (Staff, Caregiver, Family), điều phối ca trực Camera AI cho Staff cùng dịch vụ hỗ trợ ngoài cho Caregiver, và theo dõi phản hồi của Family về chất lượng Caregiver. Các thao tác chi tiết được tách riêng tại từng màn hình ở thanh điều hướng bên trái."
      side={['Cập nhật hôm nay', '100% Ca trực phủ sóng', '3 phân hệ hoạt động ổn định', 'ok-text']}
      stats={[
        ['Hồ sơ chờ duyệt', applications.length, '3 nhóm vai trò', 'pending_actions', 'orange', 'warn-text'],
        ['Ca trực Camera', '10 / 12', '83% đã gán Staff', 'videocam', 'purple', '', 'ok-text'],
        ['Dịch vụ ngoài hôm nay', '14 ca', '8 tắm rửa · 6 dọn dẹp', 'cleaning_services', 'green'],
        ['Đánh giá Caregiver', '4.8 ★', `${pending} phản hồi mới`, 'reviews', 'teal', 'ok-text', 'warn-text'],
      ]}
      panels={[
        { title: 'Phê duyệt hồ sơ', icon: 'how_to_reg', badge: `${applications.length} chờ`, tone: 'orange', to: '/manager/approvals', link: 'Đi tới màn hình Phê duyệt',
          rows: [['Staff trực camera', `${wait('Staff')} chờ · 8 duyệt`], ['Caregiver', `${wait('Caregiver')} chờ · 14 duyệt`], ['Family & Elder', `${wait('Family')} chờ · 124 duyệt`]] },
        { title: 'Phân công ca', icon: 'assignment_ind', badge: '24 ca', tone: 'green', to: '/manager/assignments', link: 'Đi tới màn hình Phân công',
          rows: [['Ca Camera (Staff)', '10/12 cụm', 'ok-text'], ['Tắm rửa (Tự chia)', '8/8 đã gán', 'ok-text'], ['Dọn dẹp (Tự chia)', '6/6 hoàn tất']] },
        { title: 'Feedback Caregiver', icon: 'reviews', badge: '38 lượt', tone: 'teal', to: '/manager/feedback', link: 'Đi tới màn hình Feedback',
          rows: [['Đánh giá 5 sao', '31 lượt (81.5%)', 'ok-text'], ['Đánh giá 4 sao', '6 lượt (15.8%)'], ['Chờ Manager ghi nhận', `${pending} phản hồi mới`, 'warn-text']] },
      ]}
    />
  );
}

export function Approvals() {
  const { applications, setApplications, search, match, notify, setModal } = useStore();
  const [tab, setTab] = useState('all');
  const [page, setPage] = useState(1);
  const searchTerm = search.trim().toLowerCase();
  const [previousSearch, setPreviousSearch] = useState(searchTerm);
  const [caregivers, setCaregivers] = useState([]);
  const [loadError, setLoadError] = useState('');
  const [loading, setLoading] = useState(true);
  const [reload, setReload] = useState(0);
  const [reviewing, setReviewing] = useState(null);

  useEffect(() => {
    const request = new AbortController();
    pendingCaregivers(request.signal)
      .then((profiles) => { if (!request.signal.aborted) setCaregivers(profiles); })
      .catch((error) => { if (!request.signal.aborted) setLoadError(error.message); })
      .finally(() => { if (!request.signal.aborted) setLoading(false); });
    return () => request.abort();
  }, [reload]);

  useEffect(() => {
    const refreshOnFocus = () => setReload((value) => value + 1);
    window.addEventListener('focus', refreshOnFocus);
    return () => window.removeEventListener('focus', refreshOnFocus);
  }, []);

  const retry = () => {
    setLoading(true);
    setLoadError('');
    setReload((value) => value + 1);
  };
  const queue = [
    ...applications.filter((a) => a.group !== 'Caregiver'),
    ...caregivers.map((profile) => ({
      ...profile,
      name: profile.fullName,
      group: 'Caregiver',
      role: 'Caregiver',
      info: `${profile.experienceYears ?? 0} năm kinh nghiệm`,
      docs: profile.documents.map((type) => documentLabels[type]).join(', '),
    })),
  ];
  const count = (g) => queue.filter((a) => a.group === g).length;
  const decide = (a, ok) => {
    if (a.group === 'Caregiver') {
      if (ok) return review(a, 'APPROVED');
      setModal({ title: `Từ chối hồ sơ ${a.name}`, content:
        <RejectionForm onSubmit={(reason) => review(a, 'REJECTED', reason)} /> });
      return;
    }
    if (!ok && !window.confirm(`Từ chối hồ sơ của ${a.name}?`)) return;
    setApplications(applications.filter((x) => x.id !== a.id));
    notify(`${ok ? 'Đã duyệt' : 'Đã từ chối'} hồ sơ ${a.name}.`);
  };
  const review = async (a, decision, reason) => {
    setReviewing(a.id);
    try {
      await managerRequest(`/caregiver-profiles/${a.id}/review`, {
        body: { decision, reason, submittedAt: a.submittedAt },
      });
      setCaregivers((current) => current.filter((profile) => profile.id !== a.id));
      setModal(null);
      notify(`${decision === 'APPROVED' ? 'Đã duyệt' : 'Đã từ chối'} hồ sơ ${a.name}.`);
    } catch (error) {
      if (error.status === 409) {
        setModal(null);
        retry();
      }
      notify(error.message);
    } finally {
      setReviewing(null);
    }
  };
  const showDetails = async (a) => {
    if (a.group !== 'Caregiver') {
      setModal({ title: a.name, rows: [['Vai trò', a.role], ['Thông tin', a.info], ['Giấy tờ', a.docs]] });
      return;
    }
    try {
      const profile = await managerRequest(`/caregiver-profiles/${a.id}`);
      const desiredJobs = Array.isArray(profile.desiredJobs)
        ? profile.desiredJobs.map((job) => desiredJobLabels[job]).filter(Boolean)
        : [];
      const details = {
        title: profile.fullName,
        className: 'caregiver-details-modal',
        rows: [
          ['Vai trò', a.role],
          ['Giới thiệu', profile.personalBio || '—'],
          ['Kinh nghiệm', a.info],
          ['Kỹ năng', Array.isArray(profile.skills) ? profile.skills.join(', ') : '—'],
          ['Công việc muốn nhận', desiredJobs.length
            ? desiredJobs.map((job) => <span className="caregiver-desired-job" key={job}>{job}</span>)
            : 'Chưa chọn'],
        ],
        content: <div className="row tight wrap">
          {profile.documents.map((type) => <Button key={type} variant="outline"
            onClick={() => setModal({
              title: documentLabels[type],
              className: 'caregiver-document-modal',
              content: <DocumentPreview key={type} id={profile.id} type={type} onBack={() => setModal(details)} />,
            })}>{documentLabels[type]}</Button>)}
        </div>,
      };
      setModal(details);
    } catch (error) {
      notify(error.message);
    }
  };
  const list = queue.filter((a) => (tab === 'all' || a.group === tab) && match(a.name, a.info, a.role));
  const pageCount = Math.max(1, Math.ceil(list.length / APPROVALS_PAGE_SIZE));
  const currentPage = searchTerm === previousSearch ? Math.min(page, pageCount) : 1;
  if (searchTerm !== previousSearch) setPreviousSearch(searchTerm);
  if (page !== currentPage) setPage(currentPage);

  const firstIndex = (currentPage - 1) * APPROVALS_PAGE_SIZE;
  const lastIndex = Math.min(firstIndex + APPROVALS_PAGE_SIZE, list.length);
  const changeTab = (value) => {
    setTab(value);
    setPage(1);
  };

  return (
    <>
      <PageHead title="Thao tác Phê duyệt hồ sơ" sub="Kiểm tra giấy tờ định danh, chứng chỉ hành nghề và phê duyệt tài khoản Staff, Caregiver, Family">
        <Badge tone="orange">{queue.length} hồ sơ chờ duyệt</Badge>
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="how_to_reg" size={20} />Hàng đợi xét duyệt</h2>
          <Tabs value={tab} onChange={changeTab} items={[['all', `Tất cả (${queue.length})`], ['Staff', `Staff (${count('Staff')})`], ['Caregiver', `Caregiver (${count('Caregiver')})`], ['Family', `Family (${count('Family')})`]]} />
        </div>
        {(tab === 'all' || tab === 'Caregiver') && loading && <p className="pad" role="status">Đang tải hồ sơ Caregiver…</p>}
        {(tab === 'all' || tab === 'Caregiver') && loadError && <div className="pad" role="alert">
          {loadError} <Button variant="outline" onClick={retry}>Thử lại</Button>
        </div>}
        <Table head={['Ứng viên / Gia đình', 'Vai trò', 'Giấy tờ đính kèm', 'Trạng thái', 'Thao tác']} empty="Không có hồ sơ chờ duyệt.">
          {list.slice(firstIndex, lastIndex).map((a) => (
            <tr key={`${a.group}-${a.id}`}>
              <td className="col-name"><b>{a.name}</b><small>{a.info}</small></td>
              <td><Badge tone={roleTone[a.role]}>{a.role}</Badge></td>
              <td className="col-docs">{a.docs}</td>
              <td><Badge tone="orange">Chờ duyệt</Badge></td>
              <td>
                <div className="row tight right">
                  <Button variant="outline" onClick={() => showDetails(a)}>Xem chi tiết</Button>
                  <Button variant="primary" disabled={reviewing === a.id} onClick={() => decide(a, true)}>Duyệt</Button>
                  <Button variant="ghost" disabled={reviewing === a.id} onClick={() => decide(a, false)}>Từ chối</Button>
                </div>
              </td>
            </tr>
          ))}
        </Table>
        {list.length > 0 && (
          <nav className="approvals-pagination row between" aria-label="Phân trang hồ sơ">
            <small role="status">Hiển thị {firstIndex + 1}–{lastIndex} trong {list.length} hồ sơ</small>
            <div className="row tight">
              <Button variant="outline" disabled={currentPage === 1} onClick={() => setPage(currentPage - 1)}>Previous</Button>
              <small>Trang {currentPage} / {pageCount}</small>
              <Button variant="outline" disabled={currentPage === pageCount} onClick={() => setPage(currentPage + 1)}>Next</Button>
            </div>
          </nav>
        )}
      </div>
    </>
  );
}

const Slot = ({ title, sub, badge, tone, children }) => (
  <div className={`slot ${children ? 'open' : ''}`}>
    <div className="row between"><div><b>{title}</b><small>{sub}</small></div><Badge tone={tone}>{badge}</Badge></div>
    {children}
  </div>
);

export function Assignments() {
  const { notify } = useStore();
  const [staff, setStaff] = useState('Nguyễn Minh Tuấn (STF-01)');
  const [assigned, setAssigned] = useState(null);
  return (
    <>
      <PageHead title="Thao tác Phân công công việc" sub="Gán nhân sự Staff cho các cụm Camera AI theo ca và giám sát lịch Caregiver do hệ thống tự động phân bổ">
        <Badge>{assigned ? '0 ca Staff cần gán' : '1 ca Staff cần gán'}</Badge>
      </PageHead>
      <div className="assign-grid">
        <section className="card">
          <div className="card-head"><h2><Icon name="videocam" size={20} />Phân công ca trực Camera (Staff)</h2><b className="primary-text">Ca đêm 22:00 – 06:00</b></div>
          <Slot title="Cụm Camera A (40 gia đình)" sub="Phạm Quỳnh Anh · Đã xác nhận" badge="Đã phân công" tone="green" />
          {assigned ? <Slot title="Cụm Camera B (42 gia đình)" sub={`${assigned} · Chờ xác nhận`} badge="Đã phân công" tone="green" /> : (
            <Slot title="Cụm Camera B (42 gia đình)" sub="Chưa gán nhân sự trực đêm" badge="Chờ gán" tone="orange">
              <div className="row">
                <select className="grow" value={staff} onChange={(e) => setStaff(e.target.value)} aria-label="Chọn Staff">
                  <option>Nguyễn Minh Tuấn (STF-01)</option><option>Trần Thu Hà (STF-02)</option>
                </select>
                <Button variant="primary" onClick={() => { setAssigned(staff); notify(`Đã phân công ${staff} cho Cụm B.`); }}>Phân công</Button>
              </div>
            </Slot>
          )}
          <Slot title="Cụm Camera C (42 gia đình)" sub="Lê Hoàng Nam · Đang trực" badge="Đã phân công" tone="green" />
        </section>
        <section className="card">
          <div className="card-head"><h2><Icon name="auto_awesome" size={20} />Giám sát ca Caregiver</h2><Badge>Hệ thống tự chia</Badge></div>
          <Slot title="Tắm rửa hỗ trợ · Bác Lan (14:00)" sub="Hệ thống tự gán: ĐD. Nguyễn Thị Hoa" badge="Đã tự chia" tone="teal" />
          <Slot title="Dọn dẹp nhà cửa · Ông Hùng (09:00)" sub="Hệ thống tự gán: Hộ lý Trần Mai" badge="Đang thực hiện" tone="green" />
          <Slot title="Tắm rửa hỗ trợ · Bà Tư (16:30)" sub="Hệ thống tự gán: ĐD. Nguyễn Thị Hoa" badge="Đã xác nhận" tone="green" />
          <p className="foot-note">Hệ thống tự động phân bổ Caregiver theo khu vực & lịch rảnh; Manager chỉ theo dõi trạng thái thực hiện.</p>
        </section>
      </div>
    </>
  );
}

export function Profiles() {
  const { match, setModal } = useStore();
  const [tab, setTab] = useState('all');
  const list = profiles.filter((p) => (tab === 'all' || p.group === tab) && match(p.name, p.info, p.scope));
  return (
    <>
      <PageHead title="Hồ sơ chung hệ thống" sub="Chọn nhóm đối tượng để xem danh sách và thông tin chi tiết của Gia đình, Staff trực camera và Caregiver">
        <Tabs value={tab} onChange={setTab} items={[['all', 'Tất cả (146)'], ['Gia đình', 'Gia đình (124)'], ['Staff trực camera', 'Staff (8)'], ['Caregiver', 'Caregiver (14)']]} />
      </PageHead>
      <div className="card flush">
        <div className="card-head pad"><h2><Icon name="folder_shared" size={20} />Danh sách hồ sơ đang hoạt động</h2><small className="strong">Hiển thị {list.length} hồ sơ tiêu biểu</small></div>
        <Table head={['Họ tên / Gia đình', 'Nhóm hồ sơ', 'Phạm vi / Thiết bị', 'Trạng thái', 'Thao tác']}>
          {list.map((p) => (
            <tr key={p.name}>
              <td><b>{p.name}</b><small>{p.info}</small></td>
              <td><Badge tone={roleTone[p.group]}>{p.group}</Badge></td>
              <td>{p.scope}</td>
              <td><Badge tone={p.tone}>{p.status}</Badge></td>
              <td className="right"><Button variant="outline" onClick={() => setModal({ title: p.name, rows: [['Nhóm', p.group], ['Thông tin', p.info], ['Phạm vi', p.scope], ['Trạng thái', p.status]] })}>Xem chi tiết</Button></td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}

export function CaregiverFeedback() {
  const { careFb, setCareFb, match, notify } = useStore();
  const [tab, setTab] = useState('all');
  const pending = careFb.filter((f) => !f.done).length;
  const list = careFb.filter((f) => (tab === 'all' || (tab === 'done') === f.done) && match(f.title, f.from, f.text));
  return (
    <>
      <PageHead title="Tiếp nhận & Xử lý Feedback Caregiver" sub="Theo dõi đánh giá của Family về dịch vụ tắm rửa, dọn dẹp của Caregiver và ghi nhận điều chỉnh nhân sự">
        <Tabs value={tab} onChange={setTab} items={[['all', `Tất cả (${careFb.length})`], ['wait', `Chờ ghi nhận (${pending})`], ['done', `Đã ghi nhận (${careFb.length - pending})`]]} />
      </PageHead>
      <div className="grid-2">
        {list.map((f) => (
          <article className="card feedback" key={f.id}>
            <div className="row between"><b>{f.title}</b><Badge tone={f.done ? 'green' : 'orange'}>{f.stars}★ · {f.done ? 'Đã ghi nhận' : 'Chờ ghi nhận'}</Badge></div>
            <p>"{f.text}"</p>
            <small>{f.from}</small>
            <div className="card-actions">
              {f.done ? <b className="ok-text saved">Đã lưu hồ sơ thi đua</b> : (
                <Button variant="primary" onClick={() => { setCareFb(careFb.map((x) => (x.id === f.id ? { ...x, done: true } : x))); notify('Đã ghi nhận phản hồi.'); }}>Ghi nhận phản hồi</Button>
              )}
            </div>
          </article>
        ))}
      </div>
    </>
  );
}
