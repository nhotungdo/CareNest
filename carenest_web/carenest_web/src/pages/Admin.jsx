import { useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

const roleLabel = {
  ADMIN: 'Admin',
  MANAGER: 'Manager',
  STAFF: 'Staff trực camera',
  CAREGIVER: 'Caregiver',
  FAMILY_MEMBER: 'Family Member',
};

const moduleLabel = {
  WEB_PORTAL: 'Web Portal & Gateway',
  STREAM_SERVER: 'Camera AI Stream Server',
  AI_ENGINE: 'AI Companion & Voice Engine',
  DATABASE: 'MySQL Database',
};

const maintenanceTone = {
  COMPLETED: 'green',
  IN_PROGRESS: 'orange',
  SCHEDULED: 'blue',
};

function formatDateTime(iso) {
  if (!iso) return 'Vừa thực hiện';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit', year: 'numeric' });
}

export function AdminHome() {
  const { accounts, feedbacks, maintenances } = useStore();
  const countBy = (type) => accounts.filter((a) => a.accountType === type).length;
  const newFb = feedbacks.filter((f) => f.status === 'NEW').length;
  const latestMaint = maintenances[0];

  return (
    <Overview
      tag="Tổng quan quản trị Admin"
      tagTone="purple"
      title="Thống kê nền tảng & Hạ tầng thực tế"
      text="Dữ liệu trên màn hình Admin đồng bộ trực tiếp với CareNest Backend (admins, staffs, managers, caregivers, family_members, server_maintenances, feedbacks)."
      side={['Nhật ký bảo trì', `${maintenances.length} bản ghi`, latestMaint ? latestMaint.actionTitle : 'Hệ thống sẵn sàng', 'ok-text']}
      stats={[
        ['Tổng tài khoản', accounts.length, '5 nhóm phân quyền', 'manage_accounts', 'teal', '', 'ok-text'],
        ['Tác vụ bảo trì', maintenances.length, latestMaint ? formatDateTime(latestMaint.performedAt) : 'Chưa có log', 'dns', 'green', 'ok-text'],
        ['Cụm API AI', '3 / 3', 'Gemini · Speech · Backend', 'smart_toy', 'purple', '', 'ok-text'],
        ['Feedback AI & System', feedbacks.length, `${newFb} phản hồi chờ ghi nhận`, 'reviews', 'orange', newFb > 0 ? 'warn-text' : 'ok-text'],
      ]}
      panels={[
        {
          title: 'Thống kê Tài khoản',
          icon: 'manage_accounts',
          badge: `${accounts.length} TK`,
          tone: 'teal',
          to: '/admin/accounts',
          link: 'Mở Quản lý tài khoản',
          rows: [
            ['Admin & Manager', `${countBy('ADMIN')} Admin · ${countBy('MANAGER')} Manager`],
            ['Staff & Caregiver', `${countBy('STAFF')} Staff · ${countBy('CAREGIVER')} Caregiver`],
            ['Tài khoản Family', `${countBy('FAMILY_MEMBER')} tài khoản`, 'ok-text'],
          ],
        },
        {
          title: 'Server & API',
          icon: 'dns',
          badge: `${maintenances.length} log`,
          tone: 'green',
          to: '/admin/maintenance',
          link: 'Mở Bảo trì Server & API',
          rows: [
            ['AI Engine Logs', `${maintenances.filter((m) => m.serverModule === 'AI_ENGINE').length} bản ghi`, 'ok-text'],
            ['Stream Server Logs', `${maintenances.filter((m) => m.serverModule === 'STREAM_SERVER').length} bản ghi`, 'ok-text'],
            ['Database & Web', `${maintenances.filter((m) => m.serverModule === 'DATABASE' || m.serverModule === 'WEB_PORTAL').length} bản ghi`, 'ok-text'],
          ],
        },
        {
          title: 'Feedback AI & Hệ thống',
          icon: 'reviews',
          badge: `${newFb} mới`,
          tone: newFb > 0 ? 'orange' : 'green',
          to: '/admin/feedback',
          link: 'Mở Ghi nhận Feedback AI',
          rows: [
            ['Phản hồi AI', `${feedbacks.filter((f) => f.category === 'AI').length} lượt`, 'ok-text'],
            ['Phản hồi Hệ thống', `${feedbacks.filter((f) => f.category === 'SYSTEM').length} lượt`, 'ok-text'],
            ['Chờ Admin ghi nhận', `${newFb} phản hồi mới`, newFb > 0 ? 'warn-text' : 'ok-text'],
          ],
        },
      ]}
    />
  );
}

export function Accounts() {
  const { accounts, toggleAccountStatus, loading, match, notify, setModal } = useStore();
  const [tab, setTab] = useState('all');
  const [busyKey, setBusyKey] = useState('');

  const list = accounts.filter(
    (a) => (tab === 'all' || a.accountType === tab) && match(a.identifier, a.fullName, a.accountType),
  );

  const toggle = async (a) => {
    const key = `${a.accountType}-${a.id}`;
    setBusyKey(key);
    try {
      await toggleAccountStatus(a);
    } catch (err) {
      notify(err.message || 'Không thể cập nhật trạng thái tài khoản.');
    } finally {
      setBusyKey('');
    }
  };

  return (
    <>
      <PageHead
        title="Thao tác Quản lý tài khoản"
        sub="Xem danh sách toàn bộ tài khoản (Phone-Only) theo phân quyền và tạm khóa/mở khóa trực tiếp trên MySQL"
      >
        <Button
          variant="outline"
          icon="info"
          className="lg"
          onClick={() =>
            setModal({
              title: 'Quy tắc cấp tài khoản',
              rows: [
                ['Định danh duy nhất', 'Số điện thoại (Phone-Only) trên toàn bộ 5 vai trò'],
                ['Family & Caregiver', 'Đăng ký qua /api/v1/auth/register (Mobile App)'],
                ['Manager & Staff', 'Tạo qua quản trị nội bộ hoặc /manager/staffs'],
                ['Khóa / Mở khóa', 'Cập nhật trực tiếp cột account_status vào MySQL'],
              ],
            })
          }
        >
          Quy tắc phân quyền
        </Button>
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2>Danh sách tài khoản hệ thống</h2>
          <Tabs
            value={tab}
            onChange={setTab}
            items={[
              ['all', `Tất cả (${accounts.length})`],
              ['MANAGER', 'Manager'],
              ['STAFF', 'Staff'],
              ['CAREGIVER', 'Caregiver'],
              ['FAMILY_MEMBER', 'Family'],
            ]}
          />
        </div>
        <Table
          head={['Họ tên & Số điện thoại', 'Vai trò', 'Ngày tạo', 'Trạng thái', 'Thao tác']}
          empty={loading ? 'Đang tải danh sách tài khoản...' : 'Không tìm thấy tài khoản phù hợp.'}
        >
          {list.map((a) => {
            const key = `${a.accountType}-${a.id}`;
            const isLocked = a.status === 'LOCKED' || a.status === 'INACTIVE';
            const isAdmin = a.accountType === 'ADMIN';
            return (
              <tr key={key}>
                <td>
                  <b>{a.fullName}</b>
                  <small>{a.identifier}</small>
                </td>
                <td><Badge tone={isAdmin ? 'purple' : 'teal'}>{roleLabel[a.accountType] || a.accountType}</Badge></td>
                <td>{formatDateTime(a.createdAt)}</td>
                <td><Badge tone={isLocked ? 'red' : 'green'}>{isLocked ? 'Tạm khóa' : 'Hoạt động'}</Badge></td>
                <td className="right">
                  {isAdmin ? (
                    <small className="strong">Mặc định</small>
                  ) : (
                    <button
                      type="button"
                      className="link"
                      disabled={busyKey === key}
                      onClick={() => toggle(a)}
                    >
                      {busyKey === key ? 'Đang lưu...' : isLocked ? 'Mở khóa' : 'Tạm khóa'}
                    </button>
                  )}
                </td>
              </tr>
            );
          })}
        </Table>
      </div>
    </>
  );
}

export function Maintenance() {
  const { maintenances, runMaintenance, notify, match } = useStore();
  const [busy, setBusy] = useState('');

  const trigger = async (serverModule, actionTitle, status = 'COMPLETED', technicalLog = '') => {
    const key = `${serverModule}-${actionTitle}`;
    setBusy(key);
    try {
      await runMaintenance({ serverModule, actionTitle, status, technicalLog });
    } catch (err) {
      notify(err.message || 'Không thể ghi nhận tác vụ bảo trì.');
    } finally {
      setBusy('');
    }
  };

  const apis = [
    {
      module: 'STREAM_SERVER',
      name: 'Camera AI Stream Server',
      badge: 'Online',
      text: 'Luồng Camera gia đình & phát hiện té ngã',
      actions: [
        ['Khởi động lại Camera Node', 'COMPLETED', 'Restart stream node triggered from Admin portal'],
        ['Bảo trì định kỳ Camera', 'SCHEDULED', 'Scheduled maintenance window for Stream Server'],
      ],
    },
    {
      module: 'AI_ENGINE',
      name: 'AI Companion & Voice Engine',
      badge: 'Online',
      text: 'Gemini LLM + Google Cloud STT/TTS cho Smartwatch',
      actions: [
        ['Kiểm tra AI Voice Pipeline', 'COMPLETED', 'Verified Gemini + Speech endpoints latency'],
        ['Chế độ bảo trì AI', 'IN_PROGRESS', 'AI model maintenance flag toggled from Web Admin'],
      ],
    },
    {
      module: 'DATABASE',
      name: 'MySQL Database & Gateway',
      badge: 'Ổn định',
      text: 'Cơ sở dữ liệu elder_care_db (26 bảng)',
      actions: [['Sao lưu & Kiểm tra Schema', 'COMPLETED', 'Manual database integrity backup logged']],
    },
  ];

  const logs = maintenances.filter((l) => match(l.serverModule, l.actionTitle, l.status, l.technicalLog));

  return (
    <>
      <PageHead
        title="Thao tác Bảo trì Server & Cụm API AI"
        sub="Ghi nhận kiểm tra sức khỏe dịch vụ, khởi động lại module và lưu nhật ký trực tiếp vào bảng server_maintenances"
      >
        <Button
          variant="primary"
          icon="build"
          className="lg"
          disabled={Boolean(busy)}
          onClick={() =>
            trigger('WEB_PORTAL', 'Kiểm tra toàn bộ hệ thống & API', 'COMPLETED', 'Full health check from Admin Portal')
          }
        >
          {busy ? 'Đang ghi nhận...' : 'Kiểm tra Server & API'}
        </Button>
      </PageHead>

      <div className="grid-3">
        {apis.map((api) => (
          <section className="card api" key={api.module}>
            <div className="row between"><b>{api.name}</b><Badge tone="green">{api.badge}</Badge></div>
            <p>{api.text}</p>
            <div className="card-actions">
              {api.actions.map(([title, st, logText], idx) => (
                <Button
                  key={title}
                  variant={api.actions.length === 1 ? 'primary' : idx === 1 ? 'warn' : 'soft'}
                  className={idx === 0 ? 'grow pill-btn' : 'pill-btn'}
                  disabled={Boolean(busy)}
                  onClick={() => trigger(api.module, title, st, logText)}
                >
                  {idx === 0 && api.actions.length > 1 ? 'Kiểm tra / Restart' : idx === 1 ? 'Bảo trì' : 'Sao lưu ngay'}
                </Button>
              ))}
            </div>
          </section>
        ))}
      </div>

      <div className="card flush">
        <div className="card-head pad">
          <h2>Nhật ký bảo trì gần đây ({logs.length})</h2>
          <small className="strong">Đồng bộ MySQL</small>
        </div>
        <Table head={['Thời gian', 'Module Server', 'Thao tác', 'Trạng thái']}>
          {logs.map((l) => (
            <tr key={l.id}>
              <td>{formatDateTime(l.performedAt)}</td>
              <td><b>{moduleLabel[l.serverModule] || l.serverModule}</b></td>
              <td>
                {l.actionTitle}
                {l.technicalLog && <small>{l.technicalLog}</small>}
              </td>
              <td><Badge tone={maintenanceTone[l.status] || 'green'}>{l.status}</Badge></td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}

export function AiFeedback() {
  const { feedbacks, acknowledgeFb, match, notify } = useStore();
  const [tab, setTab] = useState('all');
  const [busyId, setBusyId] = useState(null);

  const list = feedbacks.filter(
    (f) => (tab === 'all' || f.category === tab) && match(f.category, f.senderType, f.content, f.status),
  );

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
        title="Thao tác Ghi nhận Feedback về AI & Hệ thống"
        sub="Tiếp nhận đánh giá về Đồng hồ AI, Camera AI và Hạ tầng hệ thống từ bảng feedbacks"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${feedbacks.length})`],
            ['AI', `AI (${feedbacks.filter((f) => f.category === 'AI').length})`],
            ['SYSTEM', `Hệ thống (${feedbacks.filter((f) => f.category === 'SYSTEM').length})`],
          ]}
        />
      </PageHead>
      {!list.length && <div className="card empty">Chưa có phản hồi AI / Hệ thống nào trong CSDL.</div>}
      <div className="grid-2 start">
        {list.map((f) => {
          const isDone = f.status !== 'NEW';
          return (
            <article className="card feedback" key={f.id}>
              <div className="row between">
                <b>Feedback · {f.category}</b>
                <Badge tone={isDone ? 'green' : 'orange'}>{isDone ? `Đã ghi nhận (${f.status})` : 'Chờ ghi nhận'}</Badge>
              </div>
              <p>"{f.content}"</p>
              <small>Người gửi: {f.senderType} · {formatDateTime(f.createdAt)}</small>
              <div className="card-actions">
                {isDone ? (
                  <b className="ok-text saved">Đã lưu trạng thái {f.status}</b>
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

const defaults = {
  name: 'CareNest — Cổng Quản trị & Trực Camera',
  lang: 'Tiếng Việt (UTC+07:00)',
  refresh: true,
  maintain: false,
  fall: true,
  family: true,
  auto: true,
  threshold: '88% (Khuyên dùng)',
  twoFa: true,
  log: true,
  timeout: '60 phút',
};

function loadSettings() {
  try { return { ...defaults, ...JSON.parse(localStorage.getItem('carenest.settings')) }; } catch { return defaults; }
}

export function Settings() {
  const { authSession, session, notify, match } = useStore();
  const [s, setS] = useState(loadSettings);
  const user = session?.user || {};
  const adminPhone = authSession?.phone || user.phone || '0901000111';
  const set = (k, v) => setS((x) => ({ ...x, [k]: v }));
  const save = () => {
    try { localStorage.setItem('carenest.settings', JSON.stringify(s)); notify('Đã lưu cấu hình giao diện trên trình duyệt.'); }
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
      <PageHead title="Cài đặt Web & Hệ thống" sub="Cấu hình cổng vận hành Web và thông tin phiên quản trị hiện tại">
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
            {row('refresh', 'Tự động làm mới màn hình trực Camera Staff', 'Đồng bộ trạng thái Camera AI và cảnh báo SOS')}
            {row('maintain', 'Chế độ bảo trì cổng Web', 'Hiển thị thông báo bảo trì khi nâng cấp hệ thống')}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="smart_toy" size={20} />Luồng Cảnh báo AI & Điều phối</h2><Badge tone="green">API Backend đang kết nối</Badge></div>
            {row('fall', 'Đẩy cảnh báo té ngã / đột quỵ về trạm Staff', 'Hiển thị luồng SOS ngay khi phát hiện sự cố')}
            {row('family', 'Gửi cảnh báo song song về App Family Member', 'Đồng bộ tới người thân khi Đồng hồ hoặc Camera AI báo khẩn')}
            {row('auto', 'Tự động phân công ca Caregiver dịch vụ ngoài', 'Tự động chia ca theo khu vực')}
            {row('threshold', 'Ngưỡng độ tin cậy tối thiểu của Camera AI', 'Giảm báo động giả trước khi gửi cảnh báo', ['80%', '88% (Khuyên dùng)', '95%'])}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="verified_user" size={20} />Bảo mật & Quyền riêng tư Web</h2></div>
            {row('twoFa', 'Xác thực 2 bước (2FA) cho Admin & Manager', 'Yêu cầu mã OTP khi đăng nhập từ thiết bị lạ')}
            {row('log', 'Ghi nhật ký xem Camera gia đình', 'Lưu lại mã Staff và thời gian mở luồng Camera')}
            {row('timeout', 'Thời gian tự động đăng xuất khi không thao tác', 'Áp dụng cho phiên làm việc trên Web', ['15 phút', '30 phút', '60 phút'])}
          </section>
        </div>
        <div className="stack">
          <section className="card side-card">
            <div className="row">
              <span className="avatar teal" style={{ width: 48, height: 48 }}>
                {(user.fullName || 'A').charAt(0).toUpperCase()}
              </span>
              <div>
                <h2>{user.fullName || 'Quản trị viên'}</h2>
                <small>Admin · {adminPhone}</small>
              </div>
            </div>
            <div className="info-box">
              <div className="row between"><span>Số điện thoại</span><b>{adminPhone}</b></div>
              <div className="row between"><span>Trạng thái</span><b className="ok-text">{user.status || 'ACTIVE'}</b></div>
            </div>
          </section>
        </div>
      </div>
    </>
  );
}
