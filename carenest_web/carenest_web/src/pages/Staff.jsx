import { useState } from 'react';
import { Avatar, Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { families, statusTone } from '../data/mock.js';
import { useStore } from '../store.jsx';
import camera from '../assets/camera.jpg';

function useFamilyActions() {
  const { setModal, notify } = useStore();
  const detail = (id) => {
    const f = families.find((x) => x.id === id);
    setModal({ title: f.name, rows: [['Địa chỉ', f.address], ['Người thân', `${f.relative} (${f.relation})`], ['Số điện thoại', f.phone], ['Camera', `${f.cam} · ${f.room}`], ['Đồng hồ', `${f.bpm} bpm`], ['Trạng thái', f.status]] });
  };
  const call = (id) => {
    const f = families.find((x) => x.id === id);
    notify(`Đang gọi ${f.relative} · ${f.phone}`);
  };
  const watch = (id) => {
    const f = families.find((x) => x.id === id);
    setModal({ title: `${f.cam} · ${f.room}`, content: <div className="cam-view"><img src={camera} alt="Ảnh camera mô phỏng" /><small>Ảnh mô phỏng, chưa nối luồng camera thật</small></div> });
  };
  return { detail, call, watch };
}

export function StaffAlerts() {
  const { alerts, setAlerts, match, notify } = useStore();
  const { detail, call, watch } = useFamilyActions();
  const [tab, setTab] = useState('all');
  const resolve = (id, msg) => { setAlerts(alerts.filter((a) => a.id !== id)); notify(msg); };
  const list = alerts.filter((a) => {
    const f = families.find((x) => x.id === a.family);
    return (tab === 'all' || a.source.includes(tab)) && match(f.name, f.cam, f.phone, f.relative);
  });

  return (
    <>
      <PageHead title="Tiếp nhận Cảnh báo Camera & Đồng hồ AI" sub="Nhận thông báo từ Camera & Đồng hồ AI, xem hồ sơ gia đình và xử lý nhanh sự cố">
        <Tabs value={tab} onChange={setTab} items={[['all', `Tất cả (${alerts.length})`], ['camera', 'Camera AI'], ['watch', 'Đồng hồ AI']]} />
      </PageHead>
      <div className="alert-grid">
        <div className="stack">
          {!list.length && <div className="card empty">Không còn cảnh báo nào cần xử lý.</div>}
          {list.map((a) => a.sos ? (
            <article className="card sos" key={a.id}>
              <div className="sos-top">
                <button type="button" className="snapshot" onClick={() => watch('lan')} aria-label="Xem camera CAM-012">
                  <img src={camera} alt="Phòng khách" />
                  <span className="cam-id">CAM-012 · SOS</span><span className="cam-time">19:42</span>
                  <span className="cam-caption">Phòng khách · Té ngã</span>
                </button>
                <div className="sos-body">
                  <div className="row between"><Badge tone="red">Camera + Đồng hồ AI</Badge><b className="danger-text">Chờ xử lý</b></div>
                  <h3>Bác Nguyễn Thị Lan (68 tuổi)</h3>
                  <p>Camera AI phát hiện tư thế ngã đột ngột (10 giây bất động). Đồng hồ AI ghi nhận 118 bpm, không phản hồi giọng nói.</p>
                  <div className="row between end">
                    <small className="strong">Người thân: Minh Anh ·<br />0912 345 678</small>
                    <Button variant="tint" icon="person" onClick={() => detail('lan')}>Xem hồ sơ</Button>
                  </div>
                </div>
              </div>
              <div className="card-actions between">
                <div className="row">
                  <Button variant="danger" icon="e911_emergency" className="lg" onClick={() => { window.location.href = 'tel:115'; notify('Đang gọi cấp cứu 115...'); }}>Gọi 115</Button>
                  <Button variant="primary" icon="call" className="lg" onClick={() => call('lan')}>Gọi người thân</Button>
                </div>
                <Button variant="soft" icon="check_circle" className="lg" onClick={() => resolve(a.id, 'Đã xác nhận an toàn.')}>Xác nhận an toàn</Button>
              </div>
            </article>
          ) : (
            <article className="card alert" key={a.id}>
              <div className="alert-row">
                <span className={`square ${a.tone}`}><Icon name={a.icon} size={20} /></span>
                <div className="grow">
                  <div className="row wrap"><b>{a.title}</b><Badge tone={a.tone}>{a.tag}</Badge></div>
                  <p>{a.text}</p>
                </div>
                <Button variant="tint" onClick={() => detail(a.family)}>Xem hồ sơ</Button>
              </div>
              {a.primary && (
                <div className="card-actions">
                  <Button variant="primary" onClick={() => (a.primary === 'Kiểm tra Camera' ? watch(a.family) : call(a.family))}>{a.primary}</Button>
                  <Button onClick={() => resolve(a.id, 'Đã cập nhật cảnh báo.')}>{a.secondary}</Button>
                </div>
              )}
            </article>
          ))}
        </div>

        <section className="card flush">
          <div className="card-head line"><h2><Icon name="family_restroom" size={20} />Hồ sơ gia đình đang trực</h2><Badge>4 hộ</Badge></div>
          {families.filter((f) => match(f.name, f.cam, f.phone, f.relative)).map((f) => (
            <div className="family" key={f.id}>
              <div className="row">
                <Avatar src={f.avatar} letter={f.letter} tone={f.tone} />
                <div className="grow"><b>{f.name}</b><small>{f.cam} · Đồng hồ: {f.bpm} bpm</small></div>
                <Badge tone={statusTone[f.status]}>{f.status}</Badge>
              </div>
              <div className="row between">
                <small>Gia đình: {f.relative} · {f.phone}</small>
                <div className="row tight">
                  <Button onClick={() => detail(f.id)}>Xem hồ sơ</Button>
                  {f.id === 'lan' && <Button variant="danger" onClick={() => watch(f.id)}>Xử lý SOS</Button>}
                  {f.id === 'hung' && <Button variant="primary" onClick={() => call(f.id)}>Liên hệ nhanh</Button>}
                  {f.id === 'mai' && <Button variant="primary" onClick={() => watch(f.id)}>Xem Camera</Button>}
                </div>
              </div>
            </div>
          ))}
        </section>
      </div>
    </>
  );
}

export function StaffFamilies() {
  const { match } = useStore();
  const { detail, call, watch } = useFamilyActions();
  const [tab, setTab] = useState('all');
  const attention = (f) => f.status === 'Khẩn cấp' || f.status === 'Cần chú ý';
  const list = families.filter((f) => (tab === 'all' || (tab === 'warn') === attention(f)) && match(f.name, f.cam, f.phone, f.relative));
  const vital = { red: 'danger-text', orange: 'warn-text', blue: 'ok-text', green: 'ok-text' };

  return (
    <>
      <PageHead title="Hồ sơ Hộ gia đình" sub="Thông tin người cao tuổi, người thân liên hệ, thiết bị Camera & Đồng hồ AI đang theo dõi">
        <Tabs value={tab} onChange={setTab} items={[['all', 'Tất cả (4)'], ['warn', 'Cần chú ý (2)'], ['ok', 'Ổn định (2)']]} />
      </PageHead>
      <div className="card flush">
        <Table head={['Người cao tuổi & Địa chỉ', 'Người thân liên hệ', 'Camera & Đồng hồ AI', 'Trạng thái', 'Thao tác']}>
          {list.map((f) => (
            <tr key={f.id}>
              <td><div className="row"><Avatar src={f.avatar} letter={f.letter} tone={f.tone} /><div><b>{f.name}</b><small>{f.address}</small></div></div></td>
              <td><b>{f.relative} ({f.relation})</b><small>{f.phone}</small></td>
              <td>{f.cam} · {f.room}<small className={vital[statusTone[f.status]]}>Đồng hồ: {f.bpm} bpm</small></td>
              <td><Badge tone={statusTone[f.status]}>{f.status}</Badge></td>
              <td>
                <div className="row tight right">
                  <Button onClick={() => detail(f.id)}>Xem chi tiết</Button>
                  {f.status === 'Khẩn cấp' && <Button variant="danger" onClick={() => watch(f.id)}>Xử lý SOS</Button>}
                  {f.status === 'Cần chú ý' && <Button variant="primary" onClick={() => call(f.id)}>Gọi người thân</Button>}
                </div>
              </td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}
