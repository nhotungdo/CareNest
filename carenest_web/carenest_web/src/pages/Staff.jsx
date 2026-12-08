import { useState } from 'react';
import { Avatar, Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { useStore } from '../store.jsx';
import camera from '../assets/camera.jpg';

const triggerInfo = {
  CAMERA_STROKE: {
    group: 'camera',
    tag: 'Camera AI',
    tone: 'red',
    icon: 'videocam',
    desc: 'Camera AI phát hiện tư thế té ngã hoặc dấu hiệu đột quỵ bất thường.',
  },
  WATCH_SOS: {
    group: 'watch',
    tag: 'Đồng hồ AI · SOS',
    tone: 'red',
    icon: 'watch',
    desc: 'Đồng hồ AI kích hoạt cảnh báo khẩn cấp SOS hoặc phát hiện nội dung nguy cấp từ người cao tuổi.',
  },
  WATCH_VITAL_VIOLATION: {
    group: 'watch',
    tag: 'Đồng hồ AI · Chỉ số',
    tone: 'orange',
    icon: 'monitor_heart',
    desc: 'Chỉ số nhịp tim hoặc SpO2 vượt ngưỡng an toàn cài đặt trên đồng hồ.',
  },
};

const alertStatusLabel = {
  NEW: { label: 'Chờ xử lý', tone: 'red' },
  PROCESSING: { label: 'Đang xử lý', tone: 'orange' },
  RESOLVED: { label: 'Đã xử lý', tone: 'green' },
};

function formatTime(iso) {
  if (!iso) return 'Vừa cập nhật';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('vi-VN', { hour: '2-digit', minute: '2-digit', day: '2-digit', month: '2-digit' });
}

function calcAge(dob) {
  if (!dob) return null;
  const birth = new Date(dob);
  if (Number.isNaN(birth.getTime())) return null;
  const now = new Date();
  let age = now.getFullYear() - birth.getFullYear();
  const m = now.getMonth() - birth.getMonth();
  if (m < 0 || (m === 0 && now.getDate() < birth.getDate())) age -= 1;
  return age;
}

function elderHealthBadge(elder) {
  if (elder.activeAlerts?.length > 0) return { label: 'Khẩn cấp', tone: 'red' };
  if (elder.latestVital?.isViolated) return { label: 'Cần chú ý', tone: 'orange' };
  if (elder.profileStatus === 'PENDING_VERIFY') return { label: 'Chờ xác minh', tone: 'orange' };
  if (elder.profileStatus === 'INACTIVE') return { label: 'Tạm ngưng', tone: 'blue' };
  return { label: 'Ổn định', tone: 'green' };
}

function useElderActions() {
  const { elders, setModal, notify } = useStore();
  const findElder = (id) => elders.find((x) => x.id === id);

  const detail = (id) => {
    const f = findElder(id);
    if (!f) return;
    const age = calcAge(f.dateOfBirth);
    const vital = f.latestVital
      ? `${f.latestVital.heartRate ?? '--'} bpm · SpO2 ${f.latestVital.spo2 ?? '--'}%`
      : 'Chưa có dữ liệu đo';
    setModal({
      title: `${f.fullName}${age ? ` (${age} tuổi)` : ''}`,
      rows: [
        ['Địa chỉ', f.homeAddress || '—'],
        ['Người thân', `${f.familyMemberName || '—'} (${f.relationshipWithFamily || 'Gia đình'})`],
        ['Số điện thoại', f.familyMemberPhone || f.localEmergencyPhone || '—'],
        ['Camera AI', f.cameraSerial ? `${f.cameraSerial} · ${f.cameraRoom || 'Phòng sinh hoạt'}` : 'Chưa gắn camera'],
        ['Đồng hồ AI', f.smartwatchSerial || 'Chưa gắn đồng hồ'],
        ['Sinh hiệu gần nhất', vital],
        ['Trạng thái hồ sơ', f.profileStatus],
      ],
    });
  };

  const call = (id) => {
    const f = findElder(id);
    if (!f) return;
    const phone = f.familyMemberPhone || f.localEmergencyPhone || 'Chưa có SĐT';
    notify(`Liên hệ ${f.familyMemberName || 'người thân'} · ${phone}`);
  };

  const watch = (id) => {
    const f = findElder(id);
    if (!f) return;
    setModal({
      title: `${f.cameraSerial || 'Camera AI'} · ${f.cameraRoom || f.fullName}`,
      content: (
        <div className="cam-view">
          <img src={camera} alt="Xem trước Camera AI" />
          <small>Hình ảnh minh họa trạm trực; thông tin thiết bị ({f.cameraSerial || 'N/A'}) đọc trực tiếp từ MySQL.</small>
        </div>
      ),
    });
  };

  return { detail, call, watch };
}

export function StaffAlerts() {
  const { elders, alerts, resolveAlert, loading, match, notify } = useStore();
  const { detail, call, watch } = useElderActions();
  const [tab, setTab] = useState('all');
  const [busyId, setBusyId] = useState(null);

  const handleResolve = async (id) => {
    setBusyId(id);
    try {
      await resolveAlert(id);
    } catch (err) {
      notify(err.message || 'Không thể cập nhật trạng thái cảnh báo.');
    } finally {
      setBusyId(null);
    }
  };

  const unresolvedCount = alerts.filter((a) => a.alertStatus !== 'RESOLVED').length;

  const list = alerts.filter((a) => {
    const meta = triggerInfo[a.triggerSource] || triggerInfo.WATCH_SOS;
    const tabOk =
      tab === 'all' ||
      (tab === 'pending' && a.alertStatus !== 'RESOLVED') ||
      tab === meta.group;
    return tabOk && match(a.elderName, a.cameraSerial, a.familyMemberPhone, a.familyMemberName, a.triggerSource);
  });

  const filteredElders = elders.filter((f) =>
    match(f.fullName, f.cameraSerial, f.familyMemberPhone, f.familyMemberName, f.smartwatchSerial),
  );

  return (
    <>
      <PageHead
        title="Tiếp nhận Cảnh báo Camera & Đồng hồ AI"
        sub="Dữ liệu đồng bộ trực tiếp từ MySQL (kể cả cảnh báo WATCH_SOS phát sinh từ Watch Simulator)"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${alerts.length})`],
            ['pending', `Chờ xử lý (${unresolvedCount})`],
            ['camera', 'Camera AI'],
            ['watch', 'Đồng hồ AI'],
          ]}
        />
      </PageHead>

      <div className="alert-grid">
        <div className="stack">
          {loading && !alerts.length && <div className="card empty">Đang tải cảnh báo từ backend...</div>}
          {!loading && !list.length && <div className="card empty">Không có cảnh báo nào phù hợp.</div>}
          {list.map((a) => {
            const meta = triggerInfo[a.triggerSource] || triggerInfo.WATCH_SOS;
            const statusMeta = alertStatusLabel[a.alertStatus] || alertStatusLabel.NEW;
            const isResolved = a.alertStatus === 'RESOLVED';
            const elderObj = elders.find((e) => e.id === a.elderId);
            const age = calcAge(elderObj?.dateOfBirth);
            const vital = elderObj?.latestVital;

            if (!isResolved && (a.triggerSource === 'CAMERA_STROKE' || a.triggerSource === 'WATCH_SOS')) {
              return (
                <article className="card sos" key={a.id}>
                  <div className="sos-top">
                    <button
                      type="button"
                      className="snapshot"
                      onClick={() => watch(a.elderId)}
                      aria-label={`Xem camera ${a.cameraSerial || a.elderName}`}
                    >
                      <img src={camera} alt={a.cameraRoom || 'Camera giám sát'} />
                      <span className="cam-id">{a.cameraSerial || a.smartwatchSerial || 'SOS'} · {a.alertStatus}</span>
                      <span className="cam-time">{formatTime(a.createdAt)}</span>
                      <span className="cam-caption">{a.cameraRoom || 'Giám sát tại nhà'} · {meta.tag}</span>
                    </button>
                    <div className="sos-body">
                      <div className="row between">
                        <Badge tone={meta.tone}>{meta.tag}</Badge>
                        <b className="danger-text">{statusMeta.label}</b>
                      </div>
                      <h3>{a.elderName}{age ? ` (${age} tuổi)` : ''}</h3>
                      <p>
                        {meta.desc}
                        {vital ? ` Sinh hiệu gần nhất: ${vital.heartRate ?? '--'} bpm, SpO2 ${vital.spo2 ?? '--'}%.` : ''}
                      </p>
                      <div className="row between end">
                        <small className="strong">
                          Người thân: {a.familyMemberName || '—'} ·<br />
                          {a.familyMemberPhone || 'Chưa có SĐT'}
                        </small>
                        <Button variant="tint" icon="person" onClick={() => detail(a.elderId)}>Xem hồ sơ</Button>
                      </div>
                    </div>
                  </div>
                  <div className="card-actions between">
                    <div className="row">
                      <Button
                        variant="danger"
                        icon="e911_emergency"
                        className="lg"
                        onClick={() => {
                          const emergency = elderObj?.localEmergencyPhone || '115';
                          window.location.href = `tel:${emergency}`;
                          notify(`Đang gọi cấp cứu ${emergency}...`);
                        }}
                      >
                        Gọi 115
                      </Button>
                      <Button variant="primary" icon="call" className="lg" onClick={() => call(a.elderId)}>
                        Gọi người thân
                      </Button>
                    </div>
                    <Button
                      variant="soft"
                      icon="check_circle"
                      className="lg"
                      disabled={busyId === a.id}
                      onClick={() => handleResolve(a.id)}
                    >
                      {busyId === a.id ? 'Đang lưu...' : 'Xác nhận an toàn'}
                    </Button>
                  </div>
                </article>
              );
            }

            return (
              <article className="card alert" key={a.id}>
                <div className="alert-row">
                  <span className={`square ${isResolved ? 'green' : meta.tone}`}>
                    <Icon name={meta.icon} size={20} />
                  </span>
                  <div className="grow">
                    <div className="row wrap">
                      <b>{a.elderName}{age ? ` (${age}t)` : ''}</b>
                      <Badge tone={meta.tone}>{meta.tag}</Badge>
                      <Badge tone={statusMeta.tone}>{statusMeta.label}</Badge>
                    </div>
                    <p>{meta.desc} ({formatTime(a.createdAt)})</p>
                  </div>
                  <Button variant="tint" onClick={() => detail(a.elderId)}>Xem hồ sơ</Button>
                </div>
                {!isResolved && (
                  <div className="card-actions">
                    <Button variant="primary" onClick={() => (meta.group === 'camera' ? watch(a.elderId) : call(a.elderId))}>
                      {meta.group === 'camera' ? 'Kiểm tra Camera' : 'Gọi người thân'}
                    </Button>
                    <Button disabled={busyId === a.id} onClick={() => handleResolve(a.id)}>
                      {busyId === a.id ? 'Đang lưu...' : 'Đánh dấu đã xử lý'}
                    </Button>
                  </div>
                )}
              </article>
            );
          })}
        </div>

        <section className="card flush">
          <div className="card-head line">
            <h2><Icon name="family_restroom" size={20} />Hồ sơ gia đình đang trực</h2>
            <Badge>{filteredElders.length} hộ</Badge>
          </div>
          {!filteredElders.length && (
            <div className="card empty">Chưa có hộ gia đình nào được phân công cho Staff này.</div>
          )}
          {filteredElders.map((f) => {
            const health = elderHealthBadge(f);
            const letter = (f.fullName || 'E').trim().charAt(0).toUpperCase();
            return (
              <div className="family" key={f.id}>
                <div className="row">
                  <Avatar letter={letter} tone={health.tone} />
                  <div className="grow">
                    <b>{f.fullName}</b>
                    <small>
                      {f.cameraSerial || f.smartwatchSerial || 'Thiết bị AI'} · Đồng hồ:{' '}
                      {f.latestVital ? `${f.latestVital.heartRate} bpm` : 'Chưa đo'}
                    </small>
                  </div>
                  <Badge tone={health.tone}>{health.label}</Badge>
                </div>
                <div className="row between">
                  <small>Gia đình: {f.familyMemberName || '—'} · {f.familyMemberPhone || '—'}</small>
                  <div className="row tight">
                    <Button onClick={() => detail(f.id)}>Xem hồ sơ</Button>
                    {f.cameraSerial && (
                      <Button variant={health.tone === 'red' ? 'danger' : 'primary'} onClick={() => watch(f.id)}>
                        {health.tone === 'red' ? 'Xử lý SOS' : 'Xem Camera'}
                      </Button>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
        </section>
      </div>
    </>
  );
}

export function StaffFamilies() {
  const { elders, match } = useStore();
  const { detail, call, watch } = useElderActions();
  const [tab, setTab] = useState('all');

  const needsAttention = (f) => f.activeAlerts?.length > 0 || Boolean(f.latestVital?.isViolated);
  const attentionCount = elders.filter(needsAttention).length;

  const list = elders.filter((f) => {
    const tabOk = tab === 'all' || (tab === 'warn' ? needsAttention(f) : !needsAttention(f));
    return tabOk && match(f.fullName, f.cameraSerial, f.familyMemberPhone, f.familyMemberName, f.homeAddress);
  });

  const vitalClass = { red: 'danger-text', orange: 'warn-text', blue: 'ok-text', green: 'ok-text' };

  return (
    <>
      <PageHead
        title="Hồ sơ Hộ gia đình"
        sub="Thông tin người cao tuổi, người thân liên hệ, thiết bị Camera & Đồng hồ AI lấy từ hệ thống"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${elders.length})`],
            ['warn', `Cần chú ý (${attentionCount})`],
            ['ok', `Ổn định (${elders.length - attentionCount})`],
          ]}
        />
      </PageHead>
      <div className="card flush">
        <Table head={['Người cao tuổi & Địa chỉ', 'Người thân liên hệ', 'Camera & Đồng hồ AI', 'Trạng thái', 'Thao tác']}>
          {list.map((f) => {
            const age = calcAge(f.dateOfBirth);
            const health = elderHealthBadge(f);
            const letter = (f.fullName || 'E').trim().charAt(0).toUpperCase();
            return (
              <tr key={f.id}>
                <td>
                  <div className="row">
                    <Avatar letter={letter} tone={health.tone} />
                    <div>
                      <b>{f.fullName}{age ? ` (${age}t)` : ''}</b>
                      <small>{f.homeAddress || '—'}</small>
                    </div>
                  </div>
                </td>
                <td>
                  <b>{f.familyMemberName || '—'} ({f.relationshipWithFamily || 'Gia đình'})</b>
                  <small>{f.familyMemberPhone || f.localEmergencyPhone || '—'}</small>
                </td>
                <td>
                  {f.cameraSerial ? `${f.cameraSerial} · ${f.cameraRoom || 'Phòng'}` : f.smartwatchSerial || 'Chưa gắn thiết bị'}
                  <small className={vitalClass[health.tone]}>
                    {f.latestVital
                      ? `Đồng hồ: ${f.latestVital.heartRate} bpm · SpO2 ${f.latestVital.spo2}%`
                      : 'Chưa có bản ghi sinh hiệu'}
                  </small>
                </td>
                <td><Badge tone={health.tone}>{health.label}</Badge></td>
                <td>
                  <div className="row tight right">
                    <Button onClick={() => detail(f.id)}>Xem chi tiết</Button>
                    {health.tone === 'red' && f.cameraSerial && (
                      <Button variant="danger" onClick={() => watch(f.id)}>Xử lý SOS</Button>
                    )}
                    {health.tone === 'orange' && (
                      <Button variant="primary" onClick={() => call(f.id)}>Gọi người thân</Button>
                    )}
                  </div>
                </td>
              </tr>
            );
          })}
        </Table>
      </div>
    </>
  );
}
