import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Icon } from '../components/ui.jsx';
import { useStore } from '../store.jsx';
import logo from '../assets/logo.png';

const roles = { staff: 'Staff trực camera', manager: 'Manager', admin: 'Admin' };
const demoIdentifiers = {
  staff: 'staff.cam1@eldercare.vn',
  manager: 'manager1@eldercare.vn',
  admin: 'admin@eldercare.vn',
};
const features = [
  ['videocam', 'Staff · Trực Camera AI & Xử lý SOS', 'Xem camera gia đình, xác minh cảnh báo và gọi cấp cứu 115'],
  ['how_to_reg', 'Manager · Duyệt hồ sơ & Phân công', 'Phê duyệt Staff, Caregiver, Family và phân công ca trực'],
  ['dns', 'Admin · Quản trị Web & Bảo trì Server', 'Quản lý tài khoản, bảo trì API AI và ghi nhận Feedback'],
];

export default function Login() {
  const navigate = useNavigate();
  const { login } = useStore();
  const [role, setRole] = useState('staff');
  const [identifier, setIdentifier] = useState(demoIdentifiers.staff);
  const [password, setPassword] = useState('12345678');
  const [show, setShow] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [message, setMessage] = useState('');

  const selectRole = (nextRole) => {
    setRole(nextRole);
    setMessage('');
    if (!identifier.trim() || Object.values(demoIdentifiers).includes(identifier.trim()) || identifier.trim() === 'sysadmin') {
      setIdentifier(demoIdentifiers[nextRole]);
    }
  };

  const submit = async (e) => {
    e.preventDefault();
    if (!identifier.trim() || !password) {
      return setMessage('Vui lòng nhập đầy đủ thông tin đăng nhập.');
    }
    setSubmitting(true);
    setMessage('');
    try {
      const session = await login({ identifier, password, role });
      navigate(`/${session.role}`);
    } catch (err) {
      setMessage(err.message || 'Đăng nhập thất bại. Vui lòng kiểm tra tài khoản và mật khẩu.');
    } finally {
      setSubmitting(false);
    }
  };

  const identifierLabel = role === 'admin' ? 'Email hoặc Username Admin' : 'Email công vụ';
  const identifierPlaceholder = role === 'admin' ? 'admin@eldercare.vn hoặc sysadmin' : 'ten@eldercare.vn';

  return (
    <div className="login-page">
      <div className="login-card">
        <section className="login-hero">
          <div className="hero-top">
            <span className="logo-box"><img src={logo} alt="CareNest" /></span>
            <span className="pill"><Icon name="shield_with_heart" size={15} />Nền tảng Web CareNest</span>
          </div>
          <h1>Nền tảng AI giám sát &<br />điều hành chăm sóc tại nhà</h1>
          <p>Kết nối trực tiếp Spring Boot Backend & MySQL `elder_care_db`: trực Camera AI, đồng bộ cảnh báo SOS Đồng hồ AI và điều hành hệ thống theo phân quyền.</p>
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
          <p className="muted">Xác thực JWT qua <code>/api/v1/auth/login</code></p>
          <span className="label">Vai trò truy cập Web</span>
          <div className="segment role">
            {Object.entries(roles).map(([k, v]) => (
              <button type="button" key={k} className={role === k ? 'on' : ''} onClick={() => selectRole(k)}>{v}</button>
            ))}
          </div>
          <label className="label" htmlFor="uid">{identifierLabel}</label>
          <div className="field">
            <Icon name={role === 'admin' ? 'admin_panel_settings' : 'mail'} />
            <input id="uid" value={identifier} onChange={(e) => setIdentifier(e.target.value)} placeholder={identifierPlaceholder} autoComplete="username" />
          </div>
          <label className="label" htmlFor="pwd">Mật khẩu</label>
          <div className="field">
            <Icon name="lock" />
            <input id="pwd" type={show ? 'text' : 'password'} value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" />
            <button type="button" className="icon-btn" aria-label="Hiện mật khẩu" onClick={() => setShow(!show)}><Icon name={show ? 'visibility_off' : 'visibility'} /></button>
          </div>
          <div className="row between">
            <small className="muted">Demo: <b>{demoIdentifiers[role]}</b> / <code>12345678</code></small>
            <button type="button" className="link" onClick={() => setMessage('Vui lòng liên hệ Admin để đặt lại mật khẩu tài khoản.')}>Quên mật khẩu?</button>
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
