import { useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { profiles, roleTone } from '../data/mock.js';
import { USE_MOCK } from '../services/apiClient.js';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

export function ManagerHome() {
  const { applications, careFb, staffs, shifts } = useStore();
  const pending = careFb.filter((f) => !f.done).length;
  const wait = (g) => applications.filter((a) => a.group === g).length;
  const onlineStaff = staffs.filter((s) => s.dutyStatus === 'ONLINE' && s.accountStatus === 'ACTIVE').length;
  const activeShifts = shifts.filter((s) => s.status === 'ACTIVE').length;
  return (
    <Overview
      tag="Tổng quan điều hành Manager" tagTone="teal" title="Mô tả vai trò & Thống kê vận hành"
      text="Manager phụ trách quản lý hồ sơ Monitoring Staff, lập lịch ca trực Camera AI, xét duyệt hồ sơ tham gia nền tảng (Staff, Caregiver, Family), điều phối dịch vụ hỗ trợ ngoài và theo dõi phản hồi của Family về chất lượng Caregiver."
      side={['Cập nhật hôm nay', `${onlineStaff}/${staffs.length} Staff đang trực`, `${shifts.length} ca giám sát đã lập lịch`, 'ok-text']}
      stats={[
        ['Monitoring Staff', staffs.length, `${onlineStaff} đang trực Online`, 'badge', 'teal', '', 'ok-text'],
        ['Ca trực Giám sát', `${activeShifts} / ${shifts.length}`, 'Lịch trực Sáng · Chiều · Đêm', 'calendar_month', 'purple', '', 'ok-text'],
        ['Hồ sơ chờ duyệt', applications.length, '3 nhóm vai trò', 'pending_actions', 'orange', 'warn-text'],
        ['Đánh giá Caregiver', '4.8 ★', `${pending} phản hồi mới`, 'reviews', 'green', 'ok-text', 'warn-text'],
      ]}
      panels={[
        { title: 'Quản lý Staff & Ca trực', icon: 'badge', badge: `${onlineStaff} online`, tone: 'teal', to: '/manager/staffs', link: 'Đi tới Quản lý Staff',
          rows: [['Tổng Monitoring Staff', `${staffs.length} nhân sự`], ['Đang trực Online', `${onlineStaff} nhân sự`, 'ok-text'], ['Lịch ca hôm nay', `${shifts.length} ca (${activeShifts} đang trực)`, 'ok-text']] },
        { title: 'Lịch ca trực Camera AI', icon: 'calendar_month', badge: `${shifts.length} ca`, tone: 'purple', to: '/manager/shifts', link: 'Đi tới Lập lịch Ca trực',
          rows: [['Ca sáng (07:00–15:00)', `${shifts.filter((s) => s.shiftType === 'MORNING').length} ca`], ['Ca chiều (15:00–23:00)', `${shifts.filter((s) => s.shiftType === 'AFTERNOON').length} ca`, 'ok-text'], ['Ca đêm (23:00–07:00)', `${shifts.filter((s) => s.shiftType === 'NIGHT').length} ca`]] },
        { title: 'Phê duyệt & Feedback', icon: 'how_to_reg', badge: `${applications.length} chờ`, tone: 'orange', to: '/manager/approvals', link: 'Đi tới màn hình Phê duyệt',
          rows: [['Staff / Caregiver chờ', `${wait('Staff') + wait('Caregiver')} hồ sơ`], ['Family & Elder chờ', `${wait('Family')} hồ sơ`], ['Feedback chờ ghi nhận', `${pending} phản hồi`, 'warn-text']] },
      ]}
    />
  );
}

export function Approvals() {
  const { applications, setApplications, match, notify, setModal } = useStore();
  const [tab, setTab] = useState('all');
  const count = (g) => applications.filter((a) => a.group === g).length;
  const decide = (a, ok) => {
    if (!ok && !window.confirm(`Từ chối hồ sơ của ${a.name}?`)) return;
    setApplications(applications.filter((x) => x.id !== a.id));
    notify(`${ok ? 'Đã duyệt' : 'Đã từ chối'} hồ sơ ${a.name}.`);
  };
  const list = applications.filter((a) => (tab === 'all' || a.group === tab) && match(a.name, a.info, a.role));

  return (
    <>
      <PageHead title="Thao tác Phê duyệt hồ sơ" sub="Kiểm tra giấy tờ định danh, chứng chỉ hành nghề và phê duyệt tài khoản Staff, Caregiver, Family">
        <Badge tone="orange">{applications.length} hồ sơ chờ duyệt</Badge>
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="how_to_reg" size={20} />Hàng đợi xét duyệt</h2>
          <Tabs value={tab} onChange={setTab} items={[['all', `Tất cả (${applications.length})`], ['Staff', `Staff (${count('Staff')})`], ['Caregiver', `Caregiver (${count('Caregiver')})`], ['Family', `Family (${count('Family')})`]]} />
        </div>
        <Table head={['Ứng viên / Gia đình', 'Vai trò', 'Giấy tờ đính kèm', 'Trạng thái', 'Thao tác']} empty="Không có hồ sơ chờ duyệt.">
          {list.map((a) => (
            <tr key={a.id}>
              <td className="col-name"><b>{a.name}</b><small>{a.info}</small></td>
              <td><Badge tone={roleTone[a.role]}>{a.role}</Badge></td>
              <td className="col-docs">{a.docs}</td>
              <td><Badge tone="orange">Chờ duyệt</Badge></td>
              <td>
                <div className="row tight right">
                  <Button variant="outline" onClick={() => setModal({ title: a.name, rows: [['Vai trò', a.role], ['Thông tin', a.info], ['Giấy tờ', a.docs]] })}>Xem chi tiết</Button>
                  <Button variant="primary" onClick={() => decide(a, true)}>Duyệt</Button>
                  <Button variant="ghost" onClick={() => decide(a, false)}>Từ chối</Button>
                </div>
              </td>
            </tr>
          ))}
        </Table>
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
          <div className="card-head"><h2><Icon name="videocam" size={20} />Phân công ca trực Camera (Staff)</h2><b className="primary-text">Ca đêm 23:00 – 07:00</b></div>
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
  const { staffs, families, match, setModal } = useStore();
  const [tab, setTab] = useState('all');

  const liveProfiles = USE_MOCK
    ? profiles
    : [
        ...families.map((f) => ({
          id: f.id,
          name: f.name,
          group: 'Gia đình',
          info: `${f.address} · Khẩn cấp: ${f.phone}`,
          scope: f.medicalHistory,
          status: f.status,
          tone: 'green',
        })),
        ...staffs.map((s) => ({
          id: s.id,
          name: `${s.fullName} (${s.staffCode})`,
          group: 'Staff trực camera',
          info: `SĐT: ${s.phone} · Ca mặc định: ${s.shiftPreference}`,
          scope: s.clusterName,
          status: s.accountStatus === 'LOCKED' ? 'Đã khóa' : s.dutyStatus === 'ONLINE' ? 'Đang trực' : 'Nghỉ ca',
          tone: s.accountStatus === 'LOCKED' ? 'red' : s.dutyStatus === 'ONLINE' ? 'green' : 'orange',
        })),
      ];

  const countGroup = (g) => liveProfiles.filter((p) => p.group === g).length;
  const list = liveProfiles.filter((p) => (tab === 'all' || p.group === tab) && match(p.name, p.info, p.scope));
  return (
    <>
      <PageHead title="Hồ sơ chung hệ thống" sub="Dữ liệu hồ sơ Gia đình (Người cao tuổi) và Staff trực camera tải trực tiếp từ cơ sở dữ liệu">
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${liveProfiles.length})`],
            ['Gia đình', `Gia đình (${countGroup('Gia đình')})`],
            ['Staff trực camera', `Staff (${countGroup('Staff trực camera')})`],
          ]}
        />
      </PageHead>
      <div className="card flush">
        <div className="card-head pad"><h2><Icon name="folder_shared" size={20} />Danh sách hồ sơ trong database</h2><small className="strong">Hiển thị {list.length} hồ sơ</small></div>
        <Table head={['Họ tên / Gia đình', 'Nhóm hồ sơ', 'Phạm vi / Ghi chú', 'Trạng thái', 'Thao tác']} empty="Chưa có hồ sơ nào trong cơ sở dữ liệu.">
          {list.map((p) => (
            <tr key={p.id || p.name}>
              <td><b>{p.name}</b><small>{p.info}</small></td>
              <td><Badge tone={roleTone[p.group] || 'teal'}>{p.group}</Badge></td>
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
