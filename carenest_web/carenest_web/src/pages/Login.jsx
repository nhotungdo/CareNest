import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Button, Icon } from '../components/ui.jsx';
import logo from '../assets/logo.png';
import { loginManager } from '../managerApi.js';

const roles = { staff: 'Staff trực camera', manager: 'Manager', admin: 'Admin' };
const features = [
  ['videocam', 'Staff · Trực Camera AI & Xử lý SOS', 'Xem camera gia đình, xác minh cảnh báo và gọi cấp cứu 115'],
  ['how_to_reg', 'Manager · Duyệt hồ sơ & Phân công', 'Phê duyệt Staff, Caregiver, Family và phân công ca trực'],
  ['dns', 'Admin · Quản trị Web & Bảo trì Server', 'Quản lý tài khoản, bảo trì API AI và ghi nhận Feedback'],
];

export default function Login() {
  const navigate = useNavigate();
  const [role, setRole] = useState('staff');
  const [method, setMethod] = useState('phone');
  const [id, setId] = useState('0903 445 112');
  const [password, setPassword] = useState('12345678');
  const [show, setShow] = useState(false);
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    if (!id.trim() || !password) return setMessage('Vui lòng nhập đầy đủ thông tin đăng nhập.');
    if (role === 'manager') {
      setBusy(true);
      setMessage('');
      try {
        await loginManager(id.trim(), password);
      } catch (error) {
        setMessage(error.status === 401 ? 'Thông tin đăng nhập Manager không hợp lệ.' : 'Không thể kết nối máy chủ.');
        return;
      } finally {
        setBusy(false);
      }
    }
    navigate(`/${role}`);
  };
  const pick = (m) => { setMethod(m); setId(m === 'phone' ? '0903 445 112' : ''); setMessage(''); };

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
          <p className="muted">Chọn vai trò và phương thức đăng nhập của bạn</p>
          <span className="label">Vai trò truy cập Web</span>
          <div className="segment role">
            {Object.entries(roles).map(([k, v]) => (
              <button type="button" key={k} disabled={busy} className={role === k ? 'on' : ''} onClick={() => {
                setRole(k);
                if (k === 'manager') pick('gmail');
              }}>{v}</button>
            ))}
          </div>
          <div className="segment method">
            <button type="button" className={method === 'phone' ? 'on' : ''} onClick={() => pick('phone')}><Icon name="smartphone" />Số điện thoại</button>
            <button type="button" className={method === 'gmail' ? 'on' : ''} onClick={() => pick('gmail')}><Icon name="mail" />Gmail</button>
          </div>
          <label className="label" htmlFor="uid">{method === 'phone' ? 'Số điện thoại' : 'Gmail'}</label>
          <div className="field">
            <Icon name={method === 'phone' ? 'call' : 'mail'} />
            <input id="uid" value={id} onChange={(e) => setId(e.target.value)} placeholder={method === 'phone' ? 'Nhập số điện thoại' : 'ten@gmail.com'} />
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
          <button type="submit" disabled={busy} className="btn primary block big">Đăng nhập với vai trò {roles[role]}</button>
          <div className="divider">hoặc</div>
          <Button variant="outline" icon="mail" className="block big" onClick={() => setMessage('Đăng nhập Gmail cần cấu hình OAuth ở backend.')}>Tiếp tục với tài khoản Gmail</Button>
        </form>
      </div>
    </div>
  );
}
