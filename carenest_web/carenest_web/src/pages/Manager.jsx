import { useEffect, useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';
import { managerRequest } from '../managerApi.js';

const APPROVALS_PAGE_SIZE = 10;

const desiredJobLabels = {
  BATHING: 'Tắm rửa người già',
  HOUSE_CLEANING: 'Dọn dẹp nhà cửa',
  MEAL_ASSISTANCE: 'Hỗ trợ ăn uống',
  MEDICAL_ESCORT: 'Đưa đi khám bệnh',
  COMPANIONSHIP: 'Tâm sự',
  TRAVEL_COMPANION: 'Đưa đi du lịch',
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

const recruitmentMeta = {
  PENDING: { label: 'Chờ duyệt', tone: 'orange' },
  APPROVED: { label: 'Đã duyệt', tone: 'green' },
  REJECTED: { label: 'Đã từ chối', tone: 'red' },
};

const serviceStatusMeta = {
  DRAFT_WAITING_FAMILY: { label: 'Chờ gia đình duyệt', tone: 'orange' },
  FAMILY_APPROVED: { label: 'Gia đình đã duyệt', tone: 'blue' },
  FAMILY_REJECTED: { label: 'Gia đình từ chối', tone: 'red' },
  ASSIGNED: { label: 'Đã phân công', tone: 'teal' },
  COMPLETED: { label: 'Đã hoàn thành', tone: 'green' },
};

const shiftText = {
  MORNING: 'Ca sáng (07:00–15:00)',
  AFTERNOON: 'Ca chiều (15:00–23:00)',
  NIGHT: 'Ca đêm (23:00–07:00)',
};

function formatDateTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' });
}

function isStaffOnline(s) {
  return s.dutyStatus === 'ONLINE' || Boolean(s.isOnlineOnDuty);
}

function getStaffShift(s) {
  return s.shiftPreference || s.workShift || 'MORNING';
}

export function ManagerHome() {
  const { elders, staffs, shifts, caregivers, serviceRequests, feedbacks } = useStore();
  const pendingCaregivers = caregivers.filter((c) => c.recruitmentStatus === 'PENDING').length;
  const approvedCaregivers = caregivers.filter((c) => c.recruitmentStatus === 'APPROVED').length;
  const onlineStaffs = staffs.filter((s) => isStaffOnline(s) && s.accountStatus === 'ACTIVE').length;
  const activeShifts = shifts.filter((s) => s.status === 'ACTIVE').length;
  const assignedReq = serviceRequests.filter((r) => r.status === 'ASSIGNED').length;
  const newFb = feedbacks.filter((f) => f.status === 'NEW').length;

  return (
    <Overview
      tag="Tổng quan điều hành Manager"
      tagTone="teal"
      title="Mô tả vai trò & Thống kê vận hành trực tiếp"
      text="Manager quản lý hồ sơ Monitoring Staff, lập lịch ca trực Camera AI 3 ca (07:00–15:00 / 15:00–23:00 / 23:00–07:00), quản lý thiết bị & ngưỡng sinh hiệu, xét duyệt hồ sơ Caregiver và theo dõi phản hồi dịch vụ trực tiếp từ MySQL."
      side={['Trạng thái CSDL', `${onlineStaffs}/${staffs.length} Staff đang trực`, `${elders.length} Gia đình · ${shifts.length} ca trực`, 'ok-text']}
      stats={[
        ['Monitoring Staff', staffs.length, `${onlineStaffs} đang trực Online`, 'badge', 'teal', '', 'ok-text'],
        ['Ca trực Giám sát', `${activeShifts} / ${shifts.length}`, 'Lịch trực Sáng · Chiều · Đêm', 'calendar_month', 'purple', '', 'ok-text'],
        ['Caregiver chờ duyệt', pendingCaregivers, `${caregivers.length} tổng ứng viên`, 'pending_actions', 'orange', pendingCaregivers > 0 ? 'warn-text' : 'ok-text'],
        ['Feedback Caregiver', feedbacks.length, `${newFb} phản hồi mới`, 'reviews', 'green', 'ok-text', newFb > 0 ? 'warn-text' : ''],
      ]}
      panels={[
        {
          title: 'Quản lý Staff & Ca trực',
          icon: 'badge',
          badge: `${onlineStaffs} online`,
          tone: 'teal',
          to: '/manager/staffs',
          link: 'Đi tới Quản lý Staff',
          rows: [
            ['Tổng Monitoring Staff', `${staffs.length} nhân sự`],
            ['Đang trực Online', `${onlineStaffs} nhân sự`, 'ok-text'],
            ['Lịch ca hôm nay', `${shifts.length} ca (${activeShifts} đang trực)`, 'ok-text'],
          ],
        },
        {
          title: 'Lịch ca trực Camera AI',
          icon: 'calendar_month',
          badge: `${shifts.length} ca`,
          tone: 'purple',
          to: '/manager/shifts',
          link: 'Đi tới Lập lịch Ca trực',
          rows: [
            ['Ca sáng (07:00–15:00)', `${shifts.filter((s) => s.shiftType === 'MORNING').length} ca`],
            ['Ca chiều (15:00–23:00)', `${shifts.filter((s) => s.shiftType === 'AFTERNOON').length} ca`, 'ok-text'],
            ['Ca đêm (23:00–07:00)', `${shifts.filter((s) => s.shiftType === 'NIGHT').length} ca`],
          ],
        },
        {
          title: 'Phê duyệt & Dịch vụ ngoài',
          icon: 'how_to_reg',
          badge: `${pendingCaregivers} chờ`,
          tone: pendingCaregivers > 0 ? 'orange' : 'green',
          to: '/manager/approvals',
          link: 'Đi tới màn hình Phê duyệt',
          rows: [
            ['Caregiver chờ duyệt / đã duyệt', `${pendingCaregivers} chờ · ${approvedCaregivers} duyệt`],
            ['Yêu cầu Caregiver đang gán', `${assignedReq} / ${serviceRequests.length} ca`],
            ['Feedback chờ ghi nhận', `${newFb} phản hồi mới`, newFb > 0 ? 'warn-text' : 'ok-text'],
          ],
        },
      ]}
    />
  );
}

export function Approvals() {
  const { caregivers: allCaregivers, decideCaregiver, refreshFromApi, loading: storeLoading, match, notify, setModal } = useStore();
  const [tab, setTab] = useState('SUBMITTED');
  const [page, setPage] = useState(1);
  const [submittedProfiles, setSubmittedProfiles] = useState([]);
  const [loadError, setLoadError] = useState('');
  const [loadingPending, setLoadingPending] = useState(true);
  const [reload, setReload] = useState(0);
  const [reviewingId, setReviewingId] = useState(null);

  useEffect(() => {
    const request = new AbortController();
    pendingCaregivers(request.signal)
      .then((profiles) => {
        if (!request.signal.aborted) {
          setSubmittedProfiles(profiles);
          setLoadError('');
        }
      })
      .catch((error) => {
        if (!request.signal.aborted) setLoadError(error.message);
      })
      .finally(() => {
        if (!request.signal.aborted) setLoadingPending(false);
      });
    return () => request.abort();
  }, [reload]);

  useEffect(() => {
    const refreshOnFocus = () => setReload((value) => value + 1);
    window.addEventListener('focus', refreshOnFocus);
    return () => window.removeEventListener('focus', refreshOnFocus);
  }, []);

  const retry = () => {
    setLoadingPending(true);
    setLoadError('');
    setReload((value) => value + 1);
  };

  const reviewSubmitted = async (profile, decision, reason) => {
    setReviewingId(profile.id);
    try {
      await managerRequest(`/caregiver-profiles/${profile.id}/review`, {
        body: { decision, reason, submittedAt: profile.submittedAt },
      });
      setSubmittedProfiles((current) => current.filter((item) => item.id !== profile.id));
      setModal(null);
      notify(`${decision === 'APPROVED' ? 'Đã duyệt' : 'Đã từ chối'} hồ sơ ${profile.fullName}.`);
      refreshFromApi('manager');
    } catch (error) {
      if (error.status === 409) {
        setModal(null);
        retry();
      }
      notify(error.message);
    } finally {
      setReviewingId(null);
    }
  };

  const decideLegacy = async (c, status) => {
    if (status === 'REJECTED' && !window.confirm(`Từ chối hồ sơ Caregiver của ${c.fullName}?`)) return;
    setReviewingId(c.id);
    try {
      await decideCaregiver(c.id, status, c.fullName);
    } catch (err) {
      notify(err.message || 'Không thể cập nhật trạng thái hồ sơ.');
    } finally {
      setReviewingId(null);
    }
  };

  const handleDecision = (item, decision) => {
    if (item.submittedAt) {
      if (decision === 'APPROVED') return reviewSubmitted(item, 'APPROVED');
      setModal({
        title: `Từ chối hồ sơ ${item.fullName}`,
        content: <RejectionForm onSubmit={(reason) => reviewSubmitted(item, 'REJECTED', reason)} />,
      });
      return;
    }
    return decideLegacy(item, decision);
  };

  const showDetails = async (item) => {
    try {
      const profile = await managerRequest(`/caregiver-profiles/${item.id}`);
      const desiredJobs = Array.isArray(profile.desiredJobs)
        ? profile.desiredJobs.map((job) => desiredJobLabels[job]).filter(Boolean)
        : [];
      const docs = Array.isArray(profile.documents) ? profile.documents : [];
      const workArea = profile.preferredWorkArea || item.preferredWorkArea;
      const details = {
        title: profile.fullName,
        className: 'caregiver-details-modal',
        rows: [
          ['SĐT', profile.phone || item.phone || '—'],
          ['Giới thiệu', profile.personalBio || '—'],
          ['Kinh nghiệm', profile.experienceYears != null ? `${profile.experienceYears} năm kinh nghiệm` : '—'],
          ['Kỹ năng', Array.isArray(profile.skills) && profile.skills.length ? profile.skills.join(', ') : '—'],
          [
            'Công việc muốn nhận',
            desiredJobs.length
              ? desiredJobs.map((job) => <span className="caregiver-desired-job" key={job}>{job}</span>)
              : 'Chưa chọn',
          ],
          ['Khu vực muốn nhận việc', workArea || 'Chưa cung cấp'],
          ['Trạng thái tuyển dụng', (recruitmentMeta[profile.recruitmentStatus] || recruitmentMeta.PENDING).label],
        ],
        content: (
          <>
          {!workArea && profile.recruitmentStatus === 'PENDING' && (
            <p className="muted">Hồ sơ đã nộp thiếu khu vực. Từ chối hồ sơ kèm lý do nếu cần ứng viên bổ sung và nộp lại.</p>
          )}
          {docs.length > 0 ? (
          <div className="row tight wrap">
            {docs.map((type) => (
              <Button
                key={type}
                variant="outline"
                onClick={() => setModal({
                  title: documentLabels[type] || type,
                  className: 'caregiver-document-modal',
                  content: <DocumentPreview key={type} id={profile.id} type={type} onBack={() => setModal(details)} />,
                })}
              >
                {documentLabels[type] || type}
              </Button>
            ))}
          </div>
        ) : (
          <p className="muted">Ứng viên chưa tải lên giấy tờ xác minh.</p>
          )}
          </>
        ),
      };
      setModal(details);
    } catch {
      const st = recruitmentMeta[item.recruitmentStatus] || recruitmentMeta.PENDING;
      setModal({
        title: item.fullName,
        rows: [
          ['SĐT', item.phone || '—'],
          ['Khu vực muốn nhận việc', item.preferredWorkArea || 'Chưa có dữ liệu'],
          ['Tuyển dụng', st.label],
          ['Trạng thái tài khoản', item.accountStatus || '—'],
          ['Ngày tạo', formatDateTime(item.createdAt)],
        ],
      });
    }
  };

  const countByStatus = (status) => allCaregivers.filter((c) => c.recruitmentStatus === status).length;
  const submittedIds = new Set(submittedProfiles.map((p) => p.id));

  const sourceList = tab === 'SUBMITTED'
    ? submittedProfiles.map((profile) => ({
        ...profile,
        docsText: Array.isArray(profile.documents)
          ? profile.documents.map((type) => documentLabels[type] || type).join(', ')
          : '—',
        infoText: `${profile.experienceYears ?? 0} năm kinh nghiệm${profile.phone ? ` · ${profile.phone}` : ''}`,
      }))
    : allCaregivers
        .filter((c) => tab === 'all' || c.recruitmentStatus === tab)
        .map((c) => {
          const submittedMatch = submittedIds.has(c.id)
            ? submittedProfiles.find((p) => p.id === c.id)
            : null;
          return {
            ...c,
            ...(submittedMatch || {}),
            docsText: submittedMatch?.documents?.length
              ? submittedMatch.documents.map((type) => documentLabels[type] || type).join(', ')
              : `TK: ${c.accountStatus}`,
            infoText: `SĐT: ${c.phone} · Tạo: ${formatDateTime(c.createdAt)}`,
          };
        });

  const list = sourceList.filter((item) =>
    match(item.fullName, item.phone, item.infoText, item.docsText, item.preferredWorkArea, item.recruitmentStatus),
  );
  const pageCount = Math.max(1, Math.ceil(list.length / APPROVALS_PAGE_SIZE));
  const currentPage = Math.min(page, pageCount);
  const firstIndex = (currentPage - 1) * APPROVALS_PAGE_SIZE;
  const lastIndex = Math.min(firstIndex + APPROVALS_PAGE_SIZE, list.length);

  const changeTab = (value) => {
    setTab(value);
    setPage(1);
  };

  return (
    <>
      <PageHead
        title="Thao tác Phê duyệt hồ sơ Caregiver"
        sub="Kiểm tra hồ sơ ứng viên Caregiver, xem giấy tờ xác minh (PDF/Ảnh) và phê duyệt hoặc từ chối kèm lý do"
      >
        <Badge tone={submittedProfiles.length > 0 ? 'orange' : 'green'}>
          {submittedProfiles.length} hồ sơ đã nộp chờ duyệt
        </Badge>
        <Button variant="outline" onClick={retry} disabled={loadingPending}>
          Làm mới danh sách
        </Button>
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="how_to_reg" size={20} />Hàng đợi xét duyệt Caregiver</h2>
          <Tabs
            value={tab}
            onChange={changeTab}
            items={[
              ['SUBMITTED', `Hồ sơ đã nộp (${submittedProfiles.length})`],
              ['PENDING', `Chờ duyệt (${countByStatus('PENDING')})`],
              ['APPROVED', `Đã duyệt (${countByStatus('APPROVED')})`],
              ['REJECTED', `Từ chối (${countByStatus('REJECTED')})`],
              ['all', `Tất cả (${allCaregivers.length})`],
            ]}
          />
        </div>
        {tab === 'SUBMITTED' && loadingPending && (
          <p className="pad" role="status">Đang tải hồ sơ Caregiver…</p>
        )}
        {tab === 'SUBMITTED' && loadError && (
          <div className="pad" role="alert">
            {loadError} <Button variant="outline" onClick={retry}>Thử lại</Button>
          </div>
        )}
        <Table
          head={['Ứng viên Caregiver', 'Khu vực muốn nhận việc', 'Giấy tờ / Thông tin', 'Trạng thái', 'Thao tác']}
          empty={storeLoading || loadingPending ? 'Đang tải danh sách Caregiver...' : 'Không có hồ sơ Caregiver nào trong mục này.'}
        >
          {list.slice(firstIndex, lastIndex).map((item) => {
            const st = recruitmentMeta[item.recruitmentStatus] || recruitmentMeta.PENDING;
            return (
              <tr key={item.id}>
                <td className="col-name">
                  <b>{item.fullName}</b>
                  <small>{item.infoText}</small>
                </td>
                <td>{item.preferredWorkArea || 'Chưa cung cấp'}</td>
                <td className="col-docs">{item.docsText}</td>
                <td><Badge tone={st.tone}>{st.label}</Badge></td>
                <td>
                  <div className="row tight right">
                    <Button variant="outline" onClick={() => showDetails(item)}>Xem chi tiết</Button>
                    {item.recruitmentStatus !== 'APPROVED' && (
                      <Button
                        variant="primary"
                        disabled={reviewingId === item.id}
                        onClick={() => handleDecision(item, 'APPROVED')}
                      >
                        {reviewingId === item.id ? 'Đang lưu...' : 'Duyệt'}
                      </Button>
                    )}
                    {item.recruitmentStatus !== 'REJECTED' && (
                      <Button
                        variant="ghost"
                        disabled={reviewingId === item.id}
                        onClick={() => handleDecision(item, 'REJECTED')}
                      >
                        Từ chối
                      </Button>
                    )}
                  </div>
                </td>
              </tr>
            );
          })}
        </Table>
        {list.length > APPROVALS_PAGE_SIZE && (
          <nav className="approvals-pagination row between" aria-label="Phân trang hồ sơ">
            <small role="status">Hiển thị {firstIndex + 1}–{lastIndex} trong {list.length} hồ sơ</small>
            <div className="row tight">
              <Button variant="outline" disabled={currentPage === 1} onClick={() => setPage(currentPage - 1)}>Trước</Button>
              <small>Trang {currentPage} / {pageCount}</small>
              <Button variant="outline" disabled={currentPage === pageCount} onClick={() => setPage(currentPage + 1)}>Sau</Button>
            </div>
          </nav>
        )}
      </div>
    </>
  );
}

export function Assignments() {
  const { staffs, serviceRequests, elders, match } = useStore();
  const staffList = staffs.filter((s) => match(s.fullName, s.staffCode, s.phone, getStaffShift(s)));
  const reqList = serviceRequests.filter((r) => match(r.serviceName, r.elderName, r.caregiverName, r.status));

  return (
    <>
      <PageHead
        title="Phân công & Giám sát ca làm việc"
        sub="Theo dõi danh sách Staff theo ca trực Camera và lịch yêu cầu dịch vụ Caregiver thực tế từ CSDL"
      >
        <Badge>{serviceRequests.length} yêu cầu dịch vụ</Badge>
      </PageHead>
      <div className="assign-grid">
        <section className="card">
          <div className="card-head">
            <h2><Icon name="videocam" size={20} />Nhân sự Staff trực Camera ({staffList.length})</h2>
            <b className="primary-text">{elders.length} hộ quản lý</b>
          </div>
          {!staffList.length && <p className="foot-note">Chưa có tài khoản Staff nào trong hệ thống.</p>}
          {staffList.map((s) => {
            const online = isStaffOnline(s);
            const shiftKey = getStaffShift(s);
            return (
              <div className="slot" key={s.id}>
                <div className="row between">
                  <div>
                    <b>{s.fullName}{s.staffCode ? ` (${s.staffCode})` : ''}</b>
                    <small>{shiftText[shiftKey] || shiftKey} · SĐT: {s.phone}</small>
                  </div>
                  <Badge tone={online ? 'green' : s.accountStatus === 'ACTIVE' ? 'blue' : 'red'}>
                    {online ? 'Đang trực' : s.accountStatus === 'ACTIVE' ? 'Chờ ca' : 'Tạm khóa'}
                  </Badge>
                </div>
              </div>
            );
          })}
        </section>

        <section className="card">
          <div className="card-head">
            <h2><Icon name="auto_awesome" size={20} />Yêu cầu dịch vụ Caregiver ({reqList.length})</h2>
            <Badge>Đồng bộ CSDL</Badge>
          </div>
          {!reqList.length && <p className="foot-note">Chưa có yêu cầu dịch vụ Caregiver nào được ghi nhận.</p>}
          {reqList.map((r) => {
            const meta = serviceStatusMeta[r.status] || { label: r.status, tone: 'blue' };
            return (
              <div className="slot" key={r.id}>
                <div className="row between">
                  <div>
                    <b>{r.serviceName} · {r.elderName || 'Người cao tuổi'}</b>
                    <small>
                      Caregiver: {r.caregiverName || 'Chưa phân công'} · Gia đình: {r.familyMemberName || '—'} ·{' '}
                      {formatDateTime(r.requestedTime)}
                    </small>
                  </div>
                  <Badge tone={meta.tone}>{meta.label}</Badge>
                </div>
              </div>
            );
          })}
        </section>
      </div>
    </>
  );
}

export function Profiles() {
  const { elders, staffs, caregivers, match, setModal } = useStore();
  const [tab, setTab] = useState('all');

  const combined = [
    ...elders.map((e) => ({
      id: `elder-${e.id}`,
      group: 'Gia đình',
      tone: 'green',
      name: e.fullName,
      info: `Đại diện: ${e.familyMemberName || '—'} · ${e.familyMemberPhone || e.localEmergencyPhone || '—'}`,
      scope: `${e.cameraSerial || 'Chưa có Camera'}${e.smartwatchSerial ? ` · ${e.smartwatchSerial}` : ''}`,
      status: e.profileStatus || 'ACTIVE',
      statusTone: e.profileStatus === 'ACTIVE' ? 'green' : 'orange',
      rows: [
        ['Nhóm', 'Gia đình & Người cao tuổi'],
        ['Địa chỉ', e.homeAddress || '—'],
        ['Người thân', `${e.familyMemberName || '—'} (${e.familyMemberPhone || e.localEmergencyPhone || '—'})`],
        ['Camera', e.cameraSerial ? `${e.cameraSerial} · ${e.cameraRoom || 'Phòng sinh hoạt'}` : 'Chưa gắn'],
        ['Đồng hồ AI', e.smartwatchSerial || 'Chưa gắn'],
      ],
    })),
    ...staffs.map((s) => {
      const online = isStaffOnline(s);
      const shiftKey = getStaffShift(s);
      return {
        id: `staff-${s.id}`,
        group: 'Staff trực camera',
        tone: 'purple',
        name: s.staffCode ? `${s.fullName} (${s.staffCode})` : s.fullName,
        info: `SĐT: ${s.phone}${s.clusterName ? ` · ${s.clusterName}` : ''}`,
        scope: shiftText[shiftKey] || shiftKey,
        status: s.accountStatus === 'LOCKED' ? 'Đã khóa' : online ? 'Đang trực' : 'Nghỉ ca',
        statusTone: s.accountStatus === 'LOCKED' ? 'red' : online ? 'green' : 'blue',
        rows: [
          ['Nhóm', 'Staff trực camera'],
          ['Mã nhân viên', s.staffCode || '—'],
          ['SĐT', s.phone],
          ['Ca trực mặc định', shiftText[shiftKey] || shiftKey],
          ['Trạng thái tài khoản', s.accountStatus],
        ],
      };
    }),
    ...caregivers.map((c) => ({
      id: `cg-${c.id}`,
      group: 'Caregiver',
      tone: 'teal',
      name: c.fullName,
      info: `SĐT: ${c.phone}`,
      scope: `Tuyển dụng: ${(recruitmentMeta[c.recruitmentStatus] || {}).label || c.recruitmentStatus}`,
      status: c.accountStatus,
      statusTone: c.accountStatus === 'ACTIVE' ? 'green' : 'red',
      rows: [
        ['Nhóm', 'Caregiver'],
        ['SĐT', c.phone],
        ['Khu vực muốn nhận việc', c.preferredWorkArea || 'Chưa cung cấp'],
        ['Trạng thái tuyển dụng', c.recruitmentStatus],
        ['Trạng thái tài khoản', c.accountStatus],
      ],
    })),
  ];

  const list = combined.filter(
    (p) => (tab === 'all' || p.group === tab) && match(p.name, p.info, p.scope, p.group),
  );

  return (
    <>
      <PageHead
        title="Hồ sơ chung hệ thống"
        sub="Danh sách thực tế các hộ Gia đình, Staff trực camera và Caregiver từ backend MySQL"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${combined.length})`],
            ['Gia đình', `Gia đình (${elders.length})`],
            ['Staff trực camera', `Staff (${staffs.length})`],
            ['Caregiver', `Caregiver (${caregivers.length})`],
          ]}
        />
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="folder_shared" size={20} />Danh sách hồ sơ đang quản lý</h2>
          <small className="strong">Hiển thị {list.length} hồ sơ</small>
        </div>
        <Table head={['Họ tên / Gia đình', 'Nhóm hồ sơ', 'Phạm vi / Thiết bị', 'Trạng thái', 'Thao tác']}>
          {list.map((p) => (
            <tr key={p.id}>
              <td><b>{p.name}</b><small>{p.info}</small></td>
              <td><Badge tone={p.tone}>{p.group}</Badge></td>
              <td>{p.scope}</td>
              <td><Badge tone={p.statusTone}>{p.status}</Badge></td>
              <td className="right">
                <Button variant="outline" onClick={() => setModal({ title: p.name, rows: p.rows })}>
                  Xem chi tiết
                </Button>
              </td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}

export function CaregiverFeedback() {
  const { feedbacks, acknowledgeFb, match, notify } = useStore();
  const [tab, setTab] = useState('all');
  const [busyId, setBusyId] = useState(null);

  const pendingCount = feedbacks.filter((f) => f.status === 'NEW').length;
  const doneCount = feedbacks.length - pendingCount;

  const list = feedbacks.filter((f) => {
    const isDone = f.status !== 'NEW';
    const tabOk = tab === 'all' || (tab === 'done' ? isDone : !isDone);
    return tabOk && match(f.content, f.senderType, f.status);
  });

  const handleAck = async (id) => {
    setBusyId(id);
    try {
      await acknowledgeFb(id);
    } catch (err) {
      notify(err.message || 'Không thể ghi nhận phản hồi.');
    } finally {
      setBusyId(null);
    }
  };

  return (
    <>
      <PageHead
        title="Tiếp nhận & Xử lý Feedback Caregiver"
        sub="Theo dõi phản hồi về dịch vụ Caregiver trong bảng feedbacks và xác nhận đã ghi nhận"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${feedbacks.length})`],
            ['wait', `Chờ ghi nhận (${pendingCount})`],
            ['done', `Đã ghi nhận (${doneCount})`],
          ]}
        />
      </PageHead>
      {!list.length && <div className="card empty">Không có phản hồi Caregiver nào trong mục này.</div>}
      <div className="grid-2">
        {list.map((f) => {
          const isDone = f.status !== 'NEW';
          return (
            <article className="card feedback" key={f.id}>
              <div className="row between">
                <b>Feedback · {f.category}</b>
                <Badge tone={isDone ? 'green' : 'orange'}>{isDone ? 'Đã ghi nhận' : 'Chờ ghi nhận'}</Badge>
              </div>
              <p>"{f.content}"</p>
              <small>Người gửi: {f.senderType} · {formatDateTime(f.createdAt)}</small>
              <div className="card-actions">
                {isDone ? (
                  <b className="ok-text saved">Trạng thái: {f.status}</b>
                ) : (
                  <Button variant="primary" disabled={busyId === f.id} onClick={() => handleAck(f.id)}>
                    {busyId === f.id ? 'Đang lưu...' : 'Ghi nhận phản hồi'}
                  </Button>
                )}
              </div>
            </article>
          );
        })}
      </div>
    </>
  );
}
