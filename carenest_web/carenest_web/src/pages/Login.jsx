import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Icon } from '../components/ui.jsx';
import logo from '../assets/logo.png';

const roles = { staff: 'Staff trực camera', manager: 'Manager', admin: 'Admin' };
const features = [
  ['videocam', 'Staff · Trực Camera AI & Xử lý SOS', 'Xem camera gia đình, xác minh cảnh báo và gọi cấp cứu 115'],
  ['how_to_reg', 'Manager · Duyệt hồ sơ & Phân công', 'Phê duyệt Staff, Caregiver, Family và phân công ca trực'],
  ['dns', 'Admin · Quản trị Web & Bảo trì Server', 'Quản lý tài khoản, bảo trì API AI và ghi nhận Feedback'],
];

export default function Login() {
  const navigate = useNavigate();
  const [role, setRole] = useState('staff');
  const [phone, setPhone] = useState('0903 445 112');
  const [password, setPassword] = useState('12345678');
  const [show, setShow] = useState(false);
  const [message, setMessage] = useState('');

  // Đăng nhập bằng Số điện thoại + mật khẩu (tương thích POST /api/v1/auth/login)
  const submit = (e) => {
    e.preventDefault();
    if (!phone.trim() || !password) return setMessage('Vui lòng nhập đầy đủ số điện thoại và mật khẩu.');
    navigate(`/${role}`);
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
          <p>Tự động nhắc nhở & tâm sự qua Đồng hồ AI, trực Camera AI phát hiện té ngã – đột quỵ và điều phối dịch vụ hỗ trợ tại nhà.</p>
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
              <button type="button" key={k} className={role === k ? 'on' : ''} onClick={() => setRole(k)}>{v}</button>
            ))}
          </div>
          <label className="label" htmlFor="uid">Số điện thoại</label>
          <div className="field">
            <Icon name="call" />
            <input id="uid" value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="Nhập số điện thoại (VD: 0903 445 112)" />
          </div>
          <label className="label" htmlFor="pwd">Mật khẩu</label>
          <div className="field">
            <Icon name="lock" />
            <input id="pwd" type={show ? 'text' : 'password'} value={password} onChange={(e) => setPassword(e.target.value)} />
            <button type="button" className="icon-btn" aria-label="Hiện mật khẩu" onClick={() => setShow(!show)}><Icon name={show ? 'visibility_off' : 'visibility'} /></button>
          </div>
          <div className="row between">
            <label className="check"><input type="checkbox" defaultChecked />Ghi nhớ đăng nhập</label>
            <button type="button" className="link" onClick={() => setMessage('Vui lòng liên hệ Admin để đặt lại mật khẩu.')}>Quên mật khẩu?</button>
          </div>
          {message && <div className="form-msg" role="alert">{message}</div>}
          <button type="submit" className="btn primary block big">Đăng nhập với vai trò {roles[role]}</button>
        </form>
      </div>
    </div>
  );
}
