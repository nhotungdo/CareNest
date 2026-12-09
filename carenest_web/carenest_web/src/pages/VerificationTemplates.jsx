import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import {
  TEMPLATE_TRIGGER_SOURCES,
  createTemplate,
  deleteTemplate,
  listTemplates,
  reorderTemplate,
  toggleTemplate,
  updateTemplate,
} from '../services/templateService.js';
import { useStore } from '../store.jsx';

const EMPTY_FORM = {
  triggerSource: 'WATCH_SOS',
  title: '',
  questions: [''],
  isActive: true,
};

export function VerificationTemplates() {
  const { match, notify } = useStore();
  const [templates, setTemplates] = useState([]);
  const [loading, setLoading] = useState(true);
  const [sourceFilter, setSourceFilter] = useState('ALL');
  const [activeFilter, setActiveFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(5);

  const [drawerOpen, setDrawerOpen] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [errMsg, setErrMsg] = useState('');

  const loadTemplates = useCallback(async () => {
    setLoading(true);
    try {
      const data = await listTemplates();
      setTemplates(data);
    } catch (err) {
      notify(err.message || 'Không tải được danh sách mẫu câu hỏi xác minh.');
    } finally {
      setLoading(false);
    }
  }, [notify]);

  useEffect(() => {
    const timer = setTimeout(() => {
      loadTemplates();
    }, 0);
    return () => clearTimeout(timer);
  }, [loadTemplates]);

  const filtered = useMemo(() => {
    return templates.filter((tpl) => {
      if (sourceFilter !== 'ALL' && tpl.triggerSource !== sourceFilter) return false;
      if (activeFilter === 'ACTIVE' && !tpl.isActive) return false;
      if (activeFilter === 'INACTIVE' && tpl.isActive) return false;
      return match(
        tpl.title,
        TEMPLATE_TRIGGER_SOURCES[tpl.triggerSource]?.label,
        ...(tpl.questions || [])
      );
    });
  }, [templates, sourceFilter, activeFilter, match]);

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const safePage = Math.min(page, totalPages);
  const pagedTemplates = filtered.slice((safePage - 1) * pageSize, safePage * pageSize);

  const activeCount = templates.filter((t) => t.isActive).length;
  const totalQuestions = templates.reduce((sum, t) => sum + (t.questions?.length || 0), 0);

  const openCreateDrawer = () => {
    setEditingId(null);
    setForm({
      ...EMPTY_FORM,
      triggerSource: sourceFilter === 'ALL' ? 'WATCH_SOS' : sourceFilter,
    });
    setErrMsg('');
    setDrawerOpen(true);
  };

  const openEditDrawer = (tpl) => {
    setEditingId(tpl.id);
    setForm({
      triggerSource: tpl.triggerSource,
      title: tpl.title || '',
      questions: tpl.questions?.length ? [...tpl.questions] : [''],
      isActive: Boolean(tpl.isActive),
    });
    setErrMsg('');
    setDrawerOpen(true);
  };

  const handleQuestionChange = (idx, value) => {
    setForm((prev) => {
      const next = [...prev.questions];
      next[idx] = value;
      return { ...prev, questions: next };
    });
  };

  const addQuestionField = () => {
    if (form.questions.length >= 10) return;
    setForm((prev) => ({ ...prev, questions: [...prev.questions, ''] }));
  };

  const removeQuestionField = (idx) => {
    if (form.questions.length <= 1) return;
    setForm((prev) => ({
      ...prev,
      questions: prev.questions.filter((_, i) => i !== idx),
    }));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setErrMsg('');
    setSaving(true);
    try {
      if (editingId) {
        await updateTemplate(editingId, form);
        notify('Đã cập nhật mẫu câu hỏi xác minh.');
      } else {
        await createTemplate(form);
        notify('Đã tạo mẫu câu hỏi xác minh mới.');
      }
      setDrawerOpen(false);
      await loadTemplates();
    } catch (err) {
      setErrMsg(err.message || 'Không lưu được mẫu câu hỏi.');
    } finally {
      setSaving(false);
    }
  };

  const handleReorder = async (tpl, direction) => {
    try {
      await reorderTemplate(tpl.id, direction);
      await loadTemplates();
    } catch (err) {
      notify(err.message || 'Không thay đổi được thứ tự.');
    }
  };

  const handleToggle = async (tpl) => {
    try {
      const updated = await toggleTemplate(tpl.id);
      notify(
        updated?.isActive
          ? `Đã kích hoạt mẫu "${tpl.title}".`
          : `Đã tạm tắt mẫu "${tpl.title}".`
      );
      await loadTemplates();
    } catch (err) {
      notify(err.message || 'Không cập nhật được trạng thái.');
    }
  };

  const handleDelete = async (tpl) => {
    if (!window.confirm(`Xóa bộ mẫu câu hỏi "${tpl.title}"?`)) return;
    try {
      await deleteTemplate(tpl.id);
      notify(`Đã xóa mẫu "${tpl.title}".`);
      await loadTemplates();
    } catch (err) {
      notify(err.message || 'Không xóa được mẫu câu hỏi.');
    }
  };

  return (
    <>
      <PageHead
        title="Mẫu câu hỏi xác minh"
        sub="Quản lý bộ câu hỏi xác minh 1 lần gửi qua đồng hồ cho từng tình huống cảnh báo."
      >
        <Button variant="primary" icon="add" className="lg" onClick={openCreateDrawer}>
          Thêm mẫu câu hỏi
        </Button>
      </PageHead>

      <div className="grid-4" style={{ marginBottom: 16 }}>
        <div className="kpi">
          <div className="kpi-ico teal"><Icon name="quiz" /></div>
          <small>Tổng bộ mẫu</small>
          <strong>{templates.length}</strong>
        </div>
        <div className="kpi">
          <div className="kpi-ico green"><Icon name="check_circle" /></div>
          <small>Đang kích hoạt</small>
          <strong>{activeCount}</strong>
        </div>
        <div className="kpi">
          <div className="kpi-ico orange"><Icon name="pause_circle" /></div>
          <small>Đang tạm tắt</small>
          <strong>{templates.length - activeCount}</strong>
        </div>
        <div className="kpi">
          <div className="kpi-ico purple"><Icon name="format_list_numbered" /></div>
          <small>Tổng số câu hỏi</small>
          <strong>{totalQuestions}</strong>
        </div>
      </div>

      <section className="card">
        <div className="row between wrap" style={{ marginBottom: 14, gap: 10 }}>
          <Tabs
            value={sourceFilter}
            onChange={(val) => {
              setSourceFilter(val);
              setPage(1);
            }}
            items={[
              ['ALL', `Tất cả (${templates.length})`],
              ['WATCH_SOS', 'Nút SOS Đồng hồ'],
              ['CAMERA_STROKE', 'Camera AI'],
              ['WATCH_VITAL_VIOLATION', 'Sinh tồn vượt ngưỡng'],
              ['NO_RESPONSE', 'Không phản hồi'],
            ]}
          />
          <select
            className="compact-select"
            value={activeFilter}
            onChange={(e) => {
              setActiveFilter(e.target.value);
              setPage(1);
            }}
            aria-label="Lọc theo trạng thái kích hoạt"
          >
            <option value="ALL">Mọi trạng thái</option>
            <option value="ACTIVE">Đang kích hoạt</option>
            <option value="INACTIVE">Đang tạm tắt</option>
          </select>
        </div>

        <Table
          head={['Thứ tự', 'Bộ câu hỏi xác minh', 'Loại tình huống', 'Trạng thái', 'Thao tác']}
          empty={loading ? 'Đang tải danh sách mẫu câu hỏi...' : 'Chưa có mẫu câu hỏi nào phù hợp bộ lọc.'}
        >
          {pagedTemplates.map((tpl) => {
            const src = TEMPLATE_TRIGGER_SOURCES[tpl.triggerSource] || TEMPLATE_TRIGGER_SOURCES.WATCH_SOS;
            return (
              <tr key={tpl.id}>
                <td>
                  <div className="row tight">
                    <Badge tone="teal">#{tpl.sortOrder}</Badge>
                    <Button
                      variant="outline"
                      icon="arrow_upward"
                      title="Đưa lên trên"
                      onClick={() => handleReorder(tpl, 'UP')}
                    />
                    <Button
                      variant="outline"
                      icon="arrow_downward"
                      title="Đưa xuống dưới"
                      onClick={() => handleReorder(tpl, 'DOWN')}
                    />
                  </div>
                </td>
                <td>
                  <b>{tpl.title}</b>
                  <ol style={{ margin: '6px 0 0 18px', padding: 0, color: 'var(--muted)', fontSize: 13 }}>
                    {(tpl.questions || []).map((q, idx) => (
                      <li key={idx} style={{ marginBottom: 2 }}>{q}</li>
                    ))}
                  </ol>
                </td>
                <td>
                  <Badge tone={src.tone}>{src.label}</Badge>
                </td>
                <td>
                  <Badge tone={tpl.isActive ? 'green' : 'gray'}>
                    {tpl.isActive ? 'Đang kích hoạt' : 'Tạm tắt'}
                  </Badge>
                </td>
                <td>
                  <div className="row tight wrap">
                    <Button
                      variant="outline"
                      icon="edit"
                      onClick={() => openEditDrawer(tpl)}
                    >
                      Sửa
                    </Button>
                    <Button
                      variant={tpl.isActive ? 'soft' : 'tint'}
                      icon={tpl.isActive ? 'toggle_off' : 'toggle_on'}
                      onClick={() => handleToggle(tpl)}
                    >
                      {tpl.isActive ? 'Tắt' : 'Bật'}
                    </Button>
                    <Button
                      variant="danger-soft"
                      icon="delete"
                      onClick={() => handleDelete(tpl)}
                    >
                      Xóa
                    </Button>
                  </div>
                </td>
              </tr>
            );
          })}
        </Table>

        <Pagination
          page={safePage}
          pageSize={pageSize}
          totalItems={filtered.length}
          onPageChange={setPage}
          onPageSizeChange={setPageSize}
          label="mẫu câu hỏi"
        />
      </section>

      {drawerOpen && (
        <div className="drawer-overlay" onClick={() => setDrawerOpen(false)}>
          <div className="drawer" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-head">
              <div>
                <h3>{editingId ? 'Chỉnh sửa mẫu câu hỏi' : 'Tạo mẫu câu hỏi xác minh'}</h3>
                <small>Staff sẽ chọn bộ câu hỏi này để gửi xác minh 1 lần tới đồng hồ.</small>
              </div>
              <Button variant="outline" icon="close" onClick={() => setDrawerOpen(false)} />
            </div>

            <form className="drawer-body form" onSubmit={handleSubmit}>
              {errMsg && (
                <div className="alert-banner danger" role="alert">
                  <Icon name="error" size={18} />
                  <span>{errMsg}</span>
                </div>
              )}

              <label>
                Loại tình huống cảnh báo
                <select
                  value={form.triggerSource}
                  onChange={(e) => setForm((p) => ({ ...p, triggerSource: e.target.value }))}
                >
                  {Object.entries(TEMPLATE_TRIGGER_SOURCES).map(([key, meta]) => (
                    <option key={key} value={key}>{meta.label}</option>
                  ))}
                </select>
              </label>

              <label>
                Tiêu đề bộ câu hỏi
                <input
                  required
                  maxLength={140}
                  placeholder="VD: Xác minh nhanh khi người cao tuổi bấm SOS"
                  value={form.title}
                  onChange={(e) => setForm((p) => ({ ...p, title: e.target.value }))}
                />
              </label>

              <div>
                <div className="row between" style={{ marginBottom: 6 }}>
                  <b style={{ fontSize: 13 }}>Danh sách câu hỏi ({form.questions.length}/10)</b>
                  <Button
                    variant="tint"
                    icon="add"
                    disabled={form.questions.length >= 10}
                    onClick={addQuestionField}
                  >
                    Thêm câu hỏi
                  </Button>
                </div>
                <div className="stack" style={{ gap: 8 }}>
                  {form.questions.map((q, idx) => (
                    <div className="row tight" key={idx}>
                      <input
                        style={{ flex: 1 }}
                        required
                        maxLength={300}
                        placeholder={`Câu hỏi số ${idx + 1}...`}
                        value={q}
                        onChange={(e) => handleQuestionChange(idx, e.target.value)}
                      />
                      {form.questions.length > 1 && (
                        <Button
                          variant="danger-soft"
                          icon="delete"
                          title="Xóa câu hỏi này"
                          onClick={() => removeQuestionField(idx)}
                        />
                      )}
                    </div>
                  ))}
                </div>
              </div>

              <label className="row tight" style={{ flexDirection: 'row', alignItems: 'center', marginTop: 4 }}>
                <input
                  type="checkbox"
                  checked={form.isActive}
                  onChange={(e) => setForm((p) => ({ ...p, isActive: e.target.checked }))}
                  style={{ width: 16, height: 16 }}
                />
                <span>Kích hoạt ngay để nhân viên trực ca sử dụng</span>
              </label>

              <div className="drawer-foot">
                <Button variant="outline" onClick={() => setDrawerOpen(false)}>
                  Hủy
                </Button>
                <Button type="submit" variant="primary" icon="save" disabled={saving}>
                  {saving ? 'Đang lưu...' : editingId ? 'Lưu thay đổi' : 'Tạo mẫu câu hỏi'}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
}
