import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { useStore } from '../store.jsx';

const STORAGE_KEY = 'carenest.admin.packageConfig.v1';

const DEFAULT_CONFIG = {
  basic: {
    code: 'BASIC_24M',
    name: 'Gói Cơ bản 24 tháng',
    active: true,
    devicePrice: 6000000,
    monthlyFee: 500000,
    durationMonths: 24,
    includeFirstMonth: true,
    allowCancel: true,
    requireManagerContactOnCancel: true,
    managerHotlineName: 'Lê Thu Quản Lý (Tổng đài Manager)',
    managerHotlinePhone: '0903000333',
    description: 'Sở hữu bộ Camera AI + Smartwatch AI, giám sát 24/7 và tổng đài hỗ trợ khẩn cấp.',
  },
  trial: {
    code: 'TRIAL_3M',
    name: 'Gói Dùng thử 3 tháng',
    active: true,
    devicePrice: 6000000,
    trialMonths: 3,
    trialServiceFee: 0,
    refundRatePercent: 70,
    graceDays: 7,
    postTrialMonthlyFee: 500000,
    allowCancel: true,
    requireManagerContactOnCancel: false,
    description: 'Miễn phí dịch vụ 3 tháng đầu, hoàn cố định 70% tiền thiết bị nếu trả cuối kỳ dùng thử.',
  },
  qr: {
    simMode: 'AUTO',
    autoConfirmSeconds: 10,
    orderExpireHours: 24,
    transferPrefix: 'CN-',
    bankName: 'Vietcombank · CN Hà Nội',
    accountName: 'CONG TY CO PHAN CARENEST',
    accountNumber: '1029384756',
    qrImageUrl: '',
  },
  policy: {
    upgradeFundRatePercent: 20,
    trialReturnFundShare: 400000,
    gradeADeductionPercent: 0,
    gradeBDeductionPercent: 5,
    gradeCDeductionPercent: 50,
    missingAccessoryFee: 150000,
    lostDeviceDeductionPercent: 100,
  },
  customPackages: [],
};

const DEPRECIATION_MONTHS = [1, 2, 3, 4, 6, 9, 12, 18, 24];

function loadConfig() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return DEFAULT_CONFIG;
    const parsed = JSON.parse(raw);
    return {
      basic: { ...DEFAULT_CONFIG.basic, ...(parsed.basic || {}) },
      trial: { ...DEFAULT_CONFIG.trial, ...(parsed.trial || {}) },
      qr: { ...DEFAULT_CONFIG.qr, ...(parsed.qr || {}) },
      policy: { ...DEFAULT_CONFIG.policy, ...(parsed.policy || {}) },
      customPackages: Array.isArray(parsed.customPackages) ? parsed.customPackages : [],
    };
  } catch {
    return DEFAULT_CONFIG;
  }
}

function formatVnd(amount) {
  const num = Number(amount) || 0;
  return `${Math.round(num).toLocaleString('vi-VN')}đ`;
}

function formatDateTime(iso) {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  });
}

