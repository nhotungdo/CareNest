import { useCallback, useEffect, useState } from 'react';
import {
  createAdminAccount,
  fetchRolesPermissions,
  listAdminAccounts,
  updateAdminAccount,
  updateAdminAccountStatus,
} from '../api.js';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

const ROLE_LABELS = {
  ADMIN: 'Admin',
  MANAGER: 'Manager',
  STAFF: 'Staff trực camera',
  CAREGIVER: 'Người chăm sóc',
  FAMILY_MEMBER: 'Thành viên gia đình',
  ELDER: 'Người cao tuổi (Độc lập)',
};

const ROLE_TONES = {
  ADMIN: 'purple',
  MANAGER: 'blue',
  STAFF: 'teal',
  CAREGIVER: 'orange',
  FAMILY_MEMBER: 'green',
  ELDER: 'green',
};

const SHIFT_LABELS = {
  MORNING: 'Ca sáng (06:00–14:00)',
  AFTERNOON: 'Ca chiều (14:00–22:00)',
  NIGHT: 'Ca tối (22:00–06:00)',
};

const STATIC_MATRIX_FALLBACK = [
  {
    role: 'ADMIN',
    displayName: 'Admin · Quản trị hệ thống',
    portal: 'Web Portal',
    summary: 'Quản lý toàn bộ tài khoản 5 vai trò, bảo trì Server & API AI, tiếp nhận Feedback hệ thống/AI.',
    allowedPermissions: [
      'Tạo, chỉnh sửa, khóa/mở khóa tài khoản 5 vai trò (UC-43)',
      'Xem ma trận phân quyền hệ thống',
      'Bảo trì Server & Cụm API AI',
      'Tiếp nhận Feedback về AI & Hệ thống',
    ],
    restrictedPermissions: [
      'Không tự ý truy cập luồng Camera riêng tư của hộ gia đình',
      'Không tạo/chỉnh sửa hồ sơ y tế người cao tuổi',
    ],
  },
  {
    role: 'MANAGER',
    displayName: 'Manager · Duyệt & Phân công',
    portal: 'Web Portal',
    summary: 'Quản lý hồ sơ chung, phê duyệt hồ sơ Người chăm sóc, phân công Staff trực camera và cập nhật SĐT liên hệ khẩn cấp.',
    allowedPermissions: [
      'Xem danh sách hồ sơ chung Gia đình, Staff, Người chăm sóc (UC-05)',
      'Cập nhật SĐT khẩn cấp (Emergency Contact) & gán Staff trực camera',
      'Phê duyệt hồ sơ tuyển dụng Người chăm sóc',
      'Tiếp nhận Feedback về chất lượng Người chăm sóc',
    ],
    restrictedPermissions: [
      'Không tạo mới hồ sơ Người cao tuổi (do Người cao tuổi / Gia đình tạo trên Mobile)',
      'Không cấp tài khoản hệ thống cấp cao (do Admin cấp)',
    ],
  },
  {
    role: 'STAFF',
    displayName: 'Staff · Trực Camera',
    portal: 'Web Portal',
    summary: 'Chuyên trách giám sát Camera & Đồng hồ AI, xác minh cảnh báo sự cố và gọi SĐT khẩn cấp đã lưu.',
    allowedPermissions: [
      'Giám sát luồng Camera & Cảnh báo SOS từ Đồng hồ AI theo ca trực',
      'Ghi nhận xử lý sự cố an toàn',
      'Xem chỉ đọc thông tin y tế khẩn & gọi SĐT khẩn cấp đã lưu (UC-05)',
    ],
    restrictedPermissions: [
      'Không tạo, chỉnh sửa hay xóa bất kỳ hồ sơ Người cao tuổi hoặc Người chăm sóc nào',
      'Không truy cập hồ sơ ngoài danh sách hộ gia đình được phân công',
    ],
  },
  {
    role: 'FAMILY_MEMBER',
    displayName: 'Người cao tuổi / Gia đình',
    portal: 'Mobile App',
    summary: 'Người cao tuổi tự đăng ký chăm sóc (có thể thêm thành viên gia đình hoặc không), tạo & sửa hồ sơ và SĐT khẩn cấp.',
    allowedPermissions: [
      'Người cao tuổi tự đăng ký tài khoản chăm sóc + tùy chọn thêm thành viên gia đình (UC-01)',
      'Tạo mới & chỉnh sửa hồ sơ Người cao tuổi và SĐT khẩn cấp (UC-05)',
      'Theo dõi chỉ số sinh tồn, cảnh báo và đặt lịch Caregiver',
    ],
    restrictedPermissions: [
      'Không truy cập cổng quản trị Web',
      'Không xem hồ sơ của hộ gia đình khác',
    ],
  },
  {
    role: 'CAREGIVER',
    displayName: 'Caregiver · Đối tác Người chăm sóc',
    portal: 'Mobile App',
    summary: 'Đăng ký tài khoản Người chăm sóc trên Mobile (Bước 1: Tài khoản & SĐT 10 số; Bước 2: Nộp hồ sơ để Manager xét duyệt).',
    allowedPermissions: [
      'Đăng ký tài khoản, SĐT 10 số và mật khẩu Người chăm sóc (UC-01)',
      'Nộp hồ sơ kỹ năng & giấy tờ để Manager xét duyệt (UC-06 / UC-07)',
      'Nhận và thực hiện yêu cầu dịch vụ chăm sóc tại nhà',
    ],
    restrictedPermissions: [
      'Không truy cập cổng quản trị Web hoặc Camera giám sát gia đình',
      'Không tạo/chỉnh sửa hồ sơ Người cao tuổi',
    ],
  },
];

