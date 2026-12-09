import { useCallback, useEffect, useState } from 'react';
import {
  listCaregivers,
  listElders,
  listMonitoringStaff,
  updateCaregiverRecruitment,
  updateElderManagement,
} from '../api.js';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { profiles as mockProfiles, roleTone } from '../data/mock.js';
import { useStore } from '../store.jsx';
import { Overview } from './shared.jsx';

const GENDER_LABELS = { MALE: 'Nam', FEMALE: 'Nữ', OTHER: 'Khác' };
const SHIFT_LABELS = { MORNING: 'Ca sáng', AFTERNOON: 'Ca chiều', NIGHT: 'Ca tối' };
const ELDER_STATUS_LABELS = {
  ACTIVE: 'Đang theo dõi',
  INACTIVE: 'Tạm ngưng',
  PENDING_VERIFY: 'Chờ xác minh',
};

export function ManagerHome() {
  const { applications, careFb } = useStore();
  const pendingFb = careFb.filter((f) => !f.done).length;
  return (
    <Overview
      tag="Tổng quan điều hành Manager"
      tagTone="teal"
      title="Mô tả vai trò & Thống kê vận hành"
      text="Manager chịu trách nhiệm phê duyệt hồ sơ tham gia hệ thống (Staff trực camera, Người chăm sóc dịch vụ ngoài và Family), phân công ca trực Camera, giám sát phân phối dịch vụ tại nhà và tiếp nhận phản hồi đánh giá về Người chăm sóc."
      side={['Trạng thái vận hành', '100% ca phủ kín', 'Cập nhật tức thì', 'ok-text']}
      stats={[
        ['Hồ sơ chờ duyệt', applications.length, 'Staff · Người chăm sóc · Family', 'pending_actions', 'orange', 'warn-text'],
        ['Gia đình đang phục vụ', '124', '+8 hộ trong tháng', 'family_restroom', 'teal', '', 'ok-text'],
        ['Nhân sự ca hôm nay', '22', '8 Staff cam · 14 Người chăm sóc', 'badge', 'purple'],
        ['Feedback Người chăm sóc', '4.9 ★', `${pendingFb} phản hồi chờ ghi nhận`, 'reviews', 'green', 'ok-text', 'warn-text'],
      ]}
      panels={[
        {
          title: 'Hồ sơ chờ duyệt',
          icon: 'how_to_reg',
          badge: `${applications.length} hồ sơ`,
          tone: 'orange',
          to: '/manager/approvals',
          link: 'Đi tới màn hình Phê duyệt',
          rows: ['Staff', 'Caregiver', 'Family'].map((g) => [
            g === 'Staff' ? 'Staff trực camera' : g === 'Caregiver' ? 'Người chăm sóc dịch vụ' : 'Hồ sơ Family mới',
            `${applications.filter((a) => a.group === g).length} hồ sơ`,
          ]),
        },
        {
          title: 'Phân công ca hôm nay',
          icon: 'assignment_ind',
          badge: 'Ổn định',
          tone: 'teal',
          to: '/manager/assignments',
          link: 'Đi tới màn hình Phân công',
          rows: [
            ['Trực Camera (Sáng / Chiều / Tối)', '8 / 8 Staff', 'ok-text'],
            ['Ca tắm rửa & dọn dẹp tự động', '18 ca hôm nay'],
            ['Ca cần điều phối lại', '0 ca', 'ok-text'],
          ],
        },
        {
          title: 'Feedback Người chăm sóc',
          icon: 'reviews',
          badge: '27 lượt',
          tone: 'green',
          to: '/manager/feedback',
          link: 'Đi tới màn hình Feedback',
          rows: [
            ['Đánh giá 5 sao', '22 lượt (81.5%)', 'ok-text'],
            ['Đánh giá 4 sao & góp ý giờ giấc', '5 lượt'],
            ['Chờ Manager ghi nhận', `${pendingFb} phản hồi`, 'warn-text'],
          ],
        },
      ]}
    />
  );
}

