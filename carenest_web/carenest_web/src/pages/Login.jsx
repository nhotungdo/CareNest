import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Button, Icon } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { useStore } from '../store.jsx';
import logo from '../assets/logo.png';

const roles = { staff: 'Staff trực camera', manager: 'Manager', admin: 'Admin' };
const roleToAccountType = { staff: 'STAFF', manager: 'MANAGER', admin: 'ADMIN' };
const features = [
  ['videocam', 'Staff · Trực Camera AI & Xử lý SOS', 'Xem camera gia đình, xác minh cảnh báo và gọi cấp cứu 115'],
  ['how_to_reg', 'Manager · Duyệt hồ sơ & Phân công', 'Phê duyệt Staff, Caregiver, Family và quản lý Thiết bị & Ngưỡng'],
  ['dns', 'Admin · Quản trị Web & Bảo trì Server', 'Quản lý tài khoản, bảo trì API AI và ghi nhận Feedback'],
];

export default function Login() {
  const navigate = useNavigate();
  const { setSession, notify } = useStore();
  const [role, setRole] = useState('staff');
  const [method, setMethod] = useState('phone');
  const [id, setId] = useState('0903 445 112');
  const [password, setPassword] = useState('12345678');
  const [useLiveApi, setUseLiveApi] = useState(false);
  const [loading, setLoading] = useState(false);
  const [show, setShow] = useState(false);
  const [message, setMessage] = useState('');

  const submit = async (e) => {
    e.preventDefault();
    if (!id.trim() || !password) return setMessage('Vui lòng nhập đầy đủ thông tin đăng nhập.');
    setMessage('');

    if (!useLiveApi) {
      setSession({ mode: 'mock', token: '', accountType: roleToAccountType[role], identifier: id.trim() });
      navigate(`/${role}`);
      return;
    }

    setLoading(true);
    try {
      const accountType = roleToAccountType[role];
      const auth = await carenestApi.login(id.trim(), password, accountType);
      setSession({
        mode: 'api',
        token: auth.accessToken,
        accountType,
        identifier: id.trim(),
      });
      notify('Đăng nhập API Spring Boot thành công.');
      navigate(`/${role}`);
    } catch (err) {
      setMessage(`Đăng nhập thất bại: ${err.message}. (Hãy chắc chắn Spring Boot đang chạy ở cổng 8080 hoặc tắt chế độ Live API để xem giao diện demo.)`);
    } finally {
      setLoading(false);
    }
  };

  const pick = (m) => {
    setMethod(m);
    if (m === 'phone') {
      setId('0903 445 112');
    } else if (role === 'manager') {
      setId('manager1@eldercare.vn');
    } else {
      setId('');
    }
    setMessage('');
  };

  const switchRole = (nextRole) => {
    setRole(nextRole);
    setMessage('');
    if (useLiveApi && method === 'gmail') {
      const presets = {
        manager: 'manager1@eldercare.vn',
        staff: 'staff.cam1@eldercare.vn',
        admin: 'admin@eldercare.vn',
      };
      setId(presets[nextRole] || '');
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
              <button type="button" key={k} className={role === k ? 'on' : ''} onClick={() => switchRole(k)}>{v}</button>
            ))}
          </div>
          <div className="segment method">
            <button type="button" className={method === 'phone' ? 'on' : ''} onClick={() => pick('phone')}><Icon name="smartphone" />Số điện thoại</button>
            <button type="button" className={method === 'gmail' ? 'on' : ''} onClick={() => pick('gmail')}><Icon name="mail" />Email / Tài khoản</button>
          </div>
          <label className="label" htmlFor="uid">{method === 'phone' ? 'Số điện thoại' : 'Email / Tên đăng nhập'}</label>
          <div className="field">
            <Icon name={method === 'phone' ? 'call' : 'mail'} />
            <input id="uid" value={id} onChange={(e) => setId(e.target.value)} placeholder={method === 'phone' ? 'Nhập số điện thoại' : 'manager1@eldercare.vn'} />
          </div>
          <label className="label" htmlFor="pwd">Mật khẩu</label>
          <div className="field">
            <Icon name="lock" />
            <input id="pwd" type={show ? 'text' : 'password'} value={password} onChange={(e) => setPassword(e.target.value)} />
            <button type="button" className="icon-btn" aria-label="Hiện mật khẩu" onClick={() => setShow(!show)}><Icon name={show ? 'visibility_off' : 'visibility'} /></button>
          </div>
          <div className="row between">
            <label className="check">
              <input
                type="checkbox"
                checked={useLiveApi}
                onChange={(e) => {
                  const checked = e.target.checked;
                  setUseLiveApi(checked);
                  if (checked && method === 'phone') {
                    setMethod('gmail');
                    setId(role === 'manager' ? 'manager1@eldercare.vn' : role === 'staff' ? 'staff.cam1@eldercare.vn' : 'admin@eldercare.vn');
                  }
                }}
              />
              Kết nối API Spring Boot (MySQL thật)
            </label>
            <button type="button" className="link" onClick={() => setMessage('Vui lòng liên hệ Admin để đặt lại mật khẩu.')}>Quên mật khẩu?</button>
          </div>
          {message && <div className="form-msg" role="alert">{message}</div>}
          <button type="submit" className="btn primary block big" disabled={loading}>
            {loading ? 'Đang xác thực...' : `Đăng nhập với vai trò ${roles[role]}`}
          </button>
          <div className="divider">hoặc</div>
          <Button variant="outline" icon="mail" className="block big" onClick={() => setMessage('Đăng nhập Gmail cần cấu hình OAuth ở backend.')}>Tiếp tục với tài khoản Gmail</Button>
        </form>
      </div>
    </div>
  );
}