export function AdminHome() {
  const { accounts, aiFb } = useStore();
  const [totalAccounts, setTotalAccounts] = useState(0);

  useEffect(() => {
    listAdminAccounts({ page: 0, size: 1 })
      .then((res) => setTotalAccounts(res?.totalElements || 0))
      .catch(() => setTotalAccounts(0));
  }, []);

  const fb = aiFb.filter((f) => !f.done).length;
  const displayTotal = totalAccounts || accounts.length + 213;

  return (
    <Overview
      tag="Tổng quan quản trị Admin"
      tagTone="purple"
      title="Mô tả hệ thống & Thống kê nền tảng"
      text="Admin chịu trách nhiệm quản lý phân quyền toàn bộ tài khoản trên nền tảng Web & Mobile (Admin, Manager, Staff trực camera, Caregiver, Family), bảo trì Server cùng các cụm API AI và tiếp nhận phản hồi của người dùng về chất lượng sản phẩm AI."
      side={['Tình trạng hạ tầng', '99.97% Uptime', 'Sao lưu tự động 02:00', '']}
      stats={[
        ['Tổng tài khoản', displayTotal, '5 nhóm vai trò hệ thống', 'manage_accounts', 'teal', '', 'ok-text'],
        ['Uptime Server & AI', '99.97%', '30 ngày gần nhất', 'dns', 'green', 'ok-text'],
        ['Cụm API AI', '3 / 3', 'Độ trễ < 70 ms', 'smart_toy', 'purple', '', 'ok-text'],
        ['Feedback về AI', fb + 10, 'Đồng hồ & Camera AI', 'reviews', 'orange', 'warn-text'],
      ]}
      panels={[
        {
          title: 'Quản lý tài khoản',
          icon: 'manage_accounts',
          badge: `${displayTotal} TK`,
          tone: 'teal',
          to: '/admin/accounts',
          link: 'Mở thao tác Quản lý tài khoản',
          rows: [
            ['Admin & Manager', '8 tài khoản'],
            ['Staff & Caregiver', '86 tài khoản'],
            ['Family Member', '124 tài khoản'],
          ],
        },
        {
          title: 'Server & API',
          icon: 'dns',
          badge: '3/3 Online',
          tone: 'green',
          to: '/admin/maintenance',
          link: 'Mở thao tác Bảo trì Server & API',
          rows: [
            ['Camera AI Vision', '99.98% · 42ms', 'ok-text'],
            ['Smartwatch AI Voice', '99.95% · 68ms', 'ok-text'],
            ['Database & Gateway', 'Ổn định · 18ms', 'ok-text'],
          ],
        },
        {
          title: 'Feedback về AI',
          icon: 'reviews',
          badge: `${fb + 10} mới`,
          tone: 'orange',
          to: '/admin/feedback',
          link: 'Mở thao tác Ghi nhận Feedback AI',
          rows: [
            ['Đồng hồ AI', '4.9 ★ · 5 lượt', 'ok-text'],
            ['Camera AI', '4.8 ★ · 4 lượt', 'ok-text'],
            ['Giọng nói AI', '4.2 ★ · 3 góp ý', 'warn-text'],
          ],
        },
      ]}
    />
  );
}