function CreatePackageModal({ existingCodes, onCreate, onClose }) {
  const [kind, setKind] = useState('STANDARD');
  const [code, setCode] = useState(() => `PKG_${Date.now().toString().slice(-4)}`);
  const [name, setName] = useState('');
  const [devicePrice, setDevicePrice] = useState(6000000);
  const [monthlyFee, setMonthlyFee] = useState(500000);
  const [durationMonths, setDurationMonths] = useState(12);
  const [includeFirstMonth, setIncludeFirstMonth] = useState(true);
  const [trialMonths, setTrialMonths] = useState(3);
  const [trialServiceFee, setTrialServiceFee] = useState(0);
  const [refundRatePercent, setRefundRatePercent] = useState(70);
  const [graceDays, setGraceDays] = useState(7);
  const [description, setDescription] = useState('');
  const [error, setError] = useState('');

  const handleSubmit = (e) => {
    e.preventDefault();
    const cleanCode = code.trim().toUpperCase().replace(/\s+/g, '_');
    const cleanName = name.trim();
    if (!cleanCode) {
      setError('Vui lòng nhập mã gói dịch vụ.');
      return;
    }
    if (existingCodes.includes(cleanCode)) {
      setError(`Mã gói "${cleanCode}" đã tồn tại. Vui lòng chọn mã khác.`);
      return;
    }
    if (!cleanName) {
      setError('Vui lòng nhập tên gói dịch vụ.');
      return;
    }

    onCreate({
      id: `pkg-${Date.now()}`,
      kind,
      code: cleanCode,
      name: cleanName,
      active: true,
      devicePrice: Math.max(0, Number(devicePrice) || 0),
      monthlyFee: Math.max(0, Number(monthlyFee) || 0),
      durationMonths: Math.max(1, Number(durationMonths) || 12),
      includeFirstMonth,
      trialMonths: Math.max(1, Number(trialMonths) || 3),
      trialServiceFee: Math.max(0, Number(trialServiceFee) || 0),
      refundRatePercent: Math.min(100, Math.max(1, Number(refundRatePercent) || 70)),
      graceDays: Math.max(1, Number(graceDays) || 7),
      description:
        description.trim() ||
        (kind === 'TRIAL'
          ? 'Gói dùng thử có chính sách hoàn trả thiết bị theo tỷ lệ cố định.'
          : 'Gói dịch vụ giám sát Camera AI & Smartwatch AI định kỳ.'),
    });
  };

  return (
    <form className="form" onSubmit={handleSubmit}>
      {error && (
        <div className="alert-banner danger" role="alert">
          <Icon name="error" size={18} />
          {error}
        </div>
      )}

      <div>
        <span className="field-label">Loại gói dịch vụ</span>
        <div className="segment role" style={{ marginTop: 6 }}>
          <button
            type="button"
            className={kind === 'STANDARD' ? 'on' : ''}
            onClick={() => setKind('STANDARD')}
          >
            <Icon name="verified" size={17} />
            Gói cam kết định kỳ
          </button>
          <button
            type="button"
            className={kind === 'TRIAL' ? 'on' : ''}
            onClick={() => setKind('TRIAL')}
          >
            <Icon name="schedule" size={17} />
            Gói dùng thử có hoàn tiền
          </button>
        </div>
      </div>

      <div className="grid-2" style={{ marginTop: 10 }}>
        <label>
          Mã gói *
          <input
            required
            placeholder="VD: PREMIUM_12M"
            value={code}
            onChange={(e) => {
              setCode(e.target.value);
              setError('');
            }}
          />
        </label>
        <label>
          Tên gói hiển thị *
          <input
            required
            placeholder="VD: Gói Cao cấp 12 tháng"
            value={name}
            onChange={(e) => {
              setName(e.target.value);
              setError('');
            }}
          />
        </label>
        <label>
          Giá bộ thiết bị (VNĐ)
          <input
            type="number"
            step={100000}
            min={0}
            value={devicePrice}
            onChange={(e) => setDevicePrice(Number(e.target.value))}
          />
        </label>
        <label>
          {kind === 'TRIAL' ? 'Phí dịch vụ sau dùng thử (VNĐ/tháng)' : 'Phí dịch vụ hàng tháng (VNĐ)'}
          <input
            type="number"
            step={50000}
            min={0}
            value={monthlyFee}
            onChange={(e) => setMonthlyFee(Number(e.target.value))}
          />
        </label>

        {kind === 'STANDARD' ? (
          <label>
            Thời hạn cam kết (tháng)
            <input
              type="number"
              min={1}
              max={60}
              value={durationMonths}
              onChange={(e) => setDurationMonths(Number(e.target.value))}
            />
          </label>
        ) : (
          <>
            <label>
              Thời gian dùng thử (tháng)
              <input
                type="number"
                min={1}
                max={12}
                value={trialMonths}
                onChange={(e) => setTrialMonths(Number(e.target.value))}
              />
            </label>
            <label>
              Phí dịch vụ trong kỳ dùng thử (VNĐ)
              <input
                type="number"
                step={50000}
                min={0}
                value={trialServiceFee}
                onChange={(e) => setTrialServiceFee(Number(e.target.value))}
              />
            </label>
            <label>
              Tỷ lệ hoàn khi trả cuối kỳ (%)
              <input
                type="number"
                min={10}
                max={100}
                value={refundRatePercent}
                onChange={(e) => setRefundRatePercent(Number(e.target.value))}
              />
            </label>
            <label>
              Số ngày ân hạn quyết định (ngày)
              <input
                type="number"
                min={1}
                max={30}
                value={graceDays}
                onChange={(e) => setGraceDays(Number(e.target.value))}
              />
            </label>
          </>
        )}
      </div>

      {kind === 'STANDARD' && (
        <div className="setting" style={{ marginTop: 4 }}>
          <div>
            <b>Thu phí dịch vụ tháng đầu khi mua gói</b>
            <small>Gộp phí tháng 1 vào hóa đơn thanh toán ban đầu</small>
          </div>
          <button
            type="button"
            role="switch"
            aria-checked={includeFirstMonth}
            aria-label="Thu phí tháng đầu"
            className={`switch ${includeFirstMonth ? 'on' : ''}`}
            onClick={() => setIncludeFirstMonth((v) => !v)}
          />
        </div>
      )}

      <label style={{ marginTop: 8 }}>
        Mô tả ngắn hiển thị cho khách hàng
        <textarea
          rows={2}
          placeholder="Nhập quyền lợi nổi bật của gói dịch vụ..."
          value={description}
          onChange={(e) => setDescription(e.target.value)}
        />
      </label>

      <div className="row" style={{ justifyContent: 'flex-end', gap: 8, marginTop: 14 }}>
        <Button variant="soft" onClick={onClose}>
          Hủy
        </Button>
        <Button variant="primary" type="submit" icon="add">
          Tạo gói dịch vụ
        </Button>
      </div>
    </form>
  );
}

