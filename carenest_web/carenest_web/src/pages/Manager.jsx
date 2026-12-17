import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, GoogleMapLink, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import { apiRequest, getAuthToken } from '../services/apiClient.js';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';
import { managerRequest } from '../managerApi.js';
import Thresholds from './Thresholds.jsx';

const VIETNAMESE_NAME_REGEX = /^[\p{L}]+(?:\s+[\p{L}]+)*$/u;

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
  const pendingCaregiversCount = caregivers.filter((c) => c.recruitmentStatus === 'PENDING').length;
  const approvedCaregivers = caregivers.filter((c) => c.recruitmentStatus === 'APPROVED').length;
  const onlineStaffs = staffs.filter((s) => isStaffOnline(s) && s.accountStatus === 'ACTIVE').length;
  const activeShifts = shifts.filter((s) => s.status === 'ACTIVE').length;
  const assignedReq = serviceRequests.filter((r) => r.status === 'ASSIGNED').length;
  const activeElders = elders.filter((e) => !e.profileStatus || e.profileStatus === 'ACTIVE').length;
  const newFb = feedbacks.filter((f) => f.status === 'NEW').length;

  return (
    <Overview
      tag="Tổng quan điều hành Manager"
      tagTone="teal"
      title="Quản lý Hồ sơ Người cao tuổi, Staff & Điều phối dịch vụ"
      text="Manager quản lý & chỉnh sửa hồ sơ Người cao tuổi (chỉ dùng Smartwatch), danh bạ liên hệ khẩn cấp, điều phối Monitoring Staff & lịch ca trực Camera AI, cấu hình thiết bị/ngưỡng sinh hiệu và xét duyệt Người chăm sóc trực tiếp từ MySQL."
      side={['Trạng thái CSDL', `${elders.length} hồ sơ Người cao tuổi`, `${onlineStaffs}/${staffs.length} Staff đang trực · ${shifts.length} ca`, 'ok-text']}
      stats={[
        ['Hồ sơ Người cao tuổi', elders.length, `${activeElders} đang theo dõi · liên kết Người giám hộ`, 'elderly', 'teal', '', 'ok-text'],
        ['Monitoring Staff', staffs.length, `${onlineStaffs} đang trực Online`, 'badge', 'blue', '', 'ok-text'],
        ['Ca trực Giám sát', `${activeShifts} / ${shifts.length}`, 'Lịch trực Sáng · Chiều · Đêm', 'calendar_month', 'purple', '', 'ok-text'],
        ['Người chăm sóc chờ duyệt', pendingCaregiversCount, `${newFb} Feedback mới`, 'pending_actions', 'orange', pendingCaregiversCount > 0 ? 'warn-text' : 'ok-text'],
      ]}
      panels={[
        {
          title: 'Quản lý hồ sơ người dùng',
          icon: 'elderly',
          badge: `${elders.length} hồ sơ`,
          tone: 'teal',
          to: '/manager/elders',
          link: 'Quản lý hồ sơ người dùng',
          rows: [
            ['Tổng hồ sơ đang theo dõi', `${elders.length} Người cao tuổi`],
            ['Hồ sơ đang hoạt động', `${activeElders} hồ sơ`, 'ok-text'],
            ['Hồ sơ tạm ngưng / lưu trữ', `${elders.length - activeElders} hồ sơ`],
          ],
        },
        {
          title: 'Quản lý Staff & Ca trực',
          icon: 'badge',
          badge: `${onlineStaffs} online`,
          tone: 'purple',
          to: '/manager/staffs',
          link: 'Đi tới Quản lý Staff',
          rows: [
            ['Tổng Monitoring Staff', `${staffs.length} nhân sự`],
            ['Đang trực Online', `${onlineStaffs} nhân sự`, 'ok-text'],
            ['Lịch ca hôm nay', `${shifts.length} ca (${activeShifts} đang trực)`, 'ok-text'],
          ],
        },
        {
          title: 'Phê duyệt & Dịch vụ ngoài',
          icon: 'how_to_reg',
          badge: `${pendingCaregiversCount} chờ`,
          tone: pendingCaregiversCount > 0 ? 'orange' : 'green',
          to: '/manager/approvals',
          link: 'Đi tới màn hình Phê duyệt',
          rows: [
            ['Người chăm sóc chờ duyệt / đã duyệt', `${pendingCaregiversCount} chờ · ${approvedCaregivers} duyệt`],
            ['Yêu cầu dịch vụ đang gán', `${assignedReq} / ${serviceRequests.length} ca`],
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
  const { staffs, elders, match } = useStore();
  const staffList = staffs.filter((s) => match(s.fullName, s.staffCode, s.phone, getStaffShift(s)));

  return (
    <>
      <PageHead
        title="Phân công & Giám sát ca làm việc"
        sub="Theo dõi nhân sự theo ca trực camera"
      />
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
    </>
  );
}

const ELDER_PHONE_REGEX = /^0\d{9}$/;

const profileStatusMeta = {
  ACTIVE: { label: 'Đang theo dõi', tone: 'green' },
  PENDING_VERIFY: { label: 'Chờ xác minh', tone: 'orange' },
  INACTIVE: { label: 'Tạm ngưng', tone: 'red' },
};

const genderMeta = {
  MALE: 'Nam (Ông)',
  FEMALE: 'Nữ (Bà)',
  OTHER: 'Khác',
};

function calcAge(dobStr) {
  if (!dobStr) return null;
  const d = new Date(dobStr);
  if (Number.isNaN(d.getTime())) return null;
  return Math.max(0, new Date().getFullYear() - d.getFullYear());
}

function formatHonorificPreview(rawName, gender) {
  const trimmed = String(rawName || '').trim();
  if (!trimmed) return '';
  const stripped = trimmed.replace(/^(ông|bà|bác)\s+/i, '').trim() || trimmed;
  if (gender === 'MALE') return `Ông ${stripped}`;
  if (gender === 'FEMALE') return `Bà ${stripped}`;
  return stripped;
}

function buildInitialContacts(elder) {
  if (Array.isArray(elder?.emergencyContacts) && elder.emergencyContacts.length > 0) {
    return elder.emergencyContacts.map((c, idx) => ({
      name: c.name || '',
      relationship: c.relationship || '',
      phone: c.phone || '',
      isPrimary: idx === 0 ? true : Boolean(c.isPrimary),
      note: c.note || '',
    }));
  }
  if (elder?.familyMemberName || elder?.localEmergencyPhone) {
    return [
      {
        name: elder.familyMemberName || elder.guardianName || 'Liên hệ khẩn cấp chính',
        relationship: elder.relationshipWithFamily || (elder.selfRegistered ? 'Y tế / Hỗ trợ khẩn cấp' : 'Người giám hộ'),
        phone: elder.localEmergencyPhone || elder.familyMemberPhone || elder.phone || '',
        isPrimary: true,
        note: '',
      },
    ];
  }
  return [
    {
      name: '',
      relationship: 'Người thân / Trạm y tế',
      phone: '',
      isPrimary: true,
      note: '',
    },
  ];
}

function EmergencyContactsEditor({ contacts, onChange }) {
  const updateAt = (index, field, value) => {
    onChange(
      contacts.map((c, idx) => {
        if (field === 'isPrimary') {
          return { ...c, isPrimary: idx === index };
        }
        return idx === index ? { ...c, [field]: value } : c;
      })
    );
  };

  const addContact = () => {
    onChange([
      ...contacts,
      {
        name: '',
        relationship: 'Hàng xóm / Y tế địa phương',
        phone: '',
        isPrimary: contacts.length === 0,
        note: '',
      },
    ]);
  };

  const removeContact = (index) => {
    const next = contacts.filter((_, idx) => idx !== index);
    if (next.length > 0 && !next.some((c) => c.isPrimary)) {
      next[0] = { ...next[0], isPrimary: true };
    }
    onChange(next);
  };

  return (
    <div className="stack" style={{ gap: 10 }}>
      {contacts.map((c, idx) => (
        <div key={idx} className={`contact-card ${c.isPrimary ? 'primary' : ''}`}>
          <div className="row between wrap">
            <label className="check" style={{ flexDirection: 'row' }}>
              <input
                type="radio"
                name="primaryEmergencyContact"
                checked={Boolean(c.isPrimary)}
                onChange={() => updateAt(idx, 'isPrimary', true)}
              />
              <span>
                {c.isPrimary ? 'Liên hệ ưu tiên gọi đầu tiên (đồng bộ SĐT Khẩn cấp chính)' : `Liên hệ dự phòng #${idx + 1}`}
              </span>
            </label>
            {contacts.length > 1 && (
              <button type="button" className="link danger-text" onClick={() => removeContact(idx)}>
                Xóa liên hệ
              </button>
            )}
          </div>
          <div className="grid-3">
            <label>
              Họ tên / Đơn vị liên hệ *
              <input
                required
                placeholder="VD: Nguyễn Quốc Hùng / Trạm Y tế"
                value={c.name}
                onChange={(e) => updateAt(idx, 'name', e.target.value)}
              />
            </label>
            <label>
              Mối quan hệ / Vai trò
              <input
                placeholder="VD: Con trai / Hàng xóm / Bác sĩ"
                value={c.relationship}
                onChange={(e) => updateAt(idx, 'relationship', e.target.value)}
              />
            </label>
            <label>
              Số điện thoại khẩn cấp *
              <input
                required
                placeholder="VD: 0912345678 hoặc 115"
                value={c.phone}
                onChange={(e) => updateAt(idx, 'phone', e.target.value)}
              />
            </label>
          </div>
          <label>
            Ghi chú điều phối khẩn cấp
            <input
              placeholder="VD: Gọi đầu tiên khi Camera AI phát hiện té ngã hoặc không phản hồi..."
              value={c.note}
              onChange={(e) => updateAt(idx, 'note', e.target.value)}
            />
          </label>
        </div>
      ))}
      <div>
        <Button variant="outline" icon="add_call" className="lg" onClick={addContact}>
          Thêm liên hệ khẩn cấp dự phòng
        </Button>
      </div>
    </div>
  );
}

function QuickEmergencyModal({ elder, staffs, onSave }) {
  const [contacts, setContacts] = useState(() => buildInitialContacts(elder));
  const [assignedStaffId, setAssignedStaffId] = useState(elder.assignedStaffId || '');
  const [profileStatus, setProfileStatus] = useState(elder.profileStatus || 'ACTIVE');
  const [accountStatus, setAccountStatus] = useState(elder.accountStatus || 'ACTIVE');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    const valid = contacts
      .map((c) => ({
        name: c.name.trim(),
        relationship: c.relationship.trim(),
        phone: c.phone.replace(/\s+/g, '').trim(),
        isPrimary: Boolean(c.isPrimary),
        note: c.note.trim() || null,
      }))
      .filter((c) => c.name && c.phone);

    if (valid.length === 0) {
      return setError('Vui lòng nhập ít nhất 1 người liên hệ khẩn cấp có đủ Họ tên và Số điện thoại.');
    }

    const primary = valid.find((c) => c.isPrimary) || valid[0];
    setBusy(true);
    try {
      await onSave(elder.id, {
        localEmergencyPhone: primary.phone,
        assignedStaffId,
        profileStatus,
        accountStatus,
        emergencyContacts: valid,
      });
    } catch (err) {
      setError(err?.message || 'Không thể lưu danh bạ liên hệ khẩn cấp.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      {error && <div className="alert-banner danger" role="alert"><Icon name="error" size={18} />{error}</div>}
      <div className="info-box row between wrap">
        <span>
          Hồ sơ: <b>{elder.fullName}</b> · Địa chỉ cấp cứu: <b>{elder.homeAddress || 'Chưa cập nhật'}</b>
        </span>
        {elder.homeAddress && <GoogleMapLink address={elder.homeAddress} label="Google Map" />}
      </div>
      <EmergencyContactsEditor contacts={contacts} onChange={setContacts} />
      <div className="section-divider">Phân công trực Camera & Trạng thái tài khoản</div>
      <div className="grid-3">
        <label>
          Staff trực Camera phụ trách
          <select value={assignedStaffId} onChange={(e) => setAssignedStaffId(e.target.value)}>
            <option value="">— Chưa gán cố định —</option>
            {staffs.map((s) => (
              <option key={s.id} value={s.id}>
                {s.fullName} ({s.staffCode})
              </option>
            ))}
          </select>
        </label>
        <label>
          Trạng thái hồ sơ theo dõi
          <select value={profileStatus} onChange={(e) => setProfileStatus(e.target.value)}>
            <option value="ACTIVE">Đang theo dõi (ACTIVE)</option>
            <option value="PENDING_VERIFY">Chờ xác minh</option>
            <option value="INACTIVE">Tạm ngưng theo dõi</option>
          </select>
        </label>
        <label>
          Trạng thái tài khoản đăng nhập
          <select value={accountStatus} onChange={(e) => setAccountStatus(e.target.value)}>
            <option value="ACTIVE">Hoạt động (ACTIVE)</option>
            <option value="LOCKED">Tạm khóa (LOCKED)</option>
          </select>
        </label>
      </div>
      <Button type="submit" variant="primary" icon="save" className="block big" disabled={busy}>
        {busy ? 'Đang lưu...' : 'Lưu Liên hệ khẩn cấp & Trạng thái'}
      </Button>
    </form>
  );
}

function ElderProfileModal({ existing, elders, staffs, onSave, onAddGuardian, onRemoveGuardian }) {
  const isEditing = Boolean(existing);
  const familyOptions = useMemo(() => {
    const map = new Map();
    (elders || []).forEach((e) => {
      if (Array.isArray(e.guardians) && e.guardians.length > 0) {
        e.guardians.forEach((g) => {
          if (g.id && g.fullName) {
            map.set(g.id, {
              id: g.id,
              name: g.fullName,
              phone: g.phone || '',
            });
          }
        });
      } else if (e.familyMemberId && e.familyMemberName) {
        map.set(e.familyMemberId, {
          id: e.familyMemberId,
          name: e.familyMemberName,
          phone: e.familyMemberPhone || '',
        });
      }
    });
    return Array.from(map.values());
  }, [elders]);

  const [fullName, setFullName] = useState(existing?.fullName || '');
  const [dateOfBirth, setDateOfBirth] = useState(existing?.dateOfBirth || '1950-05-15');
  const [gender, setGender] = useState(existing?.gender || 'FEMALE');
  const [familyMemberId, setFamilyMemberId] = useState(
    existing?.familyMemberId || familyOptions[0]?.id || ''
  );
  const [relationshipWithFamily, setRelationshipWithFamily] = useState(
    existing?.relationshipWithFamily || 'Bố/Mẹ ruột'
  );
  const [coGuardianPhonesText, setCoGuardianPhonesText] = useState('');
  const [linkedGuardians, setLinkedGuardians] = useState(() =>
    Array.isArray(existing?.guardians) && existing.guardians.length > 0
      ? existing.guardians
      : existing?.familyMemberId
        ? [{
            id: existing.familyMemberId,
            fullName: existing.familyMemberName,
            phone: existing.familyMemberPhone,
            relationship: existing.relationshipWithFamily || 'Người giám hộ',
            isPrimary: true,
          }]
        : []
  );
  const [newGuardianPhone, setNewGuardianPhone] = useState('');
  const [newGuardianRel, setNewGuardianRel] = useState('Người giám hộ');
  const [guardianBusy, setGuardianBusy] = useState(false);
  const [profileStatus, setProfileStatus] = useState(existing?.profileStatus || 'ACTIVE');
  const [assignedStaffId, setAssignedStaffId] = useState(existing?.assignedStaffId || '');
  const [homeAddress, setHomeAddress] = useState(existing?.homeAddress || '');
  const [medicalHistoryNotes, setMedicalHistoryNotes] = useState(existing?.medicalHistoryNotes || '');
  const [contacts, setContacts] = useState(() => buildInitialContacts(existing));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const previewName = formatHonorificPreview(fullName, gender);

  const handleLinkGuardian = async () => {
    if (!existing?.id || !onAddGuardian) return;
    setError('');
    const cleanPhone = newGuardianPhone.replace(/\s+/g, '').trim();
    if (!ELDER_PHONE_REGEX.test(cleanPhone)) {
      return setError('Số điện thoại Người giám hộ liên kết phải gồm 10 chữ số bắt đầu bằng 0.');
    }
    setGuardianBusy(true);
    try {
      const updated = await onAddGuardian(existing.id, {
        phone: cleanPhone,
        relationship: newGuardianRel.trim() || 'Người giám hộ',
      });
      if (Array.isArray(updated?.guardians)) {
        setLinkedGuardians(updated.guardians);
      }
      setNewGuardianPhone('');
    } catch (err) {
      setError(err?.message || 'Không thể liên kết Người giám hộ.');
    } finally {
      setGuardianBusy(false);
    }
  };

  const handleUnlinkGuardian = async (guardianId) => {
    if (!existing?.id || !onRemoveGuardian) return;
    setError('');
    setGuardianBusy(true);
    try {
      const updated = await onRemoveGuardian(existing.id, guardianId);
      if (Array.isArray(updated?.guardians)) {
        setLinkedGuardians(updated.guardians);
      }
    } catch (err) {
      setError(err?.message || 'Không thể gỡ Người giám hộ.');
    } finally {
      setGuardianBusy(false);
    }
  };

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    const cleanName = fullName.trim().replace(/\s+/g, ' ');
    const cleanAddr = homeAddress.trim();

    if (!cleanName) return setError('Vui lòng nhập họ và tên Người cao tuổi.');
    if (cleanName.length < 2 || !VIETNAMESE_NAME_REGEX.test(cleanName)) {
      return setError('Họ và tên Người cao tuổi chỉ được chứa chữ cái tiếng Việt và khoảng trắng.');
    }
    if (!dateOfBirth) return setError('Vui lòng chọn ngày sinh.');
    if (!cleanAddr) return setError('Vui lòng nhập địa chỉ nơi ở của Người cao tuổi.');
    if (!familyMemberId) {
      return setError('Vui lòng chọn tài khoản Người giám hộ chính quản lý Người cao tuổi.');
    }

    const coGuardianPhones = coGuardianPhonesText
      .split(/[,;\s]+/)
      .map((s) => s.trim())
      .filter(Boolean);
    const invalidCoPhone = coGuardianPhones.find((p) => !ELDER_PHONE_REGEX.test(p));
    if (invalidCoPhone) {
      return setError(`SĐT Người giám hộ liên kết thêm không hợp lệ (${invalidCoPhone}). Phải gồm 10 số bắt đầu bằng 0.`);
    }

    const validContacts = contacts
      .map((c) => ({
        name: c.name.trim(),
        relationship: c.relationship.trim(),
        phone: c.phone.replace(/\s+/g, '').trim(),
        isPrimary: Boolean(c.isPrimary),
        note: c.note.trim() || null,
      }))
      .filter((c) => c.name && c.phone);

    if (validContacts.length === 0) {
      return setError('Vui lòng nhập ít nhất 1 Liên hệ khẩn cấp (Họ tên và Số điện thoại).');
    }
    const primary = validContacts.find((c) => c.isPrimary) || validContacts[0];

    const payload = {
      fullName: previewName,
      dateOfBirth,
      gender,
      relationshipWithFamily: relationshipWithFamily.trim() || 'Người giám hộ',
      homeAddress: cleanAddr,
      medicalHistoryNotes: medicalHistoryNotes.trim() || null,
      localEmergencyPhone: primary.phone,
      profileStatus,
      assignedStaffId: assignedStaffId || '',
      familyMemberId,
      coGuardianPhones,
      emergencyContacts: validContacts,
    };

    setBusy(true);
    try {
      await onSave(isEditing ? existing.id : null, payload);
    } catch (err) {
      setError(err?.message || 'Không thể lưu hồ sơ Người cao tuổi.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      {error && <div className="alert-banner danger" role="alert"><Icon name="error" size={18} />{error}</div>}

      <div className="section-divider">1. Thông tin Hồ sơ Người cao tuổi (tự động chuẩn hóa Ông / Bà)</div>
      <div className="grid-3">
        <label>
          Họ và tên Người cao tuổi *
          <input
            required
            maxLength={120}
            placeholder={gender === 'MALE' ? 'VD: Ông Nguyễn Văn An' : 'VD: Bà Trần Thị Hoa'}
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
          />
          {previewName && <small className="ok-text">Tên chuẩn lưu CSDL: {previewName}</small>}
        </label>
        <label>
          Ngày sinh *
          <input
            type="date"
            required
            value={dateOfBirth}
            onChange={(e) => setDateOfBirth(e.target.value)}
          />
        </label>
        <label>
          Giới tính *
          <select value={gender} onChange={(e) => setGender(e.target.value)}>
            <option value="FEMALE">Nữ (Tự thêm &quot;Bà&quot;)</option>
            <option value="MALE">Nam (Tự thêm &quot;Ông&quot;)</option>
          </select>
        </label>
      </div>

      <div className="grid-2">
        <label>
          Địa chỉ nhà & lắp thiết bị AI *
          <div className="addr-input-row">
            <input
              required
              placeholder="VD: Số 420 đường Trường Chinh"
              value={homeAddress}
              onChange={(e) => setHomeAddress(e.target.value)}
            />
            <GoogleMapLink address={homeAddress} label="Map" className="input-side" />
          </div>
        </label>
        <label>
          Tiền sử bệnh lý & Lưu ý cấp cứu
          <input
            placeholder="VD: Tăng huyết áp, nguy cơ đột quỵ, dị ứng thuốc..."
            value={medicalHistoryNotes}
            onChange={(e) => setMedicalHistoryNotes(e.target.value)}
          />
        </label>
      </div>

      <div className="section-divider">2. Liên kết Tài khoản Người giám hộ (Quan hệ N-N · Người cao tuổi dùng Smartwatch)</div>
      <div className="grid-3">
        <label>
          Người giám hộ chính liên kết *
          <select value={familyMemberId} onChange={(e) => setFamilyMemberId(e.target.value)}>
            <option value="">— Chọn tài khoản Người giám hộ —</option>
            {familyOptions.map((f) => (
              <option key={f.id} value={f.id}>
                {f.name} ({f.phone})
              </option>
            ))}
          </select>
        </label>
        <label>
          Mối quan hệ với Người cao tuổi
          <input
            placeholder="VD: Bố ruột / Mẹ ruột / Người giám hộ"
            value={relationshipWithFamily}
            onChange={(e) => setRelationshipWithFamily(e.target.value)}
          />
        </label>
        <label>
          Thêm SĐT Người giám hộ liên kết cùng (tuỳ chọn)
          <input
            placeholder="VD: 0909888777 (nhiều SĐT cách dấu phẩy)"
            value={coGuardianPhonesText}
            onChange={(e) => setCoGuardianPhonesText(e.target.value)}
          />
        </label>
      </div>

      {isEditing && (
        <div className="card inset" style={{ padding: 12, marginBottom: 12 }}>
          <b style={{ display: 'block', marginBottom: 8 }}>
            Danh sách Người giám hộ đang liên kết ({linkedGuardians.length})
          </b>
          <div className="row wrap tight" style={{ marginBottom: 10 }}>
            {linkedGuardians.map((g) => (
              <span key={g.id} className="mini-chip" style={{ display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                <span>
                  {g.fullName} · {g.phone} ({g.relationship || 'Người giám hộ'})
                  {g.isPrimary ? ' · Chính' : ''}
                </span>
                {linkedGuardians.length > 1 && (
                  <button
                    type="button"
                    disabled={guardianBusy}
                    onClick={() => handleUnlinkGuardian(g.id)}
                    style={{ border: 'none', background: 'transparent', cursor: 'pointer', color: '#dc2626', fontWeight: 700 }}
                    title="Gỡ liên kết Người giám hộ"
                  >
                    ×
                  </button>
                )}
              </span>
            ))}
          </div>
          <div className="grid-3" style={{ alignItems: 'end' }}>
            <label>
              SĐT Người giám hộ cần liên kết thêm
              <input
                placeholder="0xxxxxxxxx"
                value={newGuardianPhone}
                onChange={(e) => setNewGuardianPhone(e.target.value)}
              />
            </label>
            <label>
              Mối quan hệ
              <input
                placeholder="Con trai / Con gái / Người giám hộ"
                value={newGuardianRel}
                onChange={(e) => setNewGuardianRel(e.target.value)}
              />
            </label>
            <Button type="button" variant="outline" icon="person_add" disabled={guardianBusy} onClick={handleLinkGuardian}>
              {guardianBusy ? 'Đang liên kết...' : 'Liên kết Người giám hộ'}
            </Button>
          </div>
        </div>
      )}

      <div className="grid-2">
        <label>
          Staff trực Camera AI phụ trách
          <select value={assignedStaffId} onChange={(e) => setAssignedStaffId(e.target.value)}>
            <option value="">— Chưa gán cố định —</option>
            {staffs.map((s) => (
              <option key={s.id} value={s.id}>
                {s.fullName} ({s.staffCode})
              </option>
            ))}
          </select>
        </label>
        <label>
          Trạng thái hồ sơ theo dõi y tế
          <select value={profileStatus} onChange={(e) => setProfileStatus(e.target.value)}>
            <option value="ACTIVE">Đang theo dõi (ACTIVE)</option>
            <option value="PENDING_VERIFY">Chờ xác minh (PENDING_VERIFY)</option>
            <option value="INACTIVE">Tạm ngưng theo dõi (INACTIVE)</option>
          </select>
        </label>
      </div>

      <div className="section-divider">3. Danh bạ Liên hệ khẩn cấp (Emergency Contacts - gọi khi SOS / Té ngã)</div>
      <EmergencyContactsEditor contacts={contacts} onChange={setContacts} />

      <Button type="submit" variant="primary" icon="save" className="block big" disabled={busy}>
        {busy ? 'Đang lưu lên MySQL...' : isEditing ? 'Lưu cập nhật Hồ sơ, Tài khoản & Liên hệ khẩn cấp' : 'Tạo mới Hồ sơ Người cao tuổi'}
      </Button>
    </form>
  );
}

function ElderMedicalRecordsModal({ elder, onClose }) {
  const [records, setRecords] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [downloadingId, setDownloadingId] = useState('');

  useEffect(() => {
    let cancelled = false;
    apiRequest(`/elders/${elder.id}/medical-records`)
      .then((list) => {
        if (!cancelled) setRecords(Array.isArray(list) ? list : []);
      })
      .catch((err) => {
        if (!cancelled) setError(err?.message || 'Không thể tải tệp bệnh lý.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [elder.id]);

  const downloadBlob = async (urlPath, fileName, busyKey) => {
    setDownloadingId(busyKey);
    try {
      const token = getAuthToken();
      const res = await fetch(urlPath, {
        headers: token ? { Authorization: `Bearer ${token}` } : {},
      });
      if (!res.ok) {
        throw new Error(`HTTP ${res.status}`);
      }
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = fileName;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err?.message || 'Không thể tải tệp.');
    } finally {
      setDownloadingId('');
    }
  };

  return (
    <div className="stack">
      <div className="info-box">
        <div className="row between"><span>Người cao tuổi</span><b>{elder.fullName}</b></div>
        <div className="row between"><span>Tiền sử bệnh</span><b>{elder.medicalHistoryNotes || 'Chưa ghi nhận'}</b></div>
      </div>
      {loading && <div className="note-box">Đang tải danh sách tệp bệnh lý...</div>}
      {error && <div className="note-box danger">{error}</div>}
      {!loading && !error && records.length === 0 && (
        <div className="note-box">Chưa có tệp bệnh lý nào được tải lên.</div>
      )}
      {!loading && !error && records.map((r) => (
        <div key={r.id} className="card" style={{ padding: 14 }}>
          <div className="row between wrap" style={{ gap: 10 }}>
            <div style={{ flex: 1, minWidth: 220 }}>
              <b>{r.originalFileName || r.fileName || r.title}</b>
              <small style={{ display: 'block' }}>
                {r.contentType || 'application/pdf'} · Người tải: {r.uploadedByName || 'Thành viên gia đình'} · {r.uploadedAt || r.createdAt || ''}
              </small>
              <div className="row tight wrap" style={{ marginTop: 6, gap: 6 }}>
                <Badge tone="teal">SpO2: {r.extractedSpo2 != null ? `${r.extractedSpo2}%` : 'Chưa ghi nhận'}</Badge>
                <Badge tone="teal">Nhịp tim: {r.extractedHeartRate != null ? `${r.extractedHeartRate} l/p` : 'Chưa ghi nhận'}</Badge>
                <Badge tone="teal">Mạch: {r.extractedPulse != null ? `${r.extractedPulse} l/p` : 'Chưa ghi nhận'}</Badge>
              </div>
              {r.extractedInfoSummary && (
                <small style={{ display: 'block', marginTop: 6 }}>{r.extractedInfoSummary}</small>
              )}
              {r.storageObjectKey && (
                <small style={{ display: 'block', opacity: 0.75, marginTop: 4 }}>{r.storageObjectKey}</small>
              )}
            </div>
            <div className="row tight wrap" style={{ gap: 6 }}>
              {r.sheetObjectKey && (
                <Button
                  variant="outline"
                  icon="download"
                  disabled={downloadingId === `${r.id}-sheet`}
                  onClick={() =>
                    downloadBlob(
                      `/api/v1/elders/${elder.id}/medical-records/${r.id}/sheet`,
                      `chi-so-benh-an-${r.id}.xlsx`,
                      `${r.id}-sheet`,
                    )
                  }
                >
                  {downloadingId === `${r.id}-sheet` ? 'Đang tải...' : 'Sheet (.xlsx)'}
                </Button>
              )}
              <Button
                variant="primary"
                icon="download"
                disabled={downloadingId === r.id}
                onClick={() =>
                  downloadBlob(
                    `/api/v1/elders/${elder.id}/medical-records/${r.id}/file`,
                    r.originalFileName || r.fileName || 'medical-record.pdf',
                    r.id,
                  )
                }
              >
                {downloadingId === r.id ? 'Đang tải...' : 'Tải file gốc'}
              </Button>
            </div>
          </div>
        </div>
      ))}
      <div className="row right">
        <Button variant="ghost" onClick={onClose}>Đóng</Button>
      </div>
    </div>
  );
}

export function ElderlyManagement() {
  const {
    elders,
    staffs,
    createElderProfile,
    updateElderProfile,
    patchElderManagement,
    addElderGuardian,
    removeElderGuardian,
    loading,
    match,
    setModal,
    setSelectedElderId,
  } = useStore();
  const [tab, setTab] = useState('all');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(6);

  const activeCount = elders.filter((e) => !e.profileStatus || e.profileStatus === 'ACTIVE').length;
  const inactiveCount = elders.length - activeCount;

  const list = elders.filter((e) => {
    const isInactive = e.profileStatus && e.profileStatus !== 'ACTIVE';
    const tabOk =
      tab === 'all'
        ? true
        : tab === 'ACTIVE'
          ? !isInactive
          : isInactive;
    const contactBlob = (e.emergencyContacts || [])
      .map((c) => `${c.name} ${c.relationship} ${c.phone}`)
      .join(' ');
    const guardianBlob = (e.guardians || [])
      .map((g) => `${g.fullName} ${g.phone} ${g.relationship}`)
      .join(' ');
    return (
      tabOk &&
      match(
        e.fullName,
        e.homeAddress,
        e.medicalHistoryNotes,
        e.localEmergencyPhone,
        e.familyMemberName,
        e.familyMemberPhone,
        e.assignedStaffName,
        contactBlob,
        guardianBlob
      )
    );
  });

  const totalPages = Math.max(1, Math.ceil(list.length / pageSize));
  const safePage = Math.min(page, totalPages);
  const pagedList = list.slice((safePage - 1) * pageSize, safePage * pageSize);

  const openCreateOrEdit = (existing = null) => {
    setModal({
      title: existing
        ? `Chỉnh sửa Hồ sơ: ${existing.fullName}`
        : 'Tạo mới Hồ sơ Người cao tuổi',
      className: 'modal-xl',
      content: (
        <ElderProfileModal
          key={existing?.id || 'create-elder'}
          existing={existing}
          elders={elders}
          staffs={staffs}
          onAddGuardian={addElderGuardian}
          onRemoveGuardian={removeElderGuardian}
          onSave={async (id, payload) => {
            if (id) {
              await updateElderProfile(id, payload);
            } else {
              await createElderProfile(payload);
            }
            setModal(null);
          }}
        />
      ),
    });
  };

  const openQuickContacts = (elder) => {
    setModal({
      title: `Quản lý Liên hệ khẩn cấp: ${elder.fullName}`,
      className: 'modal-wide',
      content: (
        <QuickEmergencyModal
          key={`contacts-${elder.id}`}
          elder={elder}
          staffs={staffs}
          onSave={async (id, payload) => {
            await patchElderManagement(id, payload);
            setModal(null);
          }}
        />
      ),
    });
  };

  const openMedicalRecords = (elder) => {
    setModal({
      title: `Hồ sơ bệnh án: ${elder.fullName}`,
      className: 'modal-wide',
      content: (
        <ElderMedicalRecordsModal
          key={`med-${elder.id}`}
          elder={elder}
          onClose={() => setModal(null)}
        />
      ),
    });
  };

  const openThresholdsModal = (elder) => {
    setSelectedElderId(elder.id);
    setModal({
      title: `Cấu hình ngưỡng sức khỏe · ${elder.fullName}`,
      className: 'modal-xl',
      hideFooter: true,
      content: (
        <Thresholds
          key={`thresh-${elder.id}`}
          elderId={elder.id}
          hideElderSelector
          isModal
          onClose={() => setModal(null)}
        />
      ),
    });
  };

  return (
    <>
      <PageHead
        title="Quản lý hồ sơ người dùng"
        sub="Manager quản lý thông tin tài khoản đăng nhập, hồ sơ bệnh lý, phân công Staff trực Camera và danh bạ Liên hệ khẩn cấp của Người cao tuổi"
      />

      <div className="grid-4">
        <div className="card stat clickable" onClick={() => { setTab('all'); setPage(1); }}>
          <div>
            <small>Tổng Người cao tuổi</small>
            <strong>{elders.length}</strong>
            <small className="ok-text">Đồng bộ trực tiếp bảng elders</small>
          </div>
          <span className="square lg teal"><Icon name="elderly" size={22} /></span>
        </div>
        <div className="card stat clickable" onClick={() => { setTab('ACTIVE'); setPage(1); }}>
          <div>
            <small>Đang theo dõi</small>
            <strong>{activeCount}</strong>
            <small>Liên kết Người giám hộ (N-N) & Smartwatch</small>
          </div>
          <span className="square lg green"><Icon name="family_restroom" size={22} /></span>
        </div>
        <div className="card stat clickable" onClick={() => { setTab('INACTIVE'); setPage(1); }}>
          <div>
            <small>Tạm ngưng / Lưu trữ</small>
            <strong>{inactiveCount}</strong>
            <small className={inactiveCount > 0 ? 'warn-text' : 'ok-text'}>
              {inactiveCount > 0 ? 'Cần kiểm tra trạng thái' : 'Tất cả đang hoạt động'}
            </small>
          </div>
          <span className="square lg orange"><Icon name="emergency" size={22} /></span>
        </div>
      </div>

      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="elderly" size={20} />Danh sách Hồ sơ người dùng</h2>
          <Tabs
            value={tab}
            onChange={(next) => {
              setTab(next);
              setPage(1);
            }}
            items={[
              ['all', `Tất cả (${elders.length})`],
              ['ACTIVE', `Đang theo dõi (${activeCount})`],
              ['INACTIVE', `Tạm ngưng / Lưu trữ (${inactiveCount})`],
            ]}
          />
        </div>

        <Table
          head={[
            'Người cao tuổi & Tài khoản',
            'Địa chỉ & Bệnh lý',
            'Staff & Thiết bị AI',
            'Trạng thái',
            'Thao tác',
          ]}
          empty={loading ? 'Đang tải hồ sơ Người cao tuổi từ MySQL...' : 'Không tìm thấy hồ sơ Người cao tuổi phù hợp.'}
        >
          {pagedList.map((e) => {
            const age = calcAge(e.dateOfBirth);
            const pStatus = profileStatusMeta[e.profileStatus] || profileStatusMeta.ACTIVE;

            return (
              <tr key={e.id}>
                <td>
                  <b>{e.fullName}</b>
                  <small>
                    {age !== null ? `${age} tuổi · ` : ''}
                    {genderMeta[e.gender] || e.gender}
                  </small>
                  <div className="row tight wrap" style={{ marginTop: 4 }}>
                    {(Array.isArray(e.guardians) && e.guardians.length > 0
                      ? e.guardians
                      : [{
                          id: e.familyMemberId || 'primary',
                          fullName: e.familyMemberName || 'Chưa gán',
                          relationship: e.relationshipWithFamily || 'Người giám hộ',
                        }]
                    ).map((g) => (
                      <Badge key={g.id} tone="teal">
                        Người giám hộ: {g.fullName} ({g.relationship || 'Người giám hộ'})
                      </Badge>
                    ))}
                  </div>
                </td>
                <td style={{ maxWidth: 265 }}>
                  <div className="addr-inline">
                    <b>{e.homeAddress || 'Chưa cập nhật'}</b>
                    {e.homeAddress && <GoogleMapLink address={e.homeAddress} label="Map" />}
                  </div>
                  <small>{e.medicalHistoryNotes || 'Không có ghi chú bệnh lý đặc biệt'}</small>
                </td>
                <td>
                  <b>{e.assignedStaffName || 'Chưa gán Staff'}</b>
                  <small>
                    {e.cameraSerial ? `Cam: ${e.cameraSerial}` : 'Chưa gắn Cam'}
                    {e.smartwatchSerial ? ` · Watch: ${e.smartwatchSerial}` : ''}
                  </small>
                </td>
                <td>
                  <Badge tone={pStatus.tone}>{pStatus.label}</Badge>
                </td>
                <td>
                  <div className="row tight right wrap">
                    <Button variant="outline" icon="monitor_heart" onClick={() => openThresholdsModal(e)}>
                      Cấu hình ngưỡng sức khỏe
                    </Button>
                    <Button variant="outline" icon="medical_information" onClick={() => openMedicalRecords(e)}>
                      Bệnh án
                    </Button>
                    <Button variant="outline" icon="contact_phone" onClick={() => openQuickContacts(e)}>
                      SĐT Khẩn
                    </Button>
                    <Button variant="primary" icon="edit" onClick={() => openCreateOrEdit(e)}>
                      Sửa hồ sơ
                    </Button>
                  </div>
                </td>
              </tr>
            );
          })}
        </Table>
        <Pagination
          page={safePage}
          pageSize={pageSize}
          totalItems={list.length}
          onPageChange={setPage}
          onPageSizeChange={setPageSize}
          pageSizeOptions={[6, 10, 20]}
          label="hồ sơ Người cao tuổi"
        />
      </div>
    </>
  );
}

export function Profiles() {
  const { elders, staffs, caregivers, updateElderProfile, match, setModal } = useStore();
  const [tab, setTab] = useState('all');

  const openEditElder = (elder) => {
    setModal({
      title: `Chỉnh sửa Hồ sơ: ${elder.fullName}`,
      className: 'modal-xl',
      content: (
        <ElderProfileModal
          key={elder.id}
          existing={elder}
          elders={elders}
          staffs={staffs}
          onSave={async (id, payload) => {
            await updateElderProfile(id, payload);
            setModal(null);
          }}
        />
      ),
    });
  };

  const combined = [
    ...elders.map((e) => ({
      id: `elder-${e.id}`,
      rawElder: e,
      group: 'Người cao tuổi',
      tone: 'green',
      name: e.fullName,
      info: Array.isArray(e.guardians) && e.guardians.length > 0
        ? `Người giám hộ: ${e.guardians.map((g) => `${g.fullName} (${g.phone})`).join(', ')} · SĐT khẩn: ${e.localEmergencyPhone || '—'}`
        : `Người giám hộ: ${e.familyMemberName || '—'} · SĐT khẩn: ${e.localEmergencyPhone || e.familyMemberPhone || '—'}`,
      scope: `${e.cameraSerial || 'Chưa có Camera'}${e.smartwatchSerial ? ` · ${e.smartwatchSerial}` : ''}`,
      status: e.accountStatus === 'LOCKED' ? 'TK Tạm khóa' : (e.profileStatus || 'ACTIVE'),
      statusTone: e.accountStatus === 'LOCKED' ? 'red' : (e.profileStatus === 'ACTIVE' ? 'green' : 'orange'),
      rows: [
        ['Nhóm', 'Người cao tuổi & Người giám hộ'],
        ['Danh sách Người giám hộ', Array.isArray(e.guardians) && e.guardians.length > 0
          ? e.guardians.map((g) => `${g.fullName} · ${g.phone} (${g.relationship || 'Người giám hộ'})`).join(' | ')
          : `${e.familyMemberName || '—'} (${e.familyMemberPhone || '—'})`],
        ['Trạng thái Tài khoản', e.accountStatus || 'ACTIVE'],
        ['Địa chỉ', e.homeAddress ? (
          <span className="addr-inline" style={{ justifyContent: 'flex-end' }}>
            <span>{e.homeAddress}</span>
            <GoogleMapLink address={e.homeAddress} label="Google Map" />
          </span>
        ) : '—'],
        ['Liên hệ khẩn cấp chính', e.localEmergencyPhone || e.familyMemberPhone || '—'],
        ['Tiền sử bệnh lý', e.medicalHistoryNotes || '—'],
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
      group: 'Người chăm sóc',
      tone: 'teal',
      name: c.fullName,
      info: `SĐT: ${c.phone}`,
      scope: `Tuyển dụng: ${(recruitmentMeta[c.recruitmentStatus] || {}).label || c.recruitmentStatus}`,
      status: c.accountStatus,
      statusTone: c.accountStatus === 'ACTIVE' ? 'green' : 'red',
      rows: [
        ['Nhóm', 'Người chăm sóc'],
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
        sub="Danh sách thực tế Người cao tuổi, Staff trực camera và Người chăm sóc từ backend MySQL"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${combined.length})`],
            ['Người cao tuổi', `Người cao tuổi (${elders.length})`],
            ['Staff trực camera', `Staff (${staffs.length})`],
            ['Người chăm sóc', `Người chăm sóc (${caregivers.length})`],
          ]}
        />
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="folder_shared" size={20} />Danh sách hồ sơ đang quản lý</h2>
          <small className="strong">Hiển thị {list.length} hồ sơ</small>
        </div>
        <Table head={['Họ tên / Tài khoản', 'Nhóm hồ sơ', 'Phạm vi / Thiết bị', 'Trạng thái', 'Thao tác']}>
          {list.map((p) => (
            <tr key={p.id}>
              <td><b>{p.name}</b><small>{p.info}</small></td>
              <td><Badge tone={p.tone}>{p.group}</Badge></td>
              <td>{p.scope}</td>
              <td><Badge tone={p.statusTone}>{p.status}</Badge></td>
              <td>
                <div className="row tight right">
                  {p.rawElder && (
                    <Button variant="primary" icon="edit" onClick={() => openEditElder(p.rawElder)}>
                      Sửa & SĐT khẩn
                    </Button>
                  )}
                  <Button variant="outline" onClick={() => setModal({ title: p.name, rows: p.rows })}>
                    Xem chi tiết
                  </Button>
                </div>
              </td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}

const attendanceStatus = {
  EARLY: { text: 'Sớm', tone: 'blue' },
  ON_TIME: { text: 'Đúng giờ', tone: 'green' },
  LATE: { text: 'Muộn', tone: 'orange' },
};

function ReviewAttendanceCell({ at, category }) {
  const status = attendanceStatus[category];
  return (
    <td>
      <div style={{ whiteSpace: 'nowrap' }}>{formatDateTime(at)}</div>
      {at && status && <Badge tone={status.tone}>{status.text}</Badge>}
    </td>
  );
}

function BookingReviews({ needsReview, onNeedsReviewCount, reviewRevision, onReviewHandled }) {
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(20);
  const [result, setResult] = useState(null);
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);
  const [handlingId, setHandlingId] = useState(null);
  const [handlingError, setHandlingError] = useState('');

  async function handleReview(bookingId) {
    setHandlingId(bookingId);
    setHandlingError('');
    try {
      await apiRequest(`/manager/caregiver-reviews/${encodeURIComponent(bookingId)}/handled`, { method: 'PUT' });
      setResult(null);
      onReviewHandled();
    } catch (err) {
      setHandlingError(err.message || 'Không thể ghi nhận ca đã xử lý.');
    } finally {
      setHandlingId(null);
    }
  }

  useEffect(() => {
    const controller = new AbortController();
    apiRequest(`/manager/caregiver-reviews?page=${page - 1}&size=${pageSize}&needsReview=${needsReview}`, {
      signal: controller.signal,
    })
      .then((data) => {
        if (controller.signal.aborted) return;
        if (needsReview) onNeedsReviewCount(data.totalElements);
        const lastPage = Math.max(1, data.totalPages);
        if (page > lastPage) {
          setPage(lastPage);
          return;
        }
        setResult(data);
      })
      .catch((err) => {
        if (!controller.signal.aborted) {
          setError(err.message || 'Không tải được đánh giá.');
        }
      });
    return () => controller.abort();
  }, [page, pageSize, attempt, needsReview, onNeedsReviewCount, reviewRevision]);

  if (error) {
    return (
      <div className="card empty" role="alert">
        <p>{error}</p>
        <Button variant="outline" onClick={() => {
          setError('');
          setAttempt((value) => value + 1);
        }}>Thử lại</Button>
      </div>
    );
  }
  if (!result) return <div className="card empty" role="status">Đang tải đánh giá…</div>;
  if (!result.items.length) {
    return <div className="card empty">{needsReview ? 'Chưa có đánh giá cần xem xét.' : 'Chưa có đánh giá ca chăm sóc.'}</div>;
  }

  return (
    <div className="card">
      {handlingError && <p role="alert">{handlingError}</p>}
      <Table head={[
        'Người chăm sóc', 'Số điện thoại', 'Dịch vụ', 'Check-in', 'Check-out', 'Lý do check-in muộn',
        'Số sao', 'Nhận xét của người thân', 'Thời điểm gửi',
        ...(needsReview ? ['Thao tác'] : []),
      ]}>
        {result.items.map((review) => (
          <tr key={review.bookingId}>
            <td>{review.caregiverName}</td>
            <td style={{ whiteSpace: 'nowrap' }}>{review.caregiverPhone || '—'}</td>
            <td>{review.serviceName}</td>
            <ReviewAttendanceCell at={review.checkedInAt} category={review.checkInCategory} />
            <ReviewAttendanceCell at={review.checkedOutAt} category={review.checkOutCategory} />
            <td style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>
              {review.checkInCategory === 'LATE' ? review.lateCheckInReason || '—' : '—'}
            </td>
            <td style={{ whiteSpace: 'nowrap' }}>
              <div>{review.stars}/5 sao</div>
              {!needsReview && (review.stars === 1 || review.stars === 2) && (
                review.handledAt
                  ? <Badge tone="green">Đã xử lý</Badge>
                  : <Badge tone="orange">Cần xem xét</Badge>
              )}
            </td>
            <td style={{ whiteSpace: 'pre-wrap', overflowWrap: 'anywhere' }}>{review.comment || '—'}</td>
            <td>{formatDateTime(review.reviewedAt)}</td>
            {needsReview && (
              <td>
                <Button variant="outline" disabled={handlingId !== null} onClick={() => handleReview(review.bookingId)}>
                  {handlingId === review.bookingId ? 'Đang lưu…' : 'Đã xử lý'}
                </Button>
              </td>
            )}
          </tr>
        ))}
      </Table>
      <Pagination
        page={page}
        pageSize={pageSize}
        totalItems={result.totalElements}
        onPageChange={(value) => {
          if (value !== page) {
            setResult(null);
            setPage(value);
          }
        }}
        onPageSizeChange={(value) => {
          setResult(null);
          setPage(1);
          setPageSize(value);
        }}
        pageSizeOptions={[10, 20, 50]}
        label="đánh giá"
      />
    </div>
  );
}

export function CaregiverFeedback() {
  const { feedbacks, acknowledgeFb, resolveAndDeleteFb, match, notify } = useStore();
  const [tab, setTab] = useState('booking');
  const [busyId, setBusyId] = useState(null);
  const [needsReviewCount, setNeedsReviewCount] = useState(null);
  const [reviewRevision, setReviewRevision] = useState(0);
  const refreshReviews = useCallback(() => setReviewRevision((value) => value + 1), []);

  useEffect(() => {
    if (tab === 'needsReview') return;

    const controller = new AbortController();
    apiRequest('/manager/caregiver-reviews?page=0&size=1&needsReview=true', { signal: controller.signal })
      .then((data) => {
        if (!controller.signal.aborted) setNeedsReviewCount(data.totalElements);
      })
      .catch(() => {
        if (!controller.signal.aborted) setNeedsReviewCount(null);
      });
    return () => controller.abort();
  }, [tab, reviewRevision]);

  const pendingCount = feedbacks.filter((f) => f.status === 'NEW').length;
  const doneCount = feedbacks.length - pendingCount;

  const list = feedbacks.filter((f) => {
    const isDone = f.status !== 'NEW';
    const tabOk = tab === 'all' || (tab === 'done' ? isDone : !isDone);
    return tabOk && match(f.content, f.senderType, f.senderName, f.status);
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

  const handleDoneDelete = async (id) => {
    setBusyId(id);
    try {
      await resolveAndDeleteFb(id);
    } catch (err) {
      notify(err.message || 'Không thể xóa phản hồi.');
    } finally {
      setBusyId(null);
    }
  };

  return (
    <>
      <PageHead
        title="Tiếp nhận & Xử lý Feedback Dịch vụ & Caregiver"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['booking', 'Đánh giá ca chăm sóc'],
            ['needsReview', needsReviewCount === null ? 'Cần xem xét' : `Cần xem xét (${needsReviewCount})`],
            ['all', `Tất cả (${feedbacks.length})`],
            ['wait', `Chờ ghi nhận (${pendingCount})`],
            ['done', `Đã ghi nhận (${doneCount})`],
          ]}
        />
      </PageHead>
      {tab === 'booking' || tab === 'needsReview' ? (
        <BookingReviews
          key={tab}
          needsReview={tab === 'needsReview'}
          onNeedsReviewCount={setNeedsReviewCount}
          reviewRevision={reviewRevision}
          onReviewHandled={refreshReviews}
        />
      ) : <>
      {!list.length && <div className="card empty">Không có phản hồi dịch vụ hoặc Caregiver nào trong mục này.</div>}
      <div className="grid-2">
        {list.map((f) => {
          const isDone = f.status !== 'NEW';
          return (
            <article className="card feedback" key={f.id}>
              <div className="row between">
                <b>Feedback · {f.category === 'CAREGIVER' ? 'Dịch vụ & Caregiver' : f.category}</b>
                <Badge tone={isDone ? 'green' : 'orange'}>{isDone ? 'Đã ghi nhận' : 'Chờ ghi nhận'}</Badge>
              </div>
              <p>"{f.content}"</p>
              <small>Người gửi: {f.senderName || f.senderType} ({f.senderType}) · {formatDateTime(f.createdAt)}</small>
              <div className="card-actions row wrap" style={{ gap: 8 }}>
                <Button variant="primary" disabled={busyId === f.id} onClick={() => handleDoneDelete(f.id)}>
                  {busyId === f.id ? 'Đang xóa...' : 'Đã xử lý'}
                </Button>
                {!isDone && (
                  <Button variant="outline" disabled={busyId === f.id} onClick={() => handleAck(f.id)}>
                    Ghi nhận trước
                  </Button>
                )}
              </div>
            </article>
          );
        })}
      </div>
      </>}
    </>
  );
}