function CreateAccountModal({ onCreated }) {
  const { setModal, notify } = useStore();
  const [role, setRole] = useState('STAFF');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [password, setPassword] = useState('12345678');
  const [workShift, setWorkShift] = useState('MORNING');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const emailSupported = !['FAMILY_MEMBER', 'ELDER'].includes(role);
  const emailRequired = ['ADMIN', 'MANAGER', 'STAFF'].includes(role);
  const phoneRequired = ['MANAGER', 'STAFF', 'FAMILY_MEMBER', 'ELDER', 'CAREGIVER'].includes(role);

  const submit = async (e) => {
    e.preventDefault();
    const cleanedPhone = phone.trim();
    if (cleanedPhone && !/^0\d{9}$/.test(cleanedPhone)) {
      setError('Số điện thoại phải bắt đầu bằng số 0 và gồm đúng 10 chữ số.');
      return;
    }
    setError('');
    setSaving(true);
    try {
      const created = await createAdminAccount({
        role,
        fullName: fullName.trim(),
        email: emailSupported ? email.trim() || null : null,
        phone: cleanedPhone || null,
        password,
        workShift: role === 'STAFF' ? workShift : null,
      });
      setModal(null);
      notify(`Đã cấp tài khoản ${ROLE_LABELS[created.role]} cho ${created.fullName}.`);
      onCreated();
    } catch (err) {
      setError(err.message || 'Không thể tạo tài khoản.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      <label>
        Vai trò phân quyền
        <select value={role} onChange={(e) => setRole(e.target.value)}>
          <option value="STAFF">Staff trực camera</option>
          <option value="MANAGER">Manager</option>
          <option value="ADMIN">Admin</option>
          <option value="CAREGIVER">Người chăm sóc</option>
          <option value="FAMILY_MEMBER">Thành viên gia đình</option>
          <option value="ELDER">Người cao tuổi (Độc lập)</option>
        </select>
      </label>

      <label>
        Họ và tên *
        <input
          required
          value={fullName}
          onChange={(e) => setFullName(e.target.value)}
          placeholder="VD: Nguyễn Minh Tuấn"
        />
      </label>

      <div className={emailSupported ? 'grid-2' : ''}>
        {emailSupported && (
          <label>
            Gmail / Email {emailRequired ? '*' : '(tùy chọn)'}
            <input
              type="email"
              required={emailRequired}
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="ten@carenest.vn"
            />
          </label>
        )}
        <label>
          Số điện thoại (10 số) {phoneRequired ? '*' : '(tùy chọn)'}
          <input
            required={phoneRequired}
            inputMode="numeric"
            maxLength={10}
            value={phone}
            onChange={(e) => setPhone(e.target.value.replace(/\D/g, '').slice(0, 10))}
            placeholder="0912345678"
          />
        </label>
      </div>

      {role === 'STAFF' && (
        <label>
          Ca trực Camera
          <select value={workShift} onChange={(e) => setWorkShift(e.target.value)}>
            <option value="MORNING">Ca sáng (06:00 – 14:00)</option>
            <option value="AFTERNOON">Ca chiều (14:00 – 22:00)</option>
            <option value="NIGHT">Ca tối (22:00 – 06:00)</option>
          </select>
        </label>
      )}

      <label>
        Mật khẩu khởi tạo (tối thiểu 8 ký tự) *
        <input
          type="text"
          required
          minLength={8}
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
      </label>

      {error && <div className="form-msg">{error}</div>}
      <button type="submit" className="btn primary block big" disabled={saving}>
        {saving ? 'Đang lưu...' : 'Cấp tài khoản'}
      </button>
    </form>
  );
}

function EditAccountModal({ account, onUpdated }) {
  const { setModal, notify } = useStore();
  const [fullName, setFullName] = useState(account.fullName || '');
  const [email, setEmail] = useState(account.email || '');
  const [phone, setPhone] = useState(account.phone || '');
  const [workShift, setWorkShift] = useState(account.workShift || 'MORNING');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const emailSupported = !['FAMILY_MEMBER', 'ELDER'].includes(account.role);
  const emailRequired = ['ADMIN', 'MANAGER', 'STAFF'].includes(account.role);
  const phoneRequired = ['MANAGER', 'STAFF', 'FAMILY_MEMBER', 'ELDER', 'CAREGIVER'].includes(account.role);

  const submit = async (e) => {
    e.preventDefault();
    const cleanedPhone = phone.trim();
    if (cleanedPhone && !/^0\d{9}$/.test(cleanedPhone)) {
      setError('Số điện thoại phải bắt đầu bằng số 0 và gồm đúng 10 chữ số.');
      return;
    }
    setError('');
    setSaving(true);
    try {
      await updateAdminAccount(account.role, account.id, {
        fullName: fullName.trim(),
        email: emailSupported ? email.trim() || null : null,
        phone: cleanedPhone || null,
        workShift: account.role === 'STAFF' ? workShift : null,
      });
      setModal(null);
      notify(`Đã cập nhật tài khoản ${fullName}.`);
      onUpdated();
    } catch (err) {
      setError(err.message || 'Không thể cập nhật tài khoản.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      <div className="kv">
        <span>Vai trò</span>
        <b>{ROLE_LABELS[account.role] || account.role}</b>
      </div>
      <label>
        Họ và tên *
        <input required value={fullName} onChange={(e) => setFullName(e.target.value)} />
      </label>
      {emailSupported && (
        <label>
          Email {emailRequired ? '*' : '(tùy chọn)'}
          <input
            type="email"
            required={emailRequired}
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </label>
      )}
      <label>
        Số điện thoại (10 số) {phoneRequired ? '*' : '(tùy chọn)'}
        <input
          required={phoneRequired}
          inputMode="numeric"
          maxLength={10}
          value={phone}
          onChange={(e) => setPhone(e.target.value.replace(/\D/g, '').slice(0, 10))}
        />
      </label>
      {account.role === 'STAFF' && (
        <label>
          Ca trực Camera
          <select value={workShift} onChange={(e) => setWorkShift(e.target.value)}>
            <option value="MORNING">Ca sáng (06:00 – 14:00)</option>
            <option value="AFTERNOON">Ca chiều (14:00 – 22:00)</option>
            <option value="NIGHT">Ca tối (22:00 – 06:00)</option>
          </select>
        </label>
      )}
      {error && <div className="form-msg">{error}</div>}
      <button type="submit" className="btn primary block big" disabled={saving}>
        {saving ? 'Đang lưu...' : 'Lưu thay đổi'}
      </button>
    </form>
  );
}

function formatAccountMeta(a) {
  if (a.createdAt) {
    const d = new Date(a.createdAt);
    if (!Number.isNaN(d.getTime())) {
      return d.toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' });
    }
  }
  if (a.workShift) return SHIFT_LABELS[a.workShift] || a.workShift;
  return 'Hôm nay';
}

export function Accounts() {
  const { session, search, notify, setModal } = useStore();
  const [roleTab, setRoleTab] = useState('all');
  const [items, setItems] = useState([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [matrix, setMatrix] = useState(STATIC_MATRIX_FALLBACK);

  const loadAccounts = useCallback(async () => {
    if (roleTab === 'PERMISSIONS') return;
    setLoading(true);
    setError('');
    try {
      const data = await listAdminAccounts({
        role: roleTab === 'all' ? '' : roleTab,
        search,
        page: 0,
        size: 100,
      });
      setItems(data?.items || []);
      setTotal(data?.totalElements || 0);
    } catch (err) {
      setError(err.message || 'Không tải được danh sách tài khoản.');
    } finally {
      setLoading(false);
    }
  }, [roleTab, search]);

  useEffect(() => {
    loadAccounts();
  }, [loadAccounts]);

  useEffect(() => {
    if (roleTab === 'PERMISSIONS') {
      fetchRolesPermissions()
        .then((res) => {
          if (Array.isArray(res) && res.length) setMatrix(res);
        })
        .catch(() => {});
    }
  }, [roleTab]);

  const handleToggleLock = async (account) => {
    if (account.role === 'ADMIN' && account.id === session?.accountId) {
      notify('Không thể tự khóa tài khoản Admin đang đăng nhập.');
      return;
    }
    try {
      await updateAdminAccountStatus(account.role, account.id, !account.locked);
      notify(`${account.locked ? 'Đã mở khóa' : 'Đã tạm khóa'} tài khoản ${account.email || account.fullName}.`);
      loadAccounts();
    } catch (err) {
      notify(err.message || 'Thao tác khóa/mở khóa thất bại.');
    }
  };

  return (
    <>
      <PageHead
        title="Thao tác Quản lý tài khoản"
        sub="Cấp mới, phân quyền và tạm khóa/mở khóa tài khoản Admin, Manager, Staff, Caregiver và Family"
      >
        <Button
          variant="primary"
          icon="person_add"
          className="lg"
          onClick={() =>
            setModal({
              title: 'Cấp tài khoản mới',
              wide: true,
              content: <CreateAccountModal onCreated={loadAccounts} />,
            })
          }
        >
          Cấp tài khoản mới
        </Button>
      </PageHead>

      <div className="card flush">
        <div className="card-head pad">
          <h2>Danh sách tài khoản hệ thống</h2>
          <Tabs
            value={roleTab}
            onChange={setRoleTab}
            items={[
              ['all', `Tất cả (${total})`],
              ['ADMIN', 'Admin'],
              ['MANAGER', 'Manager'],
              ['STAFF', 'Staff'],
              ['CAREGIVER', 'Người chăm sóc'],
              ['FAMILY_MEMBER', 'Gia đình'],
              ['ELDER', 'Người cao tuổi'],
              ['PERMISSIONS', 'Phân quyền'],
            ]}
          />
        </div>

        {roleTab !== 'PERMISSIONS' ? (
          <>
            {error && (
              <div style={{ padding: '12px 16px' }} className="form-msg">
                {error}
              </div>
            )}

            <Table
              head={['Tài khoản', 'Vai trò', 'Đăng nhập gần nhất', 'Trạng thái', 'Thao tác']}
              empty={loading ? 'Đang tải danh sách tài khoản...' : 'Không có tài khoản nào phù hợp.'}
            >
              {items.map((a) => {
                const isSelf = a.role === 'ADMIN' && a.id === session?.accountId;
                return (
                  <tr key={`${a.role}-${a.id}`}>
                    <td>
                      <b>{a.email || a.phone}</b>
                      <small>{a.fullName}{a.phone && a.email ? ` · ${a.phone}` : ''}</small>
                    </td>
                    <td>{ROLE_LABELS[a.role] || a.role}</td>
                    <td>{formatAccountMeta(a)}</td>
                    <td>
                      <Badge tone={a.locked ? 'red' : 'green'}>
                        {a.locked ? 'Tạm khóa' : 'Hoạt động'}
                      </Badge>
                    </td>
                    <td>
                      <div className="row tight right">
                        <Button
                          variant="outline"
                          onClick={() =>
                            setModal({
                              title: `Chỉnh sửa tài khoản · ${a.fullName}`,
                              content: <EditAccountModal account={a} onUpdated={loadAccounts} />,
                            })
                          }
                        >
                          Sửa
                        </Button>
                        {isSelf ? (
                          <small className="strong">Mặc định</small>
                        ) : (
                          <Button
                            variant={a.locked ? 'tint' : 'danger-soft'}
                            onClick={() => handleToggleLock(a)}
                          >
                            {a.locked ? 'Mở khóa' : 'Tạm khóa'}
                          </Button>
                        )}
                      </div>
                    </td>
                  </tr>
                );
              })}
            </Table>
          </>
        ) : (
          <div style={{ padding: 16 }} className="grid-2 start">
            {matrix.map((item) => (
              <section className="card" key={item.role}>
                <div className="row between">
                  <div className="row">
                    <Badge tone={ROLE_TONES[item.role] || 'teal'}>{item.role}</Badge>
                    <b>{item.displayName}</b>
                  </div>
                  <Badge tone={item.portal.includes('Web') ? 'blue' : 'green'}>{item.portal}</Badge>
                </div>
                <p style={{ marginTop: 8, color: 'var(--muted)' }}>{item.summary}</p>
                <div style={{ marginTop: 10 }}>
                  <small className="ok-text strong">Quyền hạn được cấp phép:</small>
                  <ul className="perm-list">
                    {item.allowedPermissions.map((p) => (
                      <li key={p}>{p}</li>
                    ))}
                  </ul>
                </div>
                <div style={{ marginTop: 8 }}>
                  <small className="danger-text strong">Giới hạn phân quyền:</small>
                  <ul className="perm-list restricted">
                    {item.restrictedPermissions.map((p) => (
                      <li key={p}>{p}</li>
                    ))}
                  </ul>
                </div>
              </section>
            ))}
          </div>
        )}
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
      <PageHead title="Thao tác Ghi nhận Feedback về AI & Hệ thống" sub="Admin tiếp nhận đánh giá về Đồng hồ AI, Camera AI và Hệ thống để tối ưu mô hình">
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

const defaults = { name: 'CareNest — Cổng Quản trị & Trực Camera', lang: 'Tiếng Việt (UTC+07:00)', refresh: true, maintain: false, fall: true, family: true, auto: true, threshold: '88% (Khuyên dùng)', twoFa: true, log: true, timeout: '10 phút Idle / 30 phút Absolute' };

function loadSettings() {
  try { return { ...defaults, ...JSON.parse(localStorage.getItem('carenest.settings')) }; } catch { return defaults; }
}

export function Settings() {
  const { session, notify, match } = useStore();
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
            {row('fall', 'Đẩy cảnh báo té ngã / đột quỵ về trạm Camera Staff', 'Phát âm thanh cảnh báo và mở luồng Camera AI ngay lập tức khi phát hiện sự cố')}
            {row('family', 'Gửi cảnh báo song song về App Family Member', 'Thông báo tức thì tới điện thoại người thân khi Đồng hồ hoặc Camera AI báo khẩn')}
            {row('auto', 'Tự động phân công ca Caregiver dịch vụ ngoài', 'Hệ thống tự chia ca tắm rửa, dọn dẹp theo khu vực; Manager chỉ theo dõi trạng thái')}
            {row('threshold', 'Ngưỡng độ tin cậy tối thiểu của Camera AI', 'Giảm báo động giả trước khi gửi cảnh báo về Web', ['80%', '88% (Khuyên dùng)', '95%'])}
          </section>
          <section className="card">
            <div className="card-head"><h2><Icon name="verified_user" size={20} />Bảo mật & Quyền riêng tư Web</h2></div>
            {row('twoFa', 'Xác thực 2 bước (2FA) cho Admin & Manager', 'Yêu cầu xác thực bổ sung khi đăng nhập từ thiết bị lạ')}
            {row('log', 'Ghi nhật ký xem Camera gia đình', 'Lưu lại mã Staff và thời gian mở luồng Camera để kiểm soát bảo mật')}
            {row('timeout', 'Thời gian tự động đăng xuất phiên Web', 'Idle Timeout 10 phút · Absolute Timeout 30 phút (trừ khi chọn Ghi nhớ đăng nhập)', ['10 phút Idle / 30 phút Absolute'])}
          </section>
        </div>
        <div className="stack">
          <section className="card side-card">
            <div className="row">
              <span className="avatar teal" style={{ width: 48, height: 48 }}>
                {(session?.fullName || 'A').charAt(0).toUpperCase()}
              </span>
              <div>
                <h2>{session?.fullName || 'Trần Quốc Việt'}</h2>
                <small>Admin · {session?.email || 'admin.carenest@gmail.com'}</small>
              </div>
            </div>
            <div className="info-box">
              <div className="row between"><span>Quyền hạn</span><b className="primary-text">Toàn quyền hệ thống</b></div>
              <div className="row between"><span>Xác thực</span><b>JWT Bearer (HS256)</b></div>
            </div>
          </section>
          <section className="card side-card">
            <div className="row between"><h2>Sao lưu dữ liệu</h2><Badge tone="green">Tự động</Badge></div>
            <p>Lịch sao lưu hàng ngày lúc 02:00 sáng cho hồ sơ gia đình, lịch sử cảnh báo và nhật ký.</p>
            <small className="strong dark">Bản gần nhất: Hôm nay, 02:00 (Thành công)</small>
            <Button variant="tint" className="block big" onClick={() => notify('Đã yêu cầu tạo bản sao lưu (mô phỏng).')}>Tạo bản sao lưu ngay</Button>
          </section>
        </div>
      </div>
    </>
  );
}
