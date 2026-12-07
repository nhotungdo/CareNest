import { useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { profiles, roleTone } from '../data/mock.js';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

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