export function Approvals() {
  const { applications, setApplications, match, notify, setModal } = useStore();
  const [tab, setTab] = useState('all');
  const [apiCaregivers, setApiCaregivers] = useState([]);

  const loadPendingCaregivers = useCallback(async () => {
    try {
      const res = await listCaregivers({ recruitmentStatus: 'PENDING', page: 0, size: 50 });
      const mapped = (res?.items || []).map((c) => ({
        id: `cg-${c.id}`,
        apiId: c.id,
        group: 'Caregiver',
        name: c.fullName,
        info: `${c.phone}${c.personalBio ? ` · ${c.personalBio}` : ' · Đăng ký từ Mobile'}`,
        role: 'Người chăm sóc',
        docs: Array.isArray(c.skills) && c.skills.length
          ? c.skills.join(', ')
          : 'Tài khoản bước 1 · Chờ bổ sung giấy tờ',
      }));
      setApiCaregivers(mapped);
    } catch {
      setApiCaregivers([]);
    }
  }, []);

  useEffect(() => {
    loadPendingCaregivers();
  }, [loadPendingCaregivers]);

  const combined = [
    ...apiCaregivers,
    ...applications.filter(
      (a) => !apiCaregivers.some((cg) => cg.info.includes(a.info.split('·')[0].trim()))
    ),
  ];

  const decide = async (item, ok) => {
    if (!ok && !window.confirm(`Xác nhận từ chối hồ sơ ${item.name}?`)) return;
    if (item.apiId) {
      try {
        await updateCaregiverRecruitment(item.apiId, ok ? 'APPROVED' : 'REJECTED');
        notify(`${ok ? 'Đã duyệt' : 'Đã từ chối'} hồ sơ ${item.name}.`);
        loadPendingCaregivers();
      } catch (err) {
        notify(err.message || 'Không thể cập nhật trạng thái xét duyệt.');
      }
      return;
    }
    setApplications(applications.filter((a) => a.id !== item.id));
    notify(`${ok ? 'Đã duyệt' : 'Đã từ chối'} hồ sơ ${item.name}.`);
  };

  const count = (g) => combined.filter((a) => a.group === g).length;
  const list = combined.filter(
    (a) => (tab === 'all' || a.group === tab) && match(a.name, a.info, a.role, a.docs)
  );

  return (
    <>
      <PageHead
        title="Thao tác Phê duyệt hồ sơ"
        sub="Xét duyệt giấy tờ của Staff trực camera, Người chăm sóc dịch vụ tại nhà và hồ sơ đăng ký Family"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${combined.length})`],
            ['Staff', `Staff (${count('Staff')})`],
            ['Caregiver', `Người chăm sóc (${count('Caregiver')})`],
            ['Family', `Family (${count('Family')})`],
          ]}
        />
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2>Danh sách hồ sơ chờ Manager phê duyệt</h2>
          <Badge tone="orange">{list.length} hồ sơ chờ xử lý</Badge>
        </div>
        <Table
          head={['Ứng viên / Hộ gia đình', 'Vai trò', 'Hồ sơ đính kèm', 'Thao tác phê duyệt']}
          empty="Tất cả hồ sơ trong mục này đã được xử lý."
        >
          {list.map((a) => (
            <tr key={a.id}>
              <td><b>{a.name}</b><small>{a.info}</small></td>
              <td><Badge tone={roleTone[a.role] || 'teal'}>{a.role}</Badge></td>
              <td>{a.docs}</td>
              <td>
                <div className="row tight right">
                  <Button
                    variant="outline"
                    onClick={() =>
                      setModal({
                        title: `Hồ sơ ${a.name}`,
                        rows: [
                          ['Vai trò', a.role],
                          ['Thông tin', a.info],
                          ['Giấy tờ', a.docs],
                        ],
                      })
                    }
                  >
                    Xem hồ sơ
                  </Button>
                  <Button variant="primary" onClick={() => decide(a, true)}>Duyệt</Button>
                  <Button variant="danger-soft" onClick={() => decide(a, false)}>Từ chối</Button>
                </div>
              </td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}

const Slot = ({ title, sub, badge, tone, children }) => (
  <div className={`slot ${children ? 'open' : ''}`}>
    <div className="row between">
      <div><b>{title}</b><small>{sub}</small></div>
      <Badge tone={tone}>{badge}</Badge>
    </div>
    {children}
  </div>
);

export function Assignments() {
  const { notify } = useStore();
  const [staff, setStaff] = useState('Chọn Staff cho Ca khuya (22:00 – 06:00)');
  const [assigned, setAssigned] = useState(false);

  return (
    <>
      <PageHead
        title="Thao tác Phân công công việc"
        sub="Chia ca trực Camera cho Staff và giám sát hệ thống tự động phân phối ca Người chăm sóc tại nhà"
      />
      <div className="assign-grid">
        <section className="card">
          <div className="card-head">
            <h2><Icon name="videocam" size={20} />Phân công Staff trực Camera</h2>
            <b className="primary-text">3 ca / ngày</b>
          </div>
          <Slot
            title="Ca sáng (06:00 – 14:00) · Cụm A & B"
            sub="Phụ trách: Lê Minh Khoa, Vũ Hải Yến"
            badge="Đã gán 2/2"
            tone="green"
          />
          <Slot
            title="Ca tối (18:00 – 22:00) · Cụm A & B"
            sub="Phụ trách: Nguyễn Minh Tuấn, Trần Thu Hà"
            badge="Đang trực"
            tone="green"
          />
          <Slot
            title="Ca khuya (22:00 – 06:00) · Cụm B"
            sub={assigned ? `Đã gán: ${staff}` : 'Thiếu 01 Staff trực dự phòng SOS'}
            badge={assigned ? 'Đã gán đủ' : 'Cần gán thêm'}
            tone={assigned ? 'green' : 'orange'}
          >
            {!assigned && (
              <div className="row">
                <select className="grow" value={staff} onChange={(e) => setStaff(e.target.value)}>
                  <option>Chọn Staff cho Ca khuya (22:00 – 06:00)</option>
                  <option>Phạm Quốc Huy (Rảnh ca)</option>
                  <option>Đỗ Hoàng Long (Mới duyệt)</option>
                </select>
                <Button
                  variant="primary"
                  onClick={() => {
                    if (staff.startsWith('Chọn')) return notify('Vui lòng chọn nhân sự trước khi gán.');
                    setAssigned(true);
                    notify(`Đã gán ${staff} vào Ca khuya.`);
                  }}
                >
                  Gán ca
                </Button>
              </div>
            )}
          </Slot>
        </section>

        <section className="card">
          <div className="card-head">
            <h2><Icon name="auto_awesome" size={20} />Hệ thống tự động chia ca Người chăm sóc</h2>
            <Badge>Tự động phân phối</Badge>
          </div>
          <Slot
            title="Tắm rửa hỗ trợ · Bác Lan (14:00)"
            sub="Hệ thống tự gán: ĐD. Nguyễn Thị Hoa (cách 1.4 km)"
            badge="Đã tự chia"
            tone="teal"
          />
          <Slot
            title="Dọn dẹp nhà cửa · Ông Hùng (09:00)"
            sub="Hệ thống tự gán: Người chăm sóc Trần Mai · Đã check-in"
            badge="Đang thực hiện"
            tone="green"
          />
          <p className="foot-note">
            Ca dịch vụ ngoài (tắm rửa, dọn dẹp...) được hệ thống tự động ghép theo vị trí & kỹ năng; Manager chỉ can thiệp khi Người chăm sóc báo bận đột xuất.
          </p>
        </section>
      </div>
    </>
  );
}

function EditEmergencyContactModal({ elder, staffList, onSaved }) {
  const { setModal, notify } = useStore();
  const [emergencyPhone, setEmergencyPhone] = useState(elder.localEmergencyPhone || '');
  const [assignedStaffId, setAssignedStaffId] = useState(elder.assignedStaffId || '');
  const [profileStatus, setProfileStatus] = useState(elder.profileStatus || 'ACTIVE');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    setSaving(true);
    try {
      await updateElderManagement(elder.id, {
        localEmergencyPhone: emergencyPhone.trim(),
        assignedStaffId: assignedStaffId || '',
        profileStatus,
      });
      setModal(null);
      notify(`Đã cập nhật SĐT khẩn cấp & phân công cho hồ sơ ${elder.fullName}.`);
      onSaved();
    } catch (err) {
      setError(err.message || 'Không thể lưu cập nhật.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <form className="form" onSubmit={submit}>
      <div className="kv">
        <span>Người cao tuổi</span>
        <b>{elder.fullName}</b>
      </div>
      <div className="kv">
        <span>Liên hệ đăng ký</span>
        <b>
          {elder.selfRegistered || !elder.familyMemberId
            ? `Tự đăng ký độc lập · ${elder.phone || elder.localEmergencyPhone || ''}`
            : `${elder.familyMemberName || elder.fullName} (${elder.relationshipWithFamily || 'Gia đình'}) · ${elder.familyMemberPhone || ''}`}
        </b>
      </div>

      <label>
        SĐT Liên hệ khẩn cấp (để Staff gọi ngay khi có SOS) *
        <input
          required
          value={emergencyPhone}
          onChange={(e) => setEmergencyPhone(e.target.value)}
          placeholder="VD: 0912345678 hoặc 115"
        />
      </label>

      <label>
        Phân công Staff trực Camera
        <select value={assignedStaffId} onChange={(e) => setAssignedStaffId(e.target.value)}>
          <option value="">-- Chưa phân công Staff --</option>
          {staffList.map((st) => (
            <option key={st.id} value={st.id}>
              {st.fullName} ({SHIFT_LABELS[st.workShift] || st.workShift} · {st.email})
            </option>
          ))}
        </select>
      </label>

      <label>
        Trạng thái hồ sơ
        <select value={profileStatus} onChange={(e) => setProfileStatus(e.target.value)}>
          <option value="ACTIVE">Đang theo dõi</option>
          <option value="PENDING_VERIFY">Chờ xác minh</option>
          <option value="INACTIVE">Tạm ngưng</option>
        </select>
      </label>

      {error && <div className="form-msg">{error}</div>}
      <button type="submit" className="btn primary block big" disabled={saving}>
        {saving ? 'Đang lưu...' : 'Lưu SĐT Khẩn cấp & Phân công'}
      </button>
    </form>
  );
}

export function Profiles() {
  const { match, setModal } = useStore();
  const [tab, setTab] = useState('all');
  const [elders, setElders] = useState([]);
  const [staffs, setStaffs] = useState([]);
  const [caregivers, setCaregivers] = useState([]);

  const loadAll = useCallback(async () => {
    const [eRes, stRes, cgRes] = await Promise.allSettled([
      listElders({ page: 0, size: 100 }),
      listMonitoringStaff({ page: 0, size: 100 }),
      listCaregivers({ page: 0, size: 100 }),
    ]);
    if (eRes.status === 'fulfilled') setElders(eRes.value?.items || []);
    if (stRes.status === 'fulfilled') setStaffs(stRes.value?.items || []);
    if (cgRes.status === 'fulfilled') setCaregivers(cgRes.value?.items || []);
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const apiRows = [
    ...elders.map((e) => ({
      key: `elder-${e.id}`,
      group: 'Gia đình',
      name: e.fullName,
      info: `${e.selfRegistered || !e.relationshipWithFamily ? `Tự đăng ký độc lập · SĐT: ${e.phone || e.localEmergencyPhone || 'Chưa lưu'}` : `Đại diện: ${e.familyMemberName || 'Gia đình'} (${e.relationshipWithFamily})`} · SĐT khẩn: ${e.localEmergencyPhone || e.phone || e.familyMemberPhone || 'Chưa lưu'}`,
      scope: `${e.assignedStaffName ? `Staff: ${e.assignedStaffName}` : 'Chưa gán Staff'} · ${e.homeAddress}`,
      status: ELDER_STATUS_LABELS[e.profileStatus] || 'Đang theo dõi',
      tone: e.profileStatus === 'INACTIVE' ? 'red' : 'green',
      elder: e,
    })),
    ...staffs.map((s) => ({
      key: `staff-${s.id}`,
      group: 'Staff trực camera',
      name: s.fullName,
      info: `${s.email} · ${s.phone || ''}`,
      scope: `Trực Camera AI · ${SHIFT_LABELS[s.workShift] || s.workShift || 'Ca trực'}`,
      status: s.accountStatus === 'ACTIVE' ? 'Đang trực' : 'Tạm khóa',
      tone: s.accountStatus === 'ACTIVE' ? 'green' : 'red',
    })),
    ...caregivers.map((c) => ({
      key: `cg-${c.id}`,
      group: 'Người chăm sóc',
      name: c.fullName,
      info: `${c.phone}${c.email ? ` · ${c.email}` : ''}`,
      scope: c.personalBio || 'Chăm sóc tại nhà · Hỗ trợ sinh hoạt',
      status: c.recruitmentStatus === 'APPROVED' ? 'Sẵn sàng nhận ca' : 'Chờ xét duyệt',
      tone: c.recruitmentStatus === 'APPROVED' ? 'green' : 'orange',
    })),
  ];

  const sourceRows = apiRows.length > 0
    ? apiRows
    : mockProfiles.map((p, idx) => ({ ...p, key: `mock-${idx}` }));

  const list = sourceRows.filter(
    (p) => (tab === 'all' || p.group.startsWith(tab)) && match(p.name, p.info, p.group, p.scope, p.status)
  );

  const countGroup = (prefix) => sourceRows.filter((p) => p.group.startsWith(prefix)).length;

  return (
    <>
      <PageHead
        title="Hồ sơ chung hệ thống"
        sub="Chọn nhóm đối tượng để xem danh sách và thông tin chi tiết của Gia đình, Staff trực camera và Người chăm sóc"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${sourceRows.length})`],
            ['Gia đình', `Gia đình (${countGroup('Gia đình')})`],
            ['Staff', `Staff (${countGroup('Staff')})`],
            ['Người chăm sóc', `Người chăm sóc (${countGroup('Người chăm sóc')})`],
          ]}
        />
      </PageHead>
      <div className="card flush">
        <div className="card-head pad">
          <h2><Icon name="folder_shared" size={20} />Danh sách hồ sơ đang hoạt động</h2>
          <small className="strong">Hiển thị {list.length} hồ sơ</small>
        </div>
        <Table head={['Họ tên / Gia đình', 'Nhóm hồ sơ', 'Phạm vi / Thiết bị', 'Trạng thái', 'Thao tác']}>
          {list.map((p) => (
            <tr key={p.key}>
              <td className="col-name"><b>{p.name}</b><small>{p.info}</small></td>
              <td><Badge tone={roleTone[p.group] || 'teal'}>{p.group}</Badge></td>
              <td>{p.scope}</td>
              <td><Badge tone={p.tone}>{p.status}</Badge></td>
              <td>
                <div className="row tight right">
                  <Button
                    variant="outline"
                    onClick={() =>
                      setModal({
                        title: p.name,
                        rows: p.elder
                          ? [
                              ['Họ tên Người cao tuổi', p.elder.fullName],
                              ['Ngày sinh & Giới tính', `${p.elder.dateOfBirth || 'N/A'} · ${GENDER_LABELS[p.elder.gender] || p.elder.gender}`],
                              ['Hình thức đăng ký', p.elder.selfRegistered || !p.elder.relationshipWithFamily ? 'Người cao tuổi tự đăng ký (Không có Family Member)' : `Có thành viên gia đình (${p.elder.relationshipWithFamily})`],
                              ['Tài khoản / SĐT đăng ký', p.elder.selfRegistered || !p.elder.familyMemberId ? `${p.elder.fullName} · ${p.elder.phone || ''}` : `${p.elder.familyMemberName || ''} · ${p.elder.familyMemberPhone || ''}`],
                              ['Địa chỉ nhà', p.elder.homeAddress],
                              ['SĐT khẩn cấp đã lưu', p.elder.localEmergencyPhone || 'Chưa cập nhật'],
                              ['Staff trực Camera', p.elder.assignedStaffName || 'Chưa phân công'],
                              ['Trạng thái', p.status],
                            ]
                          : [
                              ['Nhóm hồ sơ', p.group],
                              ['Thông tin', p.info],
                              ['Phạm vi / Thiết bị', p.scope],
                              ['Trạng thái', p.status],
                            ],
                      })
                    }
                  >
                    Xem chi tiết
                  </Button>
                  {p.elder && (
                    <Button
                      variant="primary"
                      onClick={() =>
                        setModal({
                          title: `SĐT Khẩn cấp & Phân công · ${p.elder.fullName}`,
                          content: (
                            <EditEmergencyContactModal
                              elder={p.elder}
                              staffList={staffs}
                              onSaved={loadAll}
                            />
                          ),
                        })
                      }
                    >
                      SĐT khẩn cấp
                    </Button>
                  )}
                </div>
              </td>
            </tr>
          ))}
        </Table>
      </div>
    </>
  );
}

