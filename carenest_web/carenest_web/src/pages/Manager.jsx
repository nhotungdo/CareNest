import { useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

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
  MORNING: 'Ca sáng (06:00–14:00)',
  AFTERNOON: 'Ca chiều (14:00–22:00)',
  NIGHT: 'Ca đêm (22:00–06:00)',
};

function formatDateTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' });
}

export function ManagerHome() {
  const { elders, staffs, caregivers, serviceRequests, feedbacks } = useStore();
  const pendingCaregivers = caregivers.filter((c) => c.recruitmentStatus === 'PENDING').length;
  const approvedCaregivers = caregivers.filter((c) => c.recruitmentStatus === 'APPROVED').length;
  const activeStaffs = staffs.filter((s) => s.accountStatus === 'ACTIVE').length;
  const onlineStaffs = staffs.filter((s) => s.isOnlineOnDuty).length;
  const assignedReq = serviceRequests.filter((r) => r.status === 'ASSIGNED').length;
  const completedReq = serviceRequests.filter((r) => r.status === 'COMPLETED').length;
  const newFb = feedbacks.filter((f) => f.status === 'NEW').length;

  return (
    <Overview
      tag="Tổng quan điều hành Manager"
      tagTone="teal"
      title="Mô tả vai trò & Thống kê vận hành trực tiếp"
      text="Dữ liệu trên bảng điều khiển được truy vấn trực tiếp từ CareNest Backend (`elders`, `staffs`, `caregivers`, `service_requests`, `feedbacks`). Manager duyệt hồ sơ Caregiver, theo dõi phân công và xử lý phản hồi dịch vụ."
      side={['Trạng thái CSDL', `${elders.length} Gia đình`, `${onlineStaffs}/${staffs.length} Staff đang trực`, 'ok-text']}
      stats={[
        ['Caregiver chờ duyệt', pendingCaregivers, `${caregivers.length} tổng ứng viên`, 'pending_actions', 'orange', pendingCaregivers > 0 ? 'warn-text' : 'ok-text'],
        ['Staff trực Camera', `${onlineStaffs} / ${staffs.length}`, `${activeStaffs} tài khoản hoạt động`, 'videocam', 'purple', '', 'ok-text'],
        ['Yêu cầu dịch vụ ngoài', serviceRequests.length, `${assignedReq} đang gán · ${completedReq} xong`, 'cleaning_services', 'green'],
        ['Feedback Caregiver', feedbacks.length, `${newFb} phản hồi mới`, 'reviews', 'teal', 'ok-text', newFb > 0 ? 'warn-text' : ''],
      ]}
      panels={[
        {
          title: 'Phê duyệt hồ sơ',
          icon: 'how_to_reg',
          badge: `${pendingCaregivers} chờ`,
          tone: pendingCaregivers > 0 ? 'orange' : 'green',
          to: '/manager/approvals',
          link: 'Đi tới màn hình Phê duyệt',
          rows: [
            ['Caregiver chờ duyệt', `${pendingCaregivers} hồ sơ`],
            ['Caregiver đã duyệt', `${approvedCaregivers} hồ sơ`, 'ok-text'],
            ['Hộ gia đình quản lý', `${elders.length} hồ sơ`],
          ],
        },
        {
          title: 'Nhân sự & Ca dịch vụ',
          icon: 'assignment_ind',
          badge: `${serviceRequests.length} ca`,
          tone: 'green',
          to: '/manager/assignments',
          link: 'Đi tới màn hình Phân công',
          rows: [
            ['Staff đang trực ca', `${onlineStaffs} / ${staffs.length}`, 'ok-text'],
            ['Yêu cầu đã phân công', `${assignedReq} ca`, 'ok-text'],
            ['Yêu cầu đã hoàn tất', `${completedReq} ca`],
          ],
        },
        {
          title: 'Feedback Caregiver',
          icon: 'reviews',
          badge: `${feedbacks.length} lượt`,
          tone: 'teal',
          to: '/manager/feedback',
          link: 'Đi tới màn hình Feedback',
          rows: [
            ['Tổng đánh giá Caregiver', `${feedbacks.length} lượt`],
            ['Đã xử lý / ghi nhận', `${feedbacks.length - newFb} lượt`, 'ok-text'],
            ['Chờ Manager ghi nhận', `${newFb} phản hồi mới`, newFb > 0 ? 'warn-text' : 'ok-text'],
          ],
        },
      ]}
    />
  );
}