export default function AdminServicePackages() {
  const { notify, match, setModal, accounts } = useStore();
  const [tab, setTab] = useState('packages');
  const [cfg, setCfg] = useState(loadConfig);
  const [savedAt, setSavedAt] = useState(null);

  const managerAccounts = useMemo(
    () =>
      (accounts || []).filter(
        (a) => (a.role || a.accountType) === 'MANAGER' && (a.phone || a.identifier)
      ),
    [accounts]
  );

  const [inventory, setInventory] = useState(null);
  const [invLoading, setInvLoading] = useState(false);
  const [invError, setInvError] = useState('');
  const [invTypeFilter, setInvTypeFilter] = useState('ALL');
  const [invStatusFilter, setInvStatusFilter] = useState('ALL');

  const updateSection = (section, field, value) => {
    setCfg((prev) => ({
      ...prev,
      [section]: { ...prev[section], [field]: value },
    }));
  };

  const handleSave = () => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(cfg));
      setSavedAt(new Date());
      notify('Đã lưu cấu hình gói dịch vụ & thanh toán QR.');
    } catch {
      notify('Không thể lưu cấu hình vào trình duyệt (vượt quá bộ nhớ lưu trữ).');
    }
  };

  const handleReset = () => {
    setCfg(DEFAULT_CONFIG);
    try {
      localStorage.removeItem(STORAGE_KEY);
    } catch {
      // Ignore storage errors
    }
    notify('Đã khôi phục cấu hình gói dịch vụ mặc định theo Kế hoạch v1.0.');
  };

  const handleQrFileChange = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      notify('Vui lòng chọn tệp hình ảnh (PNG, JPG, WebP).');
      return;
    }
    if (file.size > 2 * 1024 * 1024) {
      notify('Ảnh QR quá lớn (tối đa 2MB).');
      return;
    }
    const reader = new FileReader();
    reader.onload = () => {
      updateSection('qr', 'qrImageUrl', String(reader.result || ''));
      notify('Đã tải ảnh QR xem trước. Nhấn "Lưu cấu hình" để áp dụng.');
    };
    reader.readAsDataURL(file);
  };

  const loadInventory = useCallback(async () => {
    setInvLoading(true);
    setInvError('');
    try {
      const data = await carenestApi.getDeviceInventory();
      setInventory(data || null);
    } catch (err) {
      setInvError(err?.message || 'Không thể tải kho thiết bị từ máy chủ.');
    } finally {
      setInvLoading(false);
    }
  }, []);

  useEffect(() => {
    let cancelled = false;
    carenestApi.getDeviceInventory()
      .then((data) => {
        if (!cancelled) setInventory(data || null);
      })
      .catch((err) => {
        if (!cancelled) setInvError(err?.message || 'Không thể tải kho thiết bị từ máy chủ.');
      })
      .finally(() => {
        if (!cancelled) setInvLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  // Derived calculations matching Plan v1.0
  const basicInitialPayment =
    (Number(cfg.basic.devicePrice) || 0) +
    (cfg.basic.includeFirstMonth ? Number(cfg.basic.monthlyFee) || 0 : 0);
  const basicTotal24m =
    (Number(cfg.basic.devicePrice) || 0) +
    (Number(cfg.basic.monthlyFee) || 0) * (Number(cfg.basic.durationMonths) || 0);

  const trialDevicePrice = Number(cfg.trial.devicePrice) || 0;
  const trialRefundRate = Math.min(100, Math.max(1, Number(cfg.trial.refundRatePercent) || 70)) / 100;
  const trialRefundAmount = Math.round(trialDevicePrice * trialRefundRate);
  const trialNetCost = Math.max(0, trialDevicePrice - trialRefundAmount);
  const trialMonths = Math.max(1, Number(cfg.trial.trialMonths) || 3);
  const trialExtendedTotal24m =
    trialDevicePrice +
    (Number(cfg.trial.trialServiceFee) || 0) * trialMonths +
    (Number(cfg.trial.postTrialMonthlyFee) || 0) * Math.max(0, 24 - trialMonths);

  const monthlyUpgradeFund = Math.round(
    ((Number(cfg.basic.monthlyFee) || 0) * (Number(cfg.policy.upgradeFundRatePercent) || 0)) / 100
  );
  const upgradeFund24m = monthlyUpgradeFund * (Number(cfg.basic.durationMonths) || 24);

  const depreciationRows = useMemo(() => {
    return DEPRECIATION_MONTHS.map((m) => {
      const factor = Math.pow(trialRefundRate, m / trialMonths);
      const remaining = Math.round(trialDevicePrice * factor);
      const depreciation = Math.max(0, trialDevicePrice - remaining);
      return {
        month: m,
        ratePercent: (factor * 100).toFixed(1),
        remaining,
        depreciation,
        isTrialEnd: m === trialMonths,
      };
    });
  }, [trialDevicePrice, trialRefundRate, trialMonths]);

  const filteredInventory = useMemo(() => {
    const items = inventory?.items || [];
    return items.filter((item) => {
      if (invTypeFilter !== 'ALL' && item.deviceType !== invTypeFilter) return false;
      if (invStatusFilter !== 'ALL' && item.inventoryStatus !== invStatusFilter) return false;
      return match(
        item.serialNumber,
        item.modelName,
        item.deviceType,
        item.inventoryStatus,
        item.assignedElderName || '',
        item.assignedElderId || ''
      );
    });
  }, [inventory, invTypeFilter, invStatusFilter, match]);

  const updateCustomPackage = (id, field, value) => {
    setCfg((prev) => ({
      ...prev,
      customPackages: (prev.customPackages || []).map((pkg) =>
        pkg.id === id ? { ...pkg, [field]: value } : pkg
      ),
    }));
  };

  const removeCustomPackage = (id, pkgName) => {
    setCfg((prev) => {
      const next = {
        ...prev,
        customPackages: (prev.customPackages || []).filter((pkg) => pkg.id !== id),
      };
      try {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
      } catch {
        // Ignore storage errors
      }
      return next;
    });
    notify(`Đã xóa gói dịch vụ "${pkgName}".`);
  };

  const openAddPackageModal = () => {
    const existingCodes = [
      cfg.basic.code,
      cfg.trial.code,
      ...(cfg.customPackages || []).map((p) => p.code),
    ].map((c) => String(c || '').toUpperCase());

    setModal({
      title: 'Thêm gói dịch vụ mới',
      className: 'modal-wide',
      content: (
        <CreatePackageModal
          existingCodes={existingCodes}
          onClose={() => setModal(null)}
          onCreate={(newPkg) => {
            setCfg((prev) => {
              const next = {
                ...prev,
                customPackages: [...(prev.customPackages || []), newPkg],
              };
              try {
                localStorage.setItem(STORAGE_KEY, JSON.stringify(next));
                setSavedAt(new Date());
              } catch {
                // Ignore storage errors
              }
              return next;
            });
            setTab('packages');
            setModal(null);
            notify(`Đã thêm gói dịch vụ "${newPkg.name}" (${newPkg.code}).`);
          }}
        />
      ),
    });
  };

  const customPackages = cfg.customPackages || [];
  const totalPackagesCount = 2 + customPackages.length;
  const activeCount = [
    cfg.basic.active,
    cfg.trial.active,
    ...customPackages.map((p) => p.active),
  ].filter(Boolean).length;

  return (
    <>
      <PageHead
        title="Cấu hình Gói dịch vụ & Thanh toán QR"
        sub="Quản trị giá gói Cơ bản 24 tháng, Dùng thử 3 tháng, mã QR thanh toán giả lập, biểu đồ khấu hao và kho mã Serial thiết bị"
      >
        <div className="row" style={{ gap: 8 }}>
          <Button variant="outline" icon="add" onClick={openAddPackageModal}>
            Thêm gói dịch vụ
          </Button>
          <Button variant="soft" icon="restart_alt" onClick={handleReset}>
            Khôi phục mặc định
          </Button>
          <Button variant="primary" icon="save" className="lg" onClick={handleSave}>
            Lưu cấu hình
          </Button>
        </div>
      </PageHead>

      <div className="row between" style={{ marginBottom: 16, flexWrap: 'wrap', gap: 12 }}>
        <Tabs
          value={tab}
          onChange={setTab}
          items={[
            ['packages', `Gói dịch vụ (${activeCount}/${totalPackagesCount} đang bật)`],
            ['qr', 'Thanh toán QR giả lập'],
            ['policy', 'Khấu hao & Quỹ nâng cấp'],
            ['inventory', `Kho Serial thiết bị (${inventory?.items?.length ?? '…'})`],
          ]}
        />
        {savedAt && (
          <small style={{ color: 'var(--teal-700, #0f766e)', fontWeight: 600 }}>
            Đã lưu lúc {formatDateTime(savedAt.toISOString())}
          </small>
        )}
      </div>

      {tab === 'packages' && (
        <div className="grid-2 start">
          {/* Gói Cơ bản 24 tháng */}
          <section className="card">
            <div className="card-head">
              <h2>
                <Icon name="verified" size={20} />
                {cfg.basic.name}
              </h2>
              <Badge tone={cfg.basic.active ? 'green' : 'orange'}>
                {cfg.basic.active ? 'Đang mở bán' : 'Tạm ẩn'}
              </Badge>
            </div>

            <div className="setting" style={{ paddingTop: 0 }}>
              <div>
                <b>Trạng thái hiển thị trên Mobile App</b>
                <small>Mã gói: {cfg.basic.code}</small>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={cfg.basic.active}
                aria-label="Bật gói Cơ bản 24 tháng"
                className={`switch ${cfg.basic.active ? 'on' : ''}`}
                onClick={() => updateSection('basic', 'active', !cfg.basic.active)}
              />
            </div>

            <div className="grid-2 form" style={{ marginTop: 12 }}>
              <label>
                Tên gói hiển thị
                <input
                  value={cfg.basic.name}
                  onChange={(e) => updateSection('basic', 'name', e.target.value)}
                />
              </label>
              <label>
                Thời hạn cam kết (tháng)
                <input
                  type="number"
                  min={1}
                  max={60}
                  value={cfg.basic.durationMonths}
                  onChange={(e) => updateSection('basic', 'durationMonths', Number(e.target.value))}
                />
              </label>
              <label>
                Giá bộ thiết bị (VNĐ)
                <input
                  type="number"
                  step={100000}
                  min={0}
                  value={cfg.basic.devicePrice}
                  onChange={(e) => updateSection('basic', 'devicePrice', Number(e.target.value))}
                />
              </label>
              <label>
                Phí dịch vụ hàng tháng (VNĐ)
                <input
                  type="number"
                  step={50000}
                  min={0}
                  value={cfg.basic.monthlyFee}
                  onChange={(e) => updateSection('basic', 'monthlyFee', Number(e.target.value))}
                />
              </label>
            </div>

            <div className="setting">
              <div>
                <b>Thu phí dịch vụ tháng đầu khi mua gói</b>
                <small>Gộp phí tháng 1 vào hóa đơn thanh toán ban đầu</small>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={cfg.basic.includeFirstMonth}
                aria-label="Thu phí tháng đầu"
                className={`switch ${cfg.basic.includeFirstMonth ? 'on' : ''}`}
                onClick={() => updateSection('basic', 'includeFirstMonth', !cfg.basic.includeFirstMonth)}
              />
            </div>

            <div className="setting">
              <div>
                <b>Cho phép hủy đăng ký gói dài hạn</b>
                <small>Người dùng gửi yêu cầu hủy và liên hệ tổng đài Role Manager</small>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={cfg.basic.allowCancel !== false}
                aria-label="Cho phép hủy gói Cơ bản"
                className={`switch ${cfg.basic.allowCancel !== false ? 'on' : ''}`}
                onClick={() => updateSection('basic', 'allowCancel', !(cfg.basic.allowCancel !== false))}
              />
            </div>

            {cfg.basic.allowCancel !== false && (
              <div
                style={{
                  background: '#f8fafc',
                  border: '1px solid var(--line, #e2e8f0)',
                  borderRadius: 12,
                  padding: 12,
                  marginTop: 8,
                }}
              >
                <div className="row between" style={{ marginBottom: 8 }}>
                  <b style={{ fontSize: 13 }}>
                    <Icon name="support_agent" size={16} /> Tổng đài hỗ trợ hủy gói dài hạn (Role Manager)
                  </b>
                  <Badge tone="teal">Bắt buộc liên hệ Manager</Badge>
                </div>
                <div className="grid-2 form">
                  <label>
                    Tên Manager / Tổng đài
                    <input
                      value={cfg.basic.managerHotlineName || ''}
                      onChange={(e) => updateSection('basic', 'managerHotlineName', e.target.value)}
                      placeholder="VD: Lê Thu Quản Lý (Tổng đài Manager)"
                    />
                  </label>
                  <label>
                    Số điện thoại Manager để khách gọi *
                    <input
                      value={cfg.basic.managerHotlinePhone || ''}
                      onChange={(e) => updateSection('basic', 'managerHotlinePhone', e.target.value)}
                      placeholder="VD: 0903000333"
                    />
                  </label>
                </div>
                {managerAccounts.length > 0 && (
                  <div className="row" style={{ gap: 6, marginTop: 8, flexWrap: 'wrap' }}>
                    <small>Chọn nhanh tài khoản Manager:</small>
                    {managerAccounts.map((m) => {
                      const phone = m.phone || m.identifier;
                      return (
                        <button
                          key={m.id || phone}
                          type="button"
                          className="btn soft"
                          style={{ padding: '4px 10px', fontSize: 12 }}
                          onClick={() => {
                            updateSection('basic', 'managerHotlineName', `${m.fullName || 'Manager'} (Role Manager)`);
                            updateSection('basic', 'managerHotlinePhone', phone);
                          }}
                        >
                          {m.fullName || 'Manager'} · {phone}
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>
            )}

            <div className="form" style={{ marginTop: 8 }}>
              <label>
                Mô tả ngắn hiển thị cho khách hàng
                <textarea
                  rows={2}
                  value={cfg.basic.description}
                  onChange={(e) => updateSection('basic', 'description', e.target.value)}
                />
              </label>
            </div>

            <div className="info-box" style={{ marginTop: 12 }}>
              <div className="row between">
                <span>Thanh toán ban đầu (thiết bị {cfg.basic.includeFirstMonth ? '+ tháng 1' : ''})</span>
                <b>{formatVnd(basicInitialPayment)}</b>
              </div>
              <div className="row between">
                <span>Tổng chi phí trọn gói ({cfg.basic.durationMonths} tháng)</span>
                <b className="ok-text">{formatVnd(basicTotal24m)}</b>
              </div>
            </div>
          </section>

          {/* Gói Dùng thử 3 tháng */}
          <section className="card">
            <div className="card-head">
              <h2>
                <Icon name="schedule" size={20} />
                {cfg.trial.name}
              </h2>
              <Badge tone={cfg.trial.active ? 'teal' : 'orange'}>
                {cfg.trial.active ? 'Đang mở bán' : 'Tạm ẩn'}
              </Badge>
            </div>

            <div className="setting" style={{ paddingTop: 0 }}>
              <div>
                <b>Trạng thái hiển thị trên Mobile App</b>
                <small>Mã gói: {cfg.trial.code}</small>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={cfg.trial.active}
                aria-label="Bật gói Dùng thử 3 tháng"
                className={`switch ${cfg.trial.active ? 'on' : ''}`}
                onClick={() => updateSection('trial', 'active', !cfg.trial.active)}
              />
            </div>

            <div className="grid-2 form" style={{ marginTop: 12 }}>
              <label>
                Tên gói hiển thị
                <input
                  value={cfg.trial.name}
                  onChange={(e) => updateSection('trial', 'name', e.target.value)}
                />
              </label>
              <label>
                Thời gian dùng thử (tháng)
                <input
                  type="number"
                  min={1}
                  max={12}
                  value={cfg.trial.trialMonths}
                  onChange={(e) => updateSection('trial', 'trialMonths', Number(e.target.value))}
                />
              </label>
              <label>
                Giá cọc bộ thiết bị (VNĐ)
                <input
                  type="number"
                  step={100000}
                  min={0}
                  value={cfg.trial.devicePrice}
                  onChange={(e) => updateSection('trial', 'devicePrice', Number(e.target.value))}
                />
              </label>
              <label>
                Phí dịch vụ trong kỳ dùng thử (VNĐ)
                <input
                  type="number"
                  step={50000}
                  min={0}
                  value={cfg.trial.trialServiceFee}
                  onChange={(e) => updateSection('trial', 'trialServiceFee', Number(e.target.value))}
                />
              </label>
              <label>
                Tỷ lệ hoàn cố định khi trả cuối kỳ (%)
                <input
                  type="number"
                  min={10}
                  max={100}
                  value={cfg.trial.refundRatePercent}
                  onChange={(e) => updateSection('trial', 'refundRatePercent', Number(e.target.value))}
                />
              </label>
              <label>
                Số ngày ân hạn quyết định (ngày)
                <input
                  type="number"
                  min={1}
                  max={30}
                  value={cfg.trial.graceDays}
                  onChange={(e) => updateSection('trial', 'graceDays', Number(e.target.value))}
                />
              </label>
            </div>

            <div className="form" style={{ marginTop: 8 }}>
              <label>
                Phí dịch vụ sau khi chuyển sang gia hạn (VNĐ/tháng)
                <input
                  type="number"
                  step={50000}
                  min={0}
                  value={cfg.trial.postTrialMonthlyFee}
                  onChange={(e) => updateSection('trial', 'postTrialMonthlyFee', Number(e.target.value))}
                />
              </label>
            </div>

            <div className="setting">
              <div>
                <b>Cho phép hủy đăng ký &amp; trả thiết bị trực tiếp</b>
                <small>Khách có thể bấm hủy trên App và nhận hoàn {cfg.trial.refundRatePercent}% cuối kỳ dùng thử</small>
              </div>
              <button
                type="button"
                role="switch"
                aria-checked={cfg.trial.allowCancel !== false}
                aria-label="Cho phép hủy gói Dùng thử"
                className={`switch ${cfg.trial.allowCancel !== false ? 'on' : ''}`}
                onClick={() => updateSection('trial', 'allowCancel', !(cfg.trial.allowCancel !== false))}
              />
            </div>

            <div className="info-box" style={{ marginTop: 12 }}>
              <div className="row between">
                <span>Hoàn lại nếu trả thiết bị cuối tháng {trialMonths} ({cfg.trial.refundRatePercent}%)</span>
                <b className="ok-text">{formatVnd(trialRefundAmount)}</b>
              </div>
              <div className="row between">
                <span>Phí khấu hao khách chịu ({100 - (Number(cfg.trial.refundRatePercent) || 0)}%)</span>
                <b>{formatVnd(trialNetCost)}</b>
              </div>
              <div className="row between">
                <span>Tổng 24 tháng nếu giữ &amp; gia hạn (lợi hơn gói Cơ bản)</span>
                <b>{formatVnd(trialExtendedTotal24m)}</b>
              </div>
            </div>
          </section>

          {/* Các gói dịch vụ Admin tự thêm */}
          {customPackages.map((pkg) => {
            const isTrial = pkg.kind === 'TRIAL';
            const devPrice = Number(pkg.devicePrice) || 0;
            const mFee = Number(pkg.monthlyFee) || 0;
            const dur = Math.max(1, Number(pkg.durationMonths) || 12);
            const tMonths = Math.max(1, Number(pkg.trialMonths) || 3);
            const rRate = Math.min(100, Math.max(1, Number(pkg.refundRatePercent) || 70)) / 100;
            const initPay = devPrice + (!isTrial && pkg.includeFirstMonth ? mFee : 0);
            const totalCommit = devPrice + mFee * dur;
            const refundAmt = Math.round(devPrice * rRate);
            const netCost = Math.max(0, devPrice - refundAmt);

            return (
              <section className="card" key={pkg.id}>
                <div className="card-head">
                  <h2>
                    <Icon name={isTrial ? 'schedule' : 'inventory_2'} size={20} />
                    {pkg.name}
                  </h2>
                  <div className="row" style={{ gap: 8 }}>
                    <Badge tone={pkg.active ? (isTrial ? 'teal' : 'green') : 'orange'}>
                      {pkg.active ? 'Đang mở bán' : 'Tạm ẩn'}
                    </Badge>
                    <Button
                      variant="soft"
                      icon="delete"
                      onClick={() => removeCustomPackage(pkg.id, pkg.name)}
                      aria-label={`Xóa gói ${pkg.name}`}
                    >
                      Xóa
                    </Button>
                  </div>
                </div>

                <div className="setting" style={{ paddingTop: 0 }}>
                  <div>
                    <b>Trạng thái hiển thị trên Mobile App</b>
                    <small>
                      Mã gói: {pkg.code} · {isTrial ? 'Gói dùng thử' : 'Gói cam kết'}
                    </small>
                  </div>
                  <button
                    type="button"
                    role="switch"
                    aria-checked={pkg.active}
                    aria-label={`Bật gói ${pkg.name}`}
                    className={`switch ${pkg.active ? 'on' : ''}`}
                    onClick={() => updateCustomPackage(pkg.id, 'active', !pkg.active)}
                  />
                </div>

                <div className="grid-2 form" style={{ marginTop: 12 }}>
                  <label>
                    Tên gói hiển thị
                    <input
                      value={pkg.name}
                      onChange={(e) => updateCustomPackage(pkg.id, 'name', e.target.value)}
                    />
                  </label>
                  <label>
                    {isTrial ? 'Thời gian dùng thử (tháng)' : 'Thời hạn cam kết (tháng)'}
                    <input
                      type="number"
                      min={1}
                      max={60}
                      value={isTrial ? pkg.trialMonths : pkg.durationMonths}
                      onChange={(e) =>
                        updateCustomPackage(
                          pkg.id,
                          isTrial ? 'trialMonths' : 'durationMonths',
                          Number(e.target.value)
                        )
                      }
                    />
                  </label>
                  <label>
                    Giá bộ thiết bị (VNĐ)
                    <input
                      type="number"
                      step={100000}
                      min={0}
                      value={pkg.devicePrice}
                      onChange={(e) => updateCustomPackage(pkg.id, 'devicePrice', Number(e.target.value))}
                    />
                  </label>
                  <label>
                    {isTrial ? 'Phí dịch vụ sau dùng thử (VNĐ/tháng)' : 'Phí dịch vụ hàng tháng (VNĐ)'}
                    <input
                      type="number"
                      step={50000}
                      min={0}
                      value={pkg.monthlyFee}
                      onChange={(e) => updateCustomPackage(pkg.id, 'monthlyFee', Number(e.target.value))}
                    />
                  </label>
                  {isTrial && (
                    <>
                      <label>
                        Tỷ lệ hoàn cuối kỳ (%)
                        <input
                          type="number"
                          min={10}
                          max={100}
                          value={pkg.refundRatePercent}
                          onChange={(e) =>
                            updateCustomPackage(pkg.id, 'refundRatePercent', Number(e.target.value))
                          }
                        />
                      </label>
                      <label>
                        Số ngày ân hạn (ngày)
                        <input
                          type="number"
                          min={1}
                          max={30}
                          value={pkg.graceDays}
                          onChange={(e) => updateCustomPackage(pkg.id, 'graceDays', Number(e.target.value))}
                        />
                      </label>
                    </>
                  )}
                </div>

                {!isTrial && (
                  <div className="setting">
                    <div>
                      <b>Thu phí dịch vụ tháng đầu khi mua gói</b>
                      <small>Gộp phí tháng 1 vào hóa đơn thanh toán ban đầu</small>
                    </div>
                    <button
                      type="button"
                      role="switch"
                      aria-checked={pkg.includeFirstMonth}
                      aria-label="Thu phí tháng đầu"
                      className={`switch ${pkg.includeFirstMonth ? 'on' : ''}`}
                      onClick={() => updateCustomPackage(pkg.id, 'includeFirstMonth', !pkg.includeFirstMonth)}
                    />
                  </div>
                )}

                <div className="form" style={{ marginTop: 8 }}>
                  <label>
                    Mô tả ngắn hiển thị cho khách hàng
                    <textarea
                      rows={2}
                      value={pkg.description || ''}
                      onChange={(e) => updateCustomPackage(pkg.id, 'description', e.target.value)}
                    />
                  </label>
                </div>

                <div className="info-box" style={{ marginTop: 12 }}>
                  {isTrial ? (
                    <>
                      <div className="row between">
                        <span>
                          Hoàn lại nếu trả cuối tháng {tMonths} ({pkg.refundRatePercent}%)
                        </span>
                        <b className="ok-text">{formatVnd(refundAmt)}</b>
                      </div>
                      <div className="row between">
                        <span>Phí khấu hao khách chịu ({100 - (Number(pkg.refundRatePercent) || 0)}%)</span>
                        <b>{formatVnd(netCost)}</b>
                      </div>
                    </>
                  ) : (
                    <>
                      <div className="row between">
                        <span>Thanh toán ban đầu (thiết bị {pkg.includeFirstMonth ? '+ tháng 1' : ''})</span>
                        <b>{formatVnd(initPay)}</b>
                      </div>
                      <div className="row between">
                        <span>Tổng chi phí trọn gói ({dur} tháng)</span>
                        <b className="ok-text">{formatVnd(totalCommit)}</b>
                      </div>
                    </>
                  )}
                </div>
              </section>
            );
          })}
        </div>
      )}

      {tab === 'qr' && (
        <div className="settings-grid">
          <div className="stack">
            <section className="card">
              <div className="card-head">
                <h2>
                  <Icon name="qr_code_2" size={20} />
                  Cấu hình Cổng thanh toán QR giả lập
                </h2>
                <Badge tone={cfg.qr.simMode === 'AUTO' ? 'green' : 'blue'}>
                  {cfg.qr.simMode === 'AUTO'
                    ? `Tự động xác nhận (${cfg.qr.autoConfirmSeconds}s)`
                    : 'Admin duyệt thủ công'}
                </Badge>
              </div>

              {!cfg.qr.qrImageUrl && (
                <div
                  style={{
                    background: '#fff7ed',
                    border: '1px solid #fdba74',
                    color: '#9a3412',
                    borderRadius: 10,
                    padding: '10px 14px',
                    marginBottom: 14,
                    display: 'flex',
                    alignItems: 'center',
                    gap: 10,
                    fontSize: 13,
                  }}
                >
                  <Icon name="warning" size={18} />
                  <span>
                    Chưa tải lên ảnh QR tĩnh (<code>payment.qr.image</code>). Mobile App sẽ dùng mã QR giả lập mặc định cho tới khi Admin tải ảnh QR lên.
                  </span>
                </div>
              )}

              <div className="grid-2 form">
                <label>
                  Chế độ xác nhận (payment.sim_mode)
                  <select
                    value={cfg.qr.simMode}
                    onChange={(e) => updateSection('qr', 'simMode', e.target.value)}
                  >
                    <option value="AUTO">AUTO — Tự động xác nhận sau đếm ngược</option>
                    <option value="ADMIN">ADMIN — Chờ quản trị viên duyệt thủ công</option>
                  </select>
                </label>

                <label>
                  Thời gian tự động xác nhận (giây)
                  <input
                    type="number"
                    min={3}
                    max={120}
                    disabled={cfg.qr.simMode !== 'AUTO'}
                    value={cfg.qr.autoConfirmSeconds}
                    onChange={(e) => updateSection('qr', 'autoConfirmSeconds', Number(e.target.value))}
                  />
                </label>

                <label>
                  Thời hạn hết hạn đơn hàng (giờ)
                  <input
                    type="number"
                    min={1}
                    max={168}
                    value={cfg.qr.orderExpireHours}
                    onChange={(e) => updateSection('qr', 'orderExpireHours', Number(e.target.value))}
                  />
                </label>

                <label>
                  Tiền tố nội dung chuyển khoản
                  <input
                    value={cfg.qr.transferPrefix}
                    onChange={(e) => updateSection('qr', 'transferPrefix', e.target.value)}
                    placeholder="CN-"
                  />
                </label>

                <label>
                  Ngân hàng nhận
                  <input
                    value={cfg.qr.bankName}
                    onChange={(e) => updateSection('qr', 'bankName', e.target.value)}
                  />
                </label>

                <label>
                  Số tài khoản
                  <input
                    value={cfg.qr.accountNumber}
                    onChange={(e) => updateSection('qr', 'accountNumber', e.target.value)}
                  />
                </label>
              </div>

              <div className="form" style={{ marginTop: 8 }}>
                <label>
                  Tên chủ tài khoản
                  <input
                    value={cfg.qr.accountName}
                    onChange={(e) => updateSection('qr', 'accountName', e.target.value)}
                  />
                </label>
                <label>
                  Đường dẫn URL ảnh QR (hoặc tải tệp bên dưới)
                  <input
                    value={cfg.qr.qrImageUrl.startsWith('data:') ? '(Đang dùng ảnh tải lên từ máy)' : cfg.qr.qrImageUrl}
                    onChange={(e) => updateSection('qr', 'qrImageUrl', e.target.value)}
                    placeholder="https://... hoặc tải tệp PNG/JPG"
                  />
                </label>
              </div>

              <div className="row" style={{ gap: 10, marginTop: 12 }}>
                <label className="btn soft" style={{ cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}>
                  <Icon name="upload" size={16} />
                  Tải ảnh QR từ máy
                  <input
                    type="file"
                    accept="image/*"
                    onChange={handleQrFileChange}
                    style={{ display: 'none' }}
                  />
                </label>
                {cfg.qr.qrImageUrl && (
                  <Button
                    variant="soft"
                    icon="delete"
                    onClick={() => updateSection('qr', 'qrImageUrl', '')}
                  >
                    Xóa ảnh QR
                  </Button>
                )}
              </div>
            </section>
          </div>

          <div className="stack">
            <section className="card side-card">
              <div className="card-head">
                <h2>Xem trước màn hình QR Mobile</h2>
              </div>
              <div
                style={{
                  border: '1px dashed var(--border, #cbd5e1)',
                  borderRadius: 12,
                  padding: 16,
                  textAlign: 'center',
                  background: '#f8fafc',
                }}
              >
                {cfg.qr.qrImageUrl ? (
                  <img
                    src={cfg.qr.qrImageUrl}
                    alt="QR thanh toán CareNest"
                    style={{ maxWidth: 210, maxHeight: 210, borderRadius: 8, objectFit: 'contain' }}
                  />
                ) : (
                  <div style={{ padding: '28px 12px', color: '#64748b' }}>
                    <Icon name="qr_code_2" size={72} />
                    <div style={{ marginTop: 8, fontSize: 13 }}>Mã QR giả lập mặc định</div>
                  </div>
                )}
              </div>

              <div className="info-box" style={{ marginTop: 12 }}>
                <div className="row between">
                  <span>Ngân hàng</span>
                  <b>{cfg.qr.bankName}</b>
                </div>
                <div className="row between">
                  <span>Số tài khoản</span>
                  <b>{cfg.qr.accountNumber}</b>
                </div>
                <div className="row between">
                  <span>Chủ TK</span>
                  <b>{cfg.qr.accountName}</b>
                </div>
                <div className="row between">
                  <span>Nội dung mẫu</span>
                  <b>{cfg.qr.transferPrefix}20261214-001</b>
                </div>
              </div>
            </section>
          </div>
        </div>
      )}

      {tab === 'policy' && (
        <div className="stack">
          <div className="grid-2 start">
            <section className="card">
              <div className="card-head">
                <h2>
                  <Icon name="savings" size={20} />
                  Quỹ nâng cấp thiết bị định kỳ
                </h2>
                <Badge tone="teal">Chu kỳ {cfg.basic.durationMonths} tháng</Badge>
              </div>
              <div className="grid-2 form">
                <label>
                  Tỷ lệ trích từ phí dịch vụ/tháng (%)
                  <input
                    type="number"
                    min={0}
                    max={50}
                    value={cfg.policy.upgradeFundRatePercent}
                    onChange={(e) => updateSection('policy', 'upgradeFundRatePercent', Number(e.target.value))}
                  />
                </label>
                <label>
                  Trích từ phí trả thiết bị dùng thử (VNĐ)
                  <input
                    type="number"
                    step={50000}
                    min={0}
                    value={cfg.policy.trialReturnFundShare}
                    onChange={(e) => updateSection('policy', 'trialReturnFundShare', Number(e.target.value))}
                  />
                </label>
              </div>
              <div className="info-box" style={{ marginTop: 12 }}>
                <div className="row between">
                  <span>Trích quỹ mỗi tháng / khách hàng</span>
                  <b className="ok-text">{formatVnd(monthlyUpgradeFund)}/tháng</b>
                </div>
                <div className="row between">
                  <span>Tích lũy sau {cfg.basic.durationMonths} tháng</span>
                  <b>{formatVnd(upgradeFund24m)}</b>
                </div>
              </div>
            </section>

            <section className="card">
              <div className="card-head">
                <h2>
                  <Icon name="build_circle" size={20} />
                  Biểu mức khấu trừ hư hại &amp; phụ kiện
                </h2>
              </div>
              <div className="grid-2 form">
                <label>
                  Loại A — Như mới (% khấu trừ)
                  <input
                    type="number"
                    min={0}
                    max={100}
                    value={cfg.policy.gradeADeductionPercent}
                    onChange={(e) => updateSection('policy', 'gradeADeductionPercent', Number(e.target.value))}
                  />
                </label>
                <label>
                  Loại B — Trầy xước nhẹ (% giá thiết bị)
                  <input
                    type="number"
                    min={0}
                    max={100}
                    value={cfg.policy.gradeBDeductionPercent}
                    onChange={(e) => updateSection('policy', 'gradeBDeductionPercent', Number(e.target.value))}
                  />
                </label>
                <label>
                  Loại C — Hư hại nặng (% tối đa)
                  <input
                    type="number"
                    min={0}
                    max={100}
                    value={cfg.policy.gradeCDeductionPercent}
                    onChange={(e) => updateSection('policy', 'gradeCDeductionPercent', Number(e.target.value))}
                  />
                </label>
                <label>
                  Thiếu phụ kiện / sạc (VNĐ/món)
                  <input
                    type="number"
                    step={50000}
                    min={0}
                    value={cfg.policy.missingAccessoryFee}
                    onChange={(e) => updateSection('policy', 'missingAccessoryFee', Number(e.target.value))}
                  />
                </label>
              </div>
              <div className="info-box" style={{ marginTop: 12 }}>
                <div className="row between">
                  <span>Mức khấu trừ Loại B ({cfg.policy.gradeBDeductionPercent}%)</span>
                  <b>{formatVnd((trialDevicePrice * cfg.policy.gradeBDeductionPercent) / 100)}</b>
                </div>
                <div className="row between">
                  <span>Mức khấu trừ Loại C tối đa ({cfg.policy.gradeCDeductionPercent}%)</span>
                  <b>{formatVnd((trialDevicePrice * cfg.policy.gradeCDeductionPercent) / 100)}</b>
                </div>
              </div>
            </section>
          </div>

          <div className="card flush">
            <div className="card-head pad">
              <h2>Biểu đồ khấu hao lũy giảm theo tháng sử dụng</h2>
              <small className="strong">
                Công thức: Giá thiết bị × ({cfg.trial.refundRatePercent}%)^(tháng / {trialMonths})
              </small>
            </div>
            <Table
              head={[
                'Mốc thời gian',
                'Tỷ lệ giá trị còn lại',
                'Số tiền hoàn ước tính (Loại A)',
                'Phí khấu hao khách chịu',
                'Ghi chú áp dụng',
              ]}
            >
              {depreciationRows.map((row) => (
                <tr key={row.month}>
                  <td>
                    <b>Tháng {row.month}</b>
                  </td>
                  <td>{row.ratePercent}%</td>
                  <td>
                    <b className="ok-text">{formatVnd(row.remaining)}</b>
                  </td>
                  <td>{formatVnd(row.depreciation)}</td>
                  <td>
                    {row.isTrialEnd ? (
                      <Badge tone="teal">Mốc kết thúc Dùng thử (cố định {cfg.trial.refundRatePercent}%)</Badge>
                    ) : row.month < trialMonths ? (
                      <Badge tone="blue">Hủy sớm trong kỳ dùng thử</Badge>
                    ) : (
                      <Badge tone="orange">Hủy sau kỳ dùng thử</Badge>
                    )}
                  </td>
                </tr>
              ))}
            </Table>
          </div>
        </div>
      )}

      {tab === 'inventory' && (
        <div className="stack">
          <div className="grid-2 start">
            <section className="card">
              <div className="row between">
                <div>
                  <small>Kho Camera AI (Serial gắn trực tiếp hồ sơ)</small>
                  <h2 style={{ marginTop: 4 }}>
                    {inventory ? `${inventory.inStockCameras} trong kho / ${inventory.totalCameras} tổng` : 'Đang tải...'}
                  </h2>
                </div>
                <Badge tone="teal">Đã gán: {inventory?.assignedCameras ?? 0}</Badge>
              </div>
            </section>
            <section className="card">
              <div className="row between">
                <div>
                  <small>Kho Smartwatch AI (Serial gắn trực tiếp hồ sơ)</small>
                  <h2 style={{ marginTop: 4 }}>
                    {inventory
                      ? `${inventory.inStockSmartwatches} trong kho / ${inventory.totalSmartwatches} tổng`
                      : 'Đang tải...'}
                  </h2>
                </div>
                <Badge tone="blue">Đã gán: {inventory?.assignedSmartwatches ?? 0}</Badge>
              </div>
            </section>
          </div>

          <div className="card flush">
            <div className="card-head pad" style={{ flexWrap: 'wrap', gap: 10 }}>
              <h2>Danh sách thiết bị &amp; mã Serial ({filteredInventory.length})</h2>
              <div className="row" style={{ gap: 8 }}>
                <select
                  className="compact-select"
                  value={invTypeFilter}
                  onChange={(e) => setInvTypeFilter(e.target.value)}
                  aria-label="Lọc loại thiết bị"
                >
                  <option value="ALL">Tất cả loại</option>
                  <option value="CAMERA">Camera AI</option>
                  <option value="SMARTWATCH">Smartwatch AI</option>
                </select>
                <select
                  className="compact-select"
                  value={invStatusFilter}
                  onChange={(e) => setInvStatusFilter(e.target.value)}
                  aria-label="Lọc trạng thái kho"
                >
                  <option value="ALL">Tất cả trạng thái</option>
                  <option value="IN_STOCK">Trong kho (IN_STOCK)</option>
                  <option value="ASSIGNED">Đã cấp phát (ASSIGNED)</option>
                </select>
                <Button variant="soft" icon="refresh" disabled={invLoading} onClick={loadInventory}>
                  {invLoading ? 'Đang tải...' : 'Làm mới'}
                </Button>
              </div>
            </div>

            {invError ? (
              <div className="empty" style={{ padding: 24, color: '#b91c1c' }}>
                {invError}
              </div>
            ) : (
              <Table
                head={[
                  'Mã Serial',
                  'Loại thiết bị',
                  'Model',
                  'Trạng thái kho',
                  'Người cao tuổi được gán',
                  'Thời điểm gán',
                ]}
                empty={invLoading ? 'Đang tải dữ liệu kho từ Backend...' : 'Không có thiết bị phù hợp bộ lọc.'}
              >
                {filteredInventory.map((item) => (
                  <tr key={item.id}>
                    <td>
                      <b>{item.serialNumber}</b>
                    </td>
                    <td>
                      <Badge tone={item.deviceType === 'CAMERA' ? 'teal' : 'blue'}>
                        {item.deviceType === 'CAMERA' ? 'Camera AI' : 'Smartwatch AI'}
                      </Badge>
                    </td>
                    <td>{item.modelName || '—'}</td>
                    <td>
                      <Badge tone={item.inventoryStatus === 'ASSIGNED' ? 'green' : 'orange'}>
                        {item.inventoryStatus === 'ASSIGNED' ? 'Đã gắn hồ sơ' : 'Sẵn sàng trong kho'}
                      </Badge>
                    </td>
                    <td>
                      {item.assignedElderName ? (
                        <div>
                          <b>{item.assignedElderName}</b>
                          <small style={{ display: 'block', opacity: 0.7 }}>{item.assignedElderId}</small>
                        </div>
                      ) : (
                        <small>Chưa gán</small>
                      )}
                    </td>
                    <td>{formatDateTime(item.assignedAt)}</td>
                  </tr>
                ))}
              </Table>
            )}
          </div>
        </div>
      )}
    </>
  );
}
