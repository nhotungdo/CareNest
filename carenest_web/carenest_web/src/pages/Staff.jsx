import { useEffect, useState } from 'react';
import { listElders } from '../api.js';
import camera from '../assets/camera.jpg';
import { Avatar, Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { families as mockFamilies, statusTone } from '../data/mock.js';
import { useStore } from '../store.jsx';

function mapElderToFamily(elder, idx) {
  const isSolo = elder.selfRegistered || !elder.relationshipWithFamily;
  return {
    id: elder.id,
    letter: (elder.fullName || 'N').trim().charAt(0).toUpperCase(),
    tone: 'teal',
    name: elder.fullName,
    address: elder.homeAddress || 'Chưa cập nhật địa chỉ',
    relative: isSolo ? elder.fullName : (elder.familyMemberName || elder.fullName),
    relation: isSolo ? 'Tự đăng ký độc lập' : elder.relationshipWithFamily,
    phone: elder.localEmergencyPhone || elder.phone || elder.familyMemberPhone || '115',
    cam: `CAM-00${idx + 1}`,
    room: 'Phòng khách',
    bpm: 78,
    status: elder.profileStatus === 'ACTIVE' ? 'Đang theo dõi' : 'Ổn định',
  };
}

function useTrackedFamilies() {
  const [families, setFamilies] = useState(mockFamilies);

  useEffect(() => {
    listElders({ page: 0, size: 50 })
      .then((res) => {
        const apiItems = (res?.items || []).map(mapElderToFamily);
        if (apiItems.length > 0) {
          setFamilies([...apiItems, ...mockFamilies]);
        }
      })
      .catch(() => {
        setFamilies(mockFamilies);
      });
  }, []);

  return families;
}

function useFamilyActions(families) {
  const { setModal, notify } = useStore();
  const find = (id) => families.find((f) => f.id === id) || families[0];

  const view = (f) =>
    setModal({
      title: f.name,
      rows: [
        ['Địa chỉ', f.address],
        ['Liên hệ khẩn cấp', `${f.relative} (${f.relation}) · ${f.phone}`],
        ['Thiết bị', `${f.cam} (${f.room}) · Đồng hồ ${f.bpm} bpm`],
        ['Tình trạng', f.status],
      ],
    });

  const call = (f, emergency) => {
    const target = emergency ? '115' : (f.phone || '115').replace(/\s+/g, '');
    notify(
      emergency
        ? `Đang kết nối khẩn cấp 115 cho ${f.name}...`
        : `Đang gọi liên hệ khẩn ${f.relative} (${f.phone})...`
    );
    window.location.href = `tel:${target}`;
  };

  const watch = (f) =>
    setModal({
      title: `Luồng trực tiếp ${f.cam} · ${f.name}`,
      content: (
        <div className="cam-view">
          <img src={camera} alt="Luồng camera" />
          <small>
            {f.room} · Đồng hồ AI: {f.bpm} bpm · Liên hệ khẩn: {f.relative} ({f.phone})
          </small>
        </div>
      ),
    });

  return { find, view, call, watch };
}

export function StaffAlerts() {
  const { alerts, setAlerts, match, notify } = useStore();
  const families = useTrackedFamilies();
  const { find, view, call, watch } = useFamilyActions(families);
  const [tab, setTab] = useState('all');

  const resolve = (id, msg) => {
    setAlerts(alerts.filter((a) => a.id !== id));
    notify(msg);
  };

  const list = alerts.filter((a) => {
    const f = find(a.family);
    return (tab === 'all' || a.source.includes(tab)) && match(f.name, f.cam, f.phone, f.relative);
  });
  const lan = find('lan');

  return (
    <>
      <PageHead
        title="Cảnh báo trực tiếp từ Camera & Đồng hồ AI"
        sub="Theo dõi thời gian thực, xác minh hình ảnh từ Camera gia đình và liên hệ cấp cứu / người thân"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${alerts.length})`],
            ['camera', 'Camera AI'],
            ['watch', 'Đồng hồ AI'],
          ]}
        />
      </PageHead>

      <div className="alert-grid">
        <div className="stack">
          {!list.length && <div className="card empty">Không còn cảnh báo nào cần xử lý trong bộ lọc này.</div>}
          {list.map((a) =>
            a.sos ? (
              <article className="card sos" key={a.id}>
                <div className="sos-top">
                  <button
                    type="button"
                    className="snapshot"
                    onClick={() => watch(lan)}
                    aria-label={`Xem camera ${lan.cam}`}
                  >
                    <img src={camera} alt="Phòng khách" />
                    <span className="cam-id">{lan.cam} · SOS</span>
                    <span className="cam-time">19:42</span>
                    <span className="cam-caption">Phòng khách · Nằm bất động 25 giây</span>
                  </button>
                  <div className="sos-body">
                    <div className="row between">
                      <Badge tone="red">Camera + Đồng hồ AI</Badge>
                      <b className="danger-text">Khẩn cấp · 40 giây trước</b>
                    </div>
                    <h3>{lan.name} · Nghi ngờ té ngã</h3>
                    <p>
                      Camera phòng khách phát hiện tư thế ngã đột ngột; Đồng hồ AI ghi nhận nhịp tim tăng lên 118 bpm và chưa có phản hồi giọng nói.
                    </p>
                    <div className="row between end">
                      <small className="strong">
                        Địa chỉ: {lan.address}<br />
                        Người thân: {lan.relative} ({lan.phone})
                      </small>
                      <Button variant="tint" icon="visibility" onClick={() => view(lan)}>Xem hồ sơ</Button>
                    </div>
                  </div>
                </div>
                <div className="card-actions between">
                  <div className="row wrap">
                    <Button variant="danger" icon="e911_emergency" className="lg" onClick={() => call(lan, true)}>
                      Gọi cấp cứu 115
                    </Button>
                    <Button variant="primary" icon="call" className="lg" onClick={() => call(lan)}>
                      Gọi người thân
                    </Button>
                  </div>
                  <Button
                    variant="soft"
                    icon="check_circle"
                    className="lg"
                    onClick={() => resolve(a.id, 'Đã xác nhận xử lý an toàn.')}
                  >
                    Xác nhận đã xử lý an toàn
                  </Button>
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
                  <Button variant="tint" onClick={() => view(find(a.family))}>Xem hồ sơ</Button>
                </div>
                {a.primary && (
                  <div className="card-actions">
                    <Button
                      variant="primary"
                      onClick={() =>
                        a.primary === 'Kiểm tra Camera' ? watch(find(a.family)) : call(find(a.family))
                      }
                    >
                      {a.primary}
                    </Button>
                    <Button onClick={() => resolve(a.id, 'Đã ghi nhận trạng thái.')}>{a.secondary}</Button>
                  </div>
                )}
              </article>
            )
          )}
        </div>

        <section className="card flush">
          <div className="card-head line">
            <h2><Icon name="videocam" size={20} />Camera gia đình trong ca</h2>
            <b className="primary-text">{families.length} hộ trực tuyến</b>
          </div>
          {families
            .filter((f) => match(f.name, f.cam, f.phone, f.relative))
            .map((f) => (
              <div className="family" key={f.id}>
                <div className="row">
                  <Avatar src={f.avatar} letter={f.letter} tone={f.tone} />
                  <div className="grow">
                    <b>{f.name}</b>
                    <small>{f.cam} · {f.room} · {f.bpm} bpm</small>
                  </div>
                  <Badge tone={statusTone[f.status] || 'green'}>{f.status}</Badge>
                </div>
                <div className="row between">
                  <small>Người thân: {f.relative} · {f.phone}</small>
                  <div className="row tight">
                    <Button variant="outline" onClick={() => view(f)}>Hồ sơ</Button>
                    <Button variant="tint" onClick={() => watch(f)}>Xem cam</Button>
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
  const families = useTrackedFamilies();
  const { view, call, watch } = useFamilyActions(families);
  const list = families.filter((f) => match(f.name, f.address, f.cam, f.phone, f.relative));

  return (
    <>
      <PageHead
        title="Danh sách Gia đình đang theo dõi"
        sub="Tra cứu nhanh hồ sơ y tế, người thân liên hệ và trạng thái Camera – Đồng hồ AI trong ca trực"
      >
        <Badge tone="green">124 hộ đang trực tuyến</Badge>
      </PageHead>
      <div className="card flush">
        <Table head={['Người cao tuổi', 'Người thân liên hệ', 'Camera & Đồng hồ AI', 'Tình trạng', 'Thao tác']}>
          {list.map((f) => (
            <tr key={f.id}>
              <td>
                <div className="row">
                  <Avatar src={f.avatar} letter={f.letter} tone={f.tone} />
                  <div><b>{f.name}</b><small>{f.address}</small></div>
                </div>
              </td>
              <td><b>{f.relative} ({f.relation})</b><small>{f.phone}</small></td>
              <td><b>{f.cam} · {f.room}</b><small className="ok-text">Đồng hồ: {f.bpm} bpm · Pin 86%</small></td>
              <td><Badge tone={statusTone[f.status] || 'green'}>{f.status}</Badge></td>
              <td>
                <div className="row tight right">
                  <Button variant="outline" onClick={() => view(f)}>Xem hồ sơ</Button>
                  <Button variant="tint" onClick={() => watch(f)}>Mở Camera</Button>
                  <Button variant="primary" onClick={() => call(f)}>Gọi điện</Button>
                </div>
              </td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}
