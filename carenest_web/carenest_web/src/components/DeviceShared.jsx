import { useState } from 'react';
import { Badge, Button, Icon } from './ui.jsx';
import { carenestApi } from '../data/api.js';
import { useStore } from '../store.jsx';

export function ApiConnectModal({ onConnected }) {
  const { setSession, setModal, notify } = useStore();
  const [identifier, setIdentifier] = useState('0903000333');
  const [password, setPassword] = useState('12345678');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const cleanId = identifier.replace(/\s+/g, '').trim();
      const auth = await carenestApi.login(cleanId, password, 'MANAGER');
      setSession({ mode: 'api', token: auth.accessToken, accountType: 'MANAGER', identifier: cleanId });
      setModal(null);
      notify('Đã kết nối Backend Spring Boot & MySQL.');
      onConnected();
    } catch (err) {
      setError(`Không đăng nhập được: ${err.message}`);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      <small>Đăng nhập tài khoản Manager trong MySQL `elder_care_db` (Spring Boot cổng 8080).</small>
      <label>Số điện thoại Manager<input type="tel" required value={identifier} onChange={(e) => setIdentifier(e.target.value)} /></label>
      <label>Mật khẩu<input type="password" required value={password} onChange={(e) => setPassword(e.target.value)} /></label>
      {error && <div className="form-msg">{error}</div>}
      <button type="submit" className="btn primary block big" disabled={busy}>
        {busy ? 'Đang kết nối...' : 'Xác thực & Kết nối Live MySQL'}
      </button>
    </form>
  );
}

export function ConnectionStatusAction({ isLive, onConnected }) {
  const { setModal } = useStore();
  if (isLive) return <Badge tone="green">Live: Spring Boot + MySQL</Badge>;
  return (
    <Button
      variant="outline"
      icon="cloud_sync"
      className="lg"
      onClick={() => setModal({
        title: 'Kết nối Backend Spring Boot',
        content: <ApiConnectModal onConnected={onConnected} />,
      })}
    >
      Kết nối MySQL thật
    </Button>
  );
}

export function ElderSelectorBar({ elders, selectedElderId, onChangeElder, isLive, loading, onRefresh, subtitle }) {
  const { setSession, notify } = useStore();
  return (
    <section className="card elder-bar">
      <div className="row between wrap">
        <div className="row">
          <span className="square teal"><Icon name="elderly" size={22} /></span>
          <div>
            <b>Hồ sơ Người cao tuổi</b>
            <small>{subtitle}</small>
          </div>
        </div>
        <div className="row">
          <select
            aria-label="Chọn hồ sơ người cao tuổi"
            value={selectedElderId}
            onChange={(e) => onChangeElder(e.target.value)}
            style={{ minWidth: 260 }}
          >
            {elders.map((el) => (
              <option key={el.id} value={el.id}>{el.fullName} ({el.profileStatus})</option>
            ))}
          </select>
          {isLive && (
            <>
              <Button variant="soft" icon="refresh" onClick={onRefresh} disabled={loading}>Làm mới</Button>
              <Button variant="ghost" onClick={() => { setSession({ mode: 'mock', token: '' }); notify('Đã chuyển về chế độ Mock Local.'); }}>Về Mock</Button>
            </>
          )}
        </div>
      </div>
    </section>
  );
}