export function Approvals() {
  const { caregivers, decideCaregiver, loading, match, notify, setModal } = useStore();
  const [tab, setTab] = useState('PENDING');
  const [busyId, setBusyId] = useState(null);

  const count = (status) => caregivers.filter((c) => c.recruitmentStatus === status).length;
  const decide = async (c, status) => {
    if (status === 'REJECTED' && !window.confirm(`Từ chối hồ sơ Caregiver của ${c.fullName}?`)) return;
    setBusyId(c.id);
    try {
      await decideCaregiver(c.id, status, c.fullName);
    } catch (err) {
      notify(err.message || 'Không thể cập nhật trạng thái hồ sơ.');
    } finally {
      setBusyId(null);
    }
  };

  const list = caregivers.filter(
    (c) => (tab === 'all' || c.recruitmentStatus === tab) && match(c.fullName, c.phone, c.email, c.recruitmentStatus),
  );

  return (
    <>
      <PageHead
        title="Thao tác Phê duyệt hồ sơ Caregiver"
        sub="Kiểm tra hồ sơ ứng viên Caregiver trong cơ sở dữ liệu và phê duyệt hoặc từ chối tuyển dụng"
      >
        <Badge tone={count('PENDING') > 0 ? 'orange' : 'green'}>{count('PENDING')} hồ sơ chờ duyệt</Badge>
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="how_to_reg" size={20} />Hàng đợi xét duyệt Caregiver</h2>
          <Tabs
            value={tab}
            onChange={setTab}
            items={[
              ['PENDING', `Chờ duyệt (${count('PENDING')})`],
              ['all', `Tất cả (${caregivers.length})`],
              ['APPROVED', `Đã duyệt (${count('APPROVED')})`],
              ['REJECTED', `Từ chối (${count('REJECTED')})`],
            ]}
          />
        </div>
        <Table
          head={['Ứng viên Caregiver', 'Liên hệ', 'Ngày tạo', 'Trạng thái', 'Thao tác']}
          empty={loading ? 'Đang tải danh sách Caregiver...' : 'Không có hồ sơ Caregiver nào trong mục này.'}
        >
          {list.map((c) => {
            const st = recruitmentMeta[c.recruitmentStatus] || recruitmentMeta.PENDING;
            return (
              <tr key={c.id}>
                <td className="col-name">
                  <b>{c.fullName}</b>
                  <small>{c.id}</small>
                </td>
                <td>
                  <b>{c.phone}</b>
                  <small>{c.email || 'Chưa có email'}</small>
                </td>
                <td>{formatDateTime(c.createdAt)}</td>
                <td><Badge tone={st.tone}>{st.label}</Badge></td>
                <td>
                  <div className="row tight right">
                    <Button
                      variant="outline"
                      onClick={() =>
                        setModal({
                          title: c.fullName,
                          rows: [
                            ['SĐT', c.phone],
                            ['Email', c.email || '—'],
                            ['Tuyển dụng', st.label],
                            ['Trạng thái tài khoản', c.accountStatus],
                            ['Ngày tạo', formatDateTime(c.createdAt)],
                          ],
                        })
                      }
                    >
                      Xem chi tiết
                    </Button>
                    {c.recruitmentStatus !== 'APPROVED' && (
                      <Button variant="primary" disabled={busyId === c.id} onClick={() => decide(c, 'APPROVED')}>
                        {busyId === c.id ? 'Đang lưu...' : 'Duyệt'}
                      </Button>
                    )}
                    {c.recruitmentStatus !== 'REJECTED' && (
                      <Button variant="ghost" disabled={busyId === c.id} onClick={() => decide(c, 'REJECTED')}>
                        Từ chối
                      </Button>
                    )}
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

export function Assignments() {
  const { staffs, serviceRequests, elders, match } = useStore();
  const staffList = staffs.filter((s) => match(s.fullName, s.email, s.phone, s.workShift));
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
          {staffList.map((s) => (
            <div className="slot" key={s.id}>
              <div className="row between">
                <div>
                  <b>{s.fullName}</b>
                  <small>{shiftText[s.workShift] || s.workShift} · {s.email} · {s.phone}</small>
                </div>
                <Badge tone={s.isOnlineOnDuty ? 'green' : s.accountStatus === 'ACTIVE' ? 'blue' : 'red'}>
                  {s.isOnlineOnDuty ? 'Đang trực' : s.accountStatus === 'ACTIVE' ? 'Chờ ca' : 'Tạm khóa'}
                </Badge>
              </div>
            </div>
          ))}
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
      info: `Đại diện: ${e.familyMemberName || '—'} · ${e.familyMemberPhone || '—'}`,
      scope: `${e.cameraSerial || 'Chưa có Camera'}${e.smartwatchSerial ? ` · ${e.smartwatchSerial}` : ''}`,
      status: e.profileStatus,
      statusTone: e.profileStatus === 'ACTIVE' ? 'green' : 'orange',
      rows: [
        ['Nhóm', 'Gia đình & Người cao tuổi'],
        ['Địa chỉ', e.homeAddress || '—'],
        ['Người thân', `${e.familyMemberName || '—'} (${e.familyMemberPhone || '—'})`],
        ['Camera', e.cameraSerial ? `${e.cameraSerial} · ${e.cameraRoom}` : 'Chưa gắn'],
        ['Đồng hồ AI', e.smartwatchSerial || 'Chưa gắn'],
      ],
    })),
    ...staffs.map((s) => ({
      id: `staff-${s.id}`,
      group: 'Staff trực camera',
      tone: 'purple',
      name: s.fullName,
      info: `${s.email} · ${s.phone}`,
      scope: shiftText[s.workShift] || s.workShift,
      status: s.isOnlineOnDuty ? 'Đang trực' : s.accountStatus,
      statusTone: s.isOnlineOnDuty ? 'green' : 'blue',
      rows: [
        ['Nhóm', 'Staff trực camera'],
        ['Email', s.email],
        ['SĐT', s.phone],
        ['Ca trực', shiftText[s.workShift] || s.workShift],
        ['Trạng thái tài khoản', s.accountStatus],
      ],
    })),
    ...caregivers.map((c) => ({
      id: `cg-${c.id}`,
      group: 'Caregiver',
      tone: 'teal',
      name: c.fullName,
      info: `${c.phone}${c.email ? ` · ${c.email}` : ''}`,
      scope: `Tuyển dụng: ${(recruitmentMeta[c.recruitmentStatus] || {}).label || c.recruitmentStatus}`,
      status: c.accountStatus,
      statusTone: c.accountStatus === 'ACTIVE' ? 'green' : 'red',
      rows: [
        ['Nhóm', 'Caregiver'],
        ['SĐT', c.phone],
        ['Email', c.email || '—'],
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
        sub="Danh sách thực tế các hộ Gia đình, Staff trực camera và Caregiver từ backend"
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
        sub="Theo dõi phản hồi về dịch vụ Caregiver trong bảng `feedbacks` và xác nhận đã ghi nhận"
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
