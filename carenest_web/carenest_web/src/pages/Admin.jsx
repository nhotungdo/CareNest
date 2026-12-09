import { useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

export function AdminHome() {
  const { accounts, aiFb } = useStore();
  const total = 213 + accounts.length;
  const fb = 10 + aiFb.filter((f) => !f.done).length;
  return (
    <Overview
      tag="Tổng quan quản trị Admin" tagTone="purple" title="Mô tả hệ thống & Thống kê nền tảng"
      text="Admin chịu trách nhiệm quản lý phân quyền tài khoản toàn hệ thống, bảo trì Server cùng các cụm API AI (Camera AI & Đồng hồ AI), và tiếp nhận phản hồi của người dùng về chất lượng sản phẩm AI. Các thao tác kỹ thuật được tách riêng tại từng màn hình chuyên biệt bên trái."
      side={['Tình trạng hạ tầng', '99.97% Uptime', 'Sao lưu tự động 02:00', '']}
      stats={[
        ['Tổng tài khoản', total, '5 nhóm phân quyền', 'manage_accounts', 'teal', '', 'ok-text'],
        ['Uptime Server & AI', '99.97%', '30 ngày gần nhất', 'dns', 'green', 'ok-text'],
        ['Cụm API AI', '3 / 3', 'Độ trễ < 70 ms', 'smart_toy', 'purple', '', 'ok-text'],
        ['Feedback về AI', fb, 'Đồng hồ & Camera AI', 'reviews', 'orange', 'warn-text'],
      ]}
      panels={[
        { title: 'Thống kê Tài khoản', icon: 'manage_accounts', badge: `${total} TK`, tone: 'teal', to: '/admin/accounts', link: 'Mở Quản lý tài khoản',
          rows: [['Admin & Manager', '2 Admin · 4 Manager'], ['Staff & Caregiver', '12 Staff · 46 Caregiver'], ['Tài khoản Family', '154 đang hoạt động', 'ok-text']] },
        { title: 'Server & API', icon: 'dns', badge: '3/3 Online', tone: 'green', to: '/admin/maintenance', link: 'Mở Bảo trì Server & API',
          rows: [['Camera AI Vision', '99.98% · 42ms', 'ok-text'], ['Smartwatch AI Voice', '99.95% · 68ms', 'ok-text'], ['Database & Gateway', 'Ổn định · 18ms', 'ok-text']] },
        { title: 'Feedback AI', icon: 'reviews', badge: `${fb} mới`, tone: 'orange', to: '/admin/feedback', link: 'Mở Ghi nhận Feedback AI',
          rows: [['Đồng hồ AI', '4.9 ★ · 5 lượt', 'ok-text'], ['Camera AI', '4.8 ★ · 4 lượt', 'ok-text'], ['Giọng nói AI', '4.2 ★ · 3 góp ý', 'warn-text']] },
      ]}
    />
  );
}

function NewAccount() {
  const { setAccounts, setModal, notify, accounts } = useStore();
  const [phone, setPhone] = useState('');
  const [role, setRole] = useState('Manager');
  const [error, setError] = useState('');
  const submit = (e) => {
    e.preventDefault();
    const value = phone.trim();
    if (value.replace(/\s+/g, '').length < 9) return setError('Số điện thoại phải có ít nhất 9 chữ số.');
    if (accounts.some((a) => a.phone.replace(/\s+/g, '') === value.replace(/\s+/g, ''))) {
      return setError('Số điện thoại này đã tồn tại.');
    }
    setAccounts((list) => [...list, { phone: value, role, last: 'Chưa đăng nhập', locked: false }]);
    setModal(null);
    notify(`Đã cấp tài khoản ${value}.`);
  };
  return (
    <form className="form" onSubmit={submit}>
      <label>Số điện thoại<input type="tel" required value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="0912 345 678" /></label>
      <label>Vai trò<select value={role} onChange={(e) => setRole(e.target.value)}>{['Manager', 'Staff trực camera', 'Caregiver', 'Family'].map((r) => <option key={r}>{r}</option>)}</select></label>
      {error && <div className="form-msg">{error}</div>}
      <button type="submit" className="btn primary block">Cấp tài khoản</button>
    </form>
  );
}

export function Accounts() {
  const { accounts, setAccounts, match, notify, setModal } = useStore();
  const [tab, setTab] = useState('all');
  const list = accounts.filter((a) => (tab === 'all' || a.role.startsWith(tab)) && match(a.phone, a.role));
  const toggle = (a) => {
    setAccounts(accounts.map((x) => (x.phone === a.phone ? { ...x, locked: !x.locked } : x)));
    notify(`${a.locked ? 'Đã mở khóa' : 'Đã tạm khóa'} ${a.phone}.`);
  };
  return (
    <>
      <PageHead title="Thao tác Quản lý tài khoản" sub="Cấp mới, phân quyền và tạm khóa/mở khóa tài khoản Admin, Manager, Staff, Caregiver và Family">
        <Button variant="primary" icon="person_add" className="lg" onClick={() => setModal({ title: 'Cấp tài khoản mới', content: <NewAccount /> })}>Cấp tài khoản mới</Button>
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2>Danh sách tài khoản hệ thống</h2>
          <Tabs value={tab} onChange={setTab} items={[['all', `Tất cả (${213 + accounts.length})`], ['Manager', 'Manager'], ['Staff', 'Staff'], ['Caregiver', 'Caregiver'], ['Family', 'Family']]} />
        </div>
        <Table head={['Số điện thoại tài khoản', 'Vai trò', 'Đăng nhập gần nhất', 'Trạng thái', 'Thao tác']}>
          {list.map((a) => (
            <tr key={a.phone}>
              <td><b>{a.phone}</b></td>
              <td>{a.role}</td>
              <td>{a.last}</td>
              <td><Badge tone={a.locked ? 'red' : 'green'}>{a.locked ? 'Tạm khóa' : 'Hoạt động'}</Badge></td>
              <td className="right">
                {a.fixed ? <small className="strong">Mặc định</small> : <button type="button" className="link" onClick={() => toggle(a)}>{a.locked ? 'Mở khóa' : 'Tạm khóa'}</button>}
              </td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}

export function Maintenance() {
  const { notify, match } = useStore();
  const [logs, setLogs] = useState([
    ['Hôm nay, 02:00', 'Database & Web Gateway', 'Sao lưu tự động hằng ngày', 'Thành công'],
    ['Hôm qua, 23:15', 'Smartwatch AI Voice API', 'Cập nhật mô hình giọng nói v2.4', 'Ổn định'],
  ]);
  const run = (service, action) => {
    const time = new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
    setLogs((l) => [[`Hôm nay, ${time}`, service, action, 'Đã gửi yêu cầu'], ...l]);
    notify(`${action}: ${service} (mô phỏng)`);
  };
  const apis = [
    ['Camera AI Vision API', '99.98% Uptime', 'Độ trễ: 42 ms · 119 luồng trực tuyến'],
    ['Smartwatch AI Voice API', '99.95% Uptime', 'Độ trễ: 68 ms · Nhắc lịch & Tâm sự'],
    ['Database & Web Gateway', 'Ổn định', 'Sao lưu tự động 02:00 hàng ngày'],
  ];
  return (
    <>
      <PageHead title="Thao tác Bảo trì Server & Cụm API AI" sub="Kiểm tra sức khỏe dịch vụ, khởi động lại node API AI và sao lưu cơ sở dữ liệu nền tảng">
        <Button variant="primary" icon="build" className="lg" onClick={() => run('Toàn bộ hệ thống', 'Kiểm tra Server & API')}>Kiểm tra Server & API</Button>
      </PageHead>
      <div className="grid-3">
        {apis.map(([name, badge, text], i) => (
          <section className="card api" key={name}>
            <div className="row between"><b>{name}</b><Badge tone="green">{badge}</Badge></div>
            <p>{text}</p>
            <div className="card-actions">
              {i < 2 ? (
                <>
                  <Button className="grow pill-btn" onClick={() => run(name, 'Khởi động lại')}>Khởi động lại</Button>
                  <Button variant="warn" className="pill-btn" onClick={() => run(name, 'Bảo trì')}>Bảo trì</Button>
                </>
              ) : <Button variant="primary" className="grow pill-btn" onClick={() => run(name, 'Sao lưu ngay')}>Sao lưu ngay</Button>}
            </div>
          </section>
        ))}
      </div>
      <div className="card flush">
        <div className="card-head pad"><h2>Nhật ký bảo trì gần đây</h2><small className="strong">Đồng bộ thời gian thực</small></div>
        <Table head={['Thời gian', 'Dịch vụ', 'Thao tác', 'Kết quả']}>
          {logs.filter((l) => match(...l)).map((l, i) => (
            <tr key={logs.length - i}><td>{l[0]}</td><td><b>{l[1]}</b></td><td>{l[2]}</td><td><Badge tone="green">{l[3]}</Badge></td></tr>
          ))}
        </Table>
      </div>
    </>
  );
}

export function AiFeedback() {
  const { aiFb, setAiFb, match, notify } = useStore();
  const [tab, setTab] = useState('all');
  const list = aiFb.filter((f) => (tab === 'all' || f.kind === tab) && match(f.title, f.from, f.text));
  return (
    <>
      <PageHead title="Thao tác Ghi nhận Feedback về AI" sub="Tiếp nhận đánh giá về Đồng hồ AI, Camera AI và Nhận diện giọng nói AI để tối ưu mô hình">
        <Tabs value={tab} onChange={setTab} items={[['all', `Tất cả (${aiFb.length})`], ['Đồng hồ AI', 'Đồng hồ AI'], ['Camera AI', 'Camera AI'], ['Giọng nói AI', 'Giọng nói AI']]} />
      </PageHead>
      <div className="grid-2 start">
        {list.map((f) => (
          <article className="card feedback" key={f.id}>
            <div className="row between"><b>{f.title}</b><Badge tone={f.done ? 'green' : 'orange'}>{f.done ? 'Đã ghi nhận' : 'Chờ ghi nhận'}</Badge></div>
            <p>"{f.text}"</p>
            <small>{f.from}</small>
            <div className="card-actions">
              {f.done ? <b className="ok-text saved">Đã lưu báo cáo AI</b> : (
                <Button variant="primary" onClick={() => { setAiFb(aiFb.map((x) => (x.id === f.id ? { ...x, done: true } : x))); notify('Đã ghi nhận phản hồi.'); }}>{f.action}</Button>
              )}
            </div>
          </article>
        ))}
      </div>
    </>
  );
}

const defaults = { name: 'CareNest — Cổng Quản trị & Trực Camera', lang: 'Tiếng Việt (UTC+07:00)', refresh: true, maintain: false, fall: true, family: true, auto: true, threshold: '88% (Khuyên dùng)', twoFa: true, log: true, timeout: '60 phút' };

function loadSettings() {
  try { return { ...defaults, ...JSON.parse(localStorage.getItem('carenest.settings')) }; } catch { return defaults; }
}

export function Settings() {
  const { notify, match } = useStore();
  const [s, setS] = useState(loadSettings);
  const set = (k, v) => setS((x) => ({ ...x, [k]: v }));
  const save = () => {
    try { localStorage.setItem('carenest.settings', JSON.stringify(s)); notify('Đã lưu cấu hình trên trình duyệt.'); }
    catch { notify('Trình duyệt không cho phép lưu cấu hình.'); }
  };
  const row = (k, title, text, options) => match(title, text) && (
    <div className="setting" key={k}>
      <div><b>{title}</b><small>{text}</small></div>
      {options
        ? <select value={s[k]} onChange={(e) => set(k, e.target.value)} aria-label={title}>{options.map((o) => <option key={o}>{o}</option>)}</select>
        : <button type="button" role="switch" aria-checked={s[k]} aria-label={title} className={`switch ${s[k] ? 'on' : ''}`} onClick={() => set(k, !s[k])} />}
    </div>
  );

  return (
    <>
      <PageHead title="Cài đặt Web & Hệ thống" sub="Cấu hình cổng vận hành Web, luồng cảnh báo Camera AI, bảo mật truy cập và sao lưu dữ liệu">
        <Button variant="primary" icon="save" className="lg" onClick={save}>Lưu cấu hình</Button>
      </PageHead>
      <div className="settings-grid">
        <div className="stack">
          <section className="card">
            <div className="card-head"><h2><Icon name="language" size={20} />Cấu hình chung cổng Web</h2></div>
            <div className="grid-2 form">
              <label>Tên hiển thị cổng Web<input value={s.name} onChange={(e) => set('name', e.target.value)} /></label>
              <label>Ngôn ngữ & Múi giờ mặc định<select value={s.lang} onChange={(e) => set('lang', e.target.value)}><option>Tiếng Việt (UTC+07:00)</option><option>English (UTC+07:00)</option></select></label>
            </div>
            {row('refresh', 'Tự động làm mới màn hình trực Camera Staff', 'Đồng bộ trạng thái Camera AI và cảnh báo SOS mỗi 15 giây')}
            {row('maintain', 'Chế độ bảo trì cổng Web', 'Hiển thị thông báo bảo trì cho Staff & Manager khi nâng cấp hệ thống')}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="smart_toy" size={20} />Luồng Cảnh báo AI & Điều phối tự động</h2><Badge tone="green">API AI đang kết nối</Badge></div>
            {row('fall', 'Đẩy cảnh báo té ngã / đột quỵ về trạm Staff', 'Phát âm thanh cảnh báo và mở luồng Camera AI ngay lập tức khi phát hiện sự cố')}
            {row('family', 'Gửi cảnh báo song song về App Family Member', 'Thông báo tức thì tới điện thoại người thân khi Đồng hồ hoặc Camera AI báo khẩn')}
            {row('auto', 'Tự động phân công ca Caregiver dịch vụ ngoài', 'Hệ thống tự chia ca tắm rửa, dọn dẹp theo khu vực; Manager chỉ theo dõi trạng thái')}
            {row('threshold', 'Ngưỡng độ tin cậy tối thiểu của Camera AI', 'Giảm báo động giả trước khi gửi cảnh báo về Web', ['80%', '88% (Khuyên dùng)', '95%'])}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="verified_user" size={20} />Bảo mật & Quyền riêng tư Web</h2></div>
            {row('twoFa', 'Xác thực 2 bước (2FA) cho Admin & Manager', 'Yêu cầu mã OTP khi đăng nhập từ thiết bị lạ')}
            {row('log', 'Ghi nhật ký xem Camera gia đình', 'Lưu lại mã Staff và thời gian mở luồng Camera để kiểm soát bảo mật')}
            {row('timeout', 'Thời gian tự động đăng xuất khi không thao tác', 'Áp dụng cho phiên làm việc trên trình duyệt Web', ['15 phút', '30 phút', '60 phút'])}
          </section>
        </div>
        <div className="stack">
          <section className="card side-card">
            <div className="row"><span className="avatar teal" style={{ width: 48, height: 48 }}>A</span><div><h2>Trần Quốc Việt</h2><small>Admin · 0901 000 111</small></div></div>
            <div className="info-box">
              <div className="row between"><span>Quyền hạn</span><b className="primary-text">Toàn quyền hệ thống</b></div>
              <div className="row between"><span>Đăng nhập gần nhất</span><b>Hôm nay, 08:15</b></div>
            </div>
            <Button variant="outline" className="block big" onClick={() => notify('Chức năng đổi mật khẩu cần API backend.')}>Đổi mật khẩu Admin</Button>
          </section>
          <section className="card side-card">
            <div className="row between"><h2>Sao lưu dữ liệu</h2><Badge tone="green">Tự động</Badge></div>
            <p>Lịch sao lưu hàng ngày lúc 02:00 sáng cho hồ sơ gia đình, lịch sử cảnh báo và nhật ký.</p>
            <small className="strong dark">Bản gần nhất: Hôm nay, 02:00 (Thành công)</small>
            <Button variant="tint" className="block big" onClick={() => notify('Đã yêu cầu tạo bản sao lưu (mô phỏng).')}>Tạo bản sao lưu ngay</Button>
          </section>
          <section className="card side-card danger-zone">
            <h2 className="danger-text"><Icon name="warning" size={20} />Tác vụ hệ thống</h2>
            <small>Làm mới bộ nhớ đệm hoặc khởi động lại dịch vụ Web khi cập nhật cấu hình mới.</small>
            <Button className="block big" onClick={() => notify('Đã xóa bộ nhớ đệm (mô phỏng).')}>Xóa bộ nhớ đệm Web</Button>
            <Button variant="danger-soft" className="block big" onClick={() => window.confirm('Khởi động lại cổng Web?') && notify('Đã gửi lệnh khởi động lại (mô phỏng).')}>Khởi động lại cổng Web</Button>
          </section>
        </div>
      </div>
    </>
  );
}
