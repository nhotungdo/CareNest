import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Icon } from '../components/ui.jsx';
import { apiRequest, setAuthSession } from '../services/apiClient.js';
import { useStore } from '../store.jsx';
import logo from '../assets/logo.png';

const roles = { staff: 'Staff trực camera', manager: 'Manager', admin: 'Admin' };
const DEFAULT_PHONES = {
  staff: '0902000222',
  manager: '0903000333',
  admin: '0901000111',
};
const features = [
  ['videocam', 'Staff · Trực Camera AI & Xử lý SOS', 'Xem camera gia đình, xác minh cảnh báo và gọi cấp cứu 115'],
  ['how_to_reg', 'Manager · Duyệt hồ sơ & Phân công', 'Phê duyệt Staff, Caregiver, Family và phân công ca trực'],
  ['dns', 'Admin · Quản trị Web & Bảo trì Server', 'Quản lý tài khoản, bảo trì API AI và ghi nhận Feedback'],
];

export default function Login() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const initialRole = roles[searchParams.get('role')] ? searchParams.get('role') : 'manager';
  const { refreshFromApi, setSession } = useStore();
  const [role, setRole] = useState(initialRole);
  const [phone, setPhone] = useState(DEFAULT_PHONES[initialRole]);
  const [password, setPassword] = useState('12345678');
  const [show, setShow] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState('');

  // Chuyển vai trò sẽ gợi ý sẵn SĐT mẫu tương ứng trong DB (Phone-Only)
  const selectRole = (nextRole) => {
    setRole(nextRole);
    setPhone(DEFAULT_PHONES[nextRole] || '');
    setMessage('');
  };

  // Đăng nhập bằng Số điện thoại + mật khẩu (POST /api/v1/auth/login)
  const submit = async (e) => {
    e.preventDefault();
    const cleanPhone = phone.replace(/\s+/g, '').trim();
    if (!cleanPhone || !password) {
      return setMessage('Vui lòng nhập đầy đủ số điện thoại và mật khẩu.');
    }

    setSubmitting(true);
    setMessage('');
    try {
      const auth = await apiRequest('/auth/login', {
        method: 'POST',
        auth: false,
        body: {
          identifier: cleanPhone,
          password,
          accountType: role.toUpperCase(),
        },
      });
      setAuthSession(auth.accessToken, role, cleanPhone);
      setSession({
        accessToken: auth.accessToken,
        token: auth.accessToken,
        role,
        accountType: role.toUpperCase(),
        phone: cleanPhone,
        user: { phone: cleanPhone, fullName: roles[role] },
      });
      await refreshFromApi(role);
      navigate(`/${role}`);
    } catch (err) {
      if (err?.name === 'TypeError') {
        setMessage('Không kết nối được Backend (localhost:8080). Vui lòng khởi chạy CareNestApplication trước.');
      } else {
        setMessage(err?.message || 'Đăng nhập thất bại. Vui lòng kiểm tra SĐT và mật khẩu.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="login-page">
      <div className="login-card">
        <section className="login-hero">
          <div className="hero-top">
            <span className="logo-box"><img src={logo} alt="CareNest" /></span>
            <span className="pill"><Icon name="shield_with_heart" size={15} />Nền tảng Web CareNest</span>
          </div>
          <h1>Nền tảng AI giám sát &<br />điều hành chăm sóc tại nhà</h1>
          <p>Kết nối trực tiếp Spring Boot Backend & MySQL elder_care_db: trực Camera AI, đồng bộ cảnh báo SOS Đồng hồ AI và điều hành hệ thống theo phân quyền.</p>
          <div className="features">
            {features.map(([icon, title, text]) => (
              <div className="feature" key={title}>
                <Icon name={icon} size={20} />
                <div><b>{title}</b><small>{text}</small></div>
              </div>
            ))}
          </div>
        </section>

        <form className="login-form" onSubmit={submit}>
          <h2>Đăng nhập hệ thống</h2>
          <p className="muted">Chọn vai trò và nhập số điện thoại tài khoản của bạn</p>
          <span className="label">Vai trò truy cập Web</span>
          <div className="segment role">
            {Object.entries(roles).map(([k, v]) => (
              <button type="button" key={k} disabled={submitting} className={role === k ? 'on' : ''} onClick={() => selectRole(k)}>{v}</button>
            ))}
          </div>
          <label className="label" htmlFor="uid">Số điện thoại</label>
          <div className="field">
            <Icon name="call" />
            <input
              id="uid"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
              placeholder="Nhập số điện thoại (VD: 0903000333)"
              autoComplete="tel"
            />
          </div>
          <label className="label" htmlFor="pwd">Mật khẩu</label>
          <div className="field">
            <Icon name="lock" />
            <input
              id="pwd"
              type={show ? 'text' : 'password'}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete="current-password"
            />
            <button type="button" className="icon-btn" aria-label="Hiện mật khẩu" onClick={() => setShow(!show)}>
              <Icon name={show ? 'visibility_off' : 'visibility'} />
            </button>
          </div>
          <div className="row between">
            <small className="muted">Demo: <b>{DEFAULT_PHONES[role]}</b> / <code>12345678</code></small>
            <button
              type="button"
              className="link"
              onClick={() => setMessage('Vui lòng liên hệ Admin để đặt lại mật khẩu tài khoản.')}
            >
              Quên mật khẩu?
            </button>
          </div>
          {message && <div className="form-msg" role="alert">{message}</div>}
          <button type="submit" disabled={submitting} className="btn primary block big">
            {submitting ? 'Đang xác thực...' : `Đăng nhập với vai trò ${roles[role]}`}
          </button>
        </form>
      </div>
    </div>
  );
}