export function CaregiverFeedback() {
  const { careFb, setCareFb, match, notify } = useStore();
  const [tab, setTab] = useState('all');
  const pending = careFb.filter((f) => !f.done).length;
  const list = careFb.filter(
    (f) => (tab === 'all' || (tab === 'done') === f.done) && match(f.title, f.from, f.text)
  );
  return (
    <>
      <PageHead
        title="Tiếp nhận & Xử lý Feedback Người chăm sóc"
        sub="Manager theo dõi đánh giá của Family về chất lượng dịch vụ Người chăm sóc tại nhà"
      >
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['all', `Tất cả (${careFb.length})`],
            ['wait', `Chờ ghi nhận (${pending})`],
            ['done', `Đã ghi nhận (${careFb.length - pending})`],
          ]}
        />
      </PageHead>
      <div className="grid-2">
        {list.map((f) => (
          <article className="card feedback" key={f.id}>
            <div className="row between">
              <b>{f.title}</b>
              <Badge tone={f.done ? 'green' : 'orange'}>
                {f.stars}★ · {f.done ? 'Đã ghi nhận' : 'Chờ ghi nhận'}
              </Badge>
            </div>
            <p>"{f.text}"</p>
            <small>{f.from}</small>
            <div className="card-actions">
              {f.done ? (
                <b className="ok-text saved">Đã lưu hồ sơ thi đua</b>
              ) : (
                <Button
                  variant="primary"
                  onClick={() => {
                    setCareFb(careFb.map((x) => (x.id === f.id ? { ...x, done: true } : x)));
                    notify('Đã ghi nhận phản hồi.');
                  }}
                >
                  Ghi nhận phản hồi
                </Button>
              )}
            </div>
          </article>
        ))}
      </div>
    </>
  );
}
