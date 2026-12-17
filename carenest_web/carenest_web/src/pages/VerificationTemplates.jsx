import { useCallback, useEffect, useMemo, useState } from 'react';
import { Badge, Button, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import {
  TEMPLATE_TRIGGER_SOURCES,
  createTemplate,
  deleteTemplate,
  getTriggerSourceMeta,
  listTemplates,
  reorderTemplate,
  toggleTemplate,
  updateTemplate,
} from '../services/templateService.js';
import { useStore } from '../store.jsx';

const EMPTY_FORM = {
  triggerSource: '',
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
  const [reorderingId, setReorderingId] = useState(null);
  const [draggingId, setDraggingId] = useState(null);
  const [dragOverId, setDragOverId] = useState(null);
  const [errMsg, setErrMsg] = useState('');

// Tải danh sách mẫu câu hỏi xác minh từ Backend (GET /api/v1/verification-templates)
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

  const customCount = useMemo(
    () => templates.filter((t) => !TEMPLATE_TRIGGER_SOURCES[t.triggerSource]).length,
    [templates]
  );

  const filtered = useMemo(() => {
    return templates.filter((tpl) => {
      if (sourceFilter === 'CUSTOM') {
        if (TEMPLATE_TRIGGER_SOURCES[tpl.triggerSource]) return false;
      } else if (sourceFilter !== 'ALL' && tpl.triggerSource !== sourceFilter) {
        return false;
      }
      if (activeFilter === 'ACTIVE' && !tpl.isActive) return false;
      if (activeFilter === 'INACTIVE' && tpl.isActive) return false;
      return match(
        tpl.title,
        tpl.triggerSource,
        getTriggerSourceMeta(tpl.triggerSource).label,
        ...(tpl.questions || [])
      );
    });
  }, [templates, sourceFilter, activeFilter, match]);

  const totalPages = Math.max(1, Math.ceil(filtered.length / pageSize));
  const safePage = Math.min(page, totalPages);
  const pagedTemplates = filtered.slice((safePage - 1) * pageSize, safePage * pageSize);

  const activeCount = templates.filter((t) => t.isActive).length;
  const totalQuestions = templates.reduce((sum, t) => sum + (t.questions?.length || 0), 0);

  // Mở Drawer tạo mới mẫu câu hỏi xác minh (tự điền loại nguồn đang lọc)
  const openCreateDrawer = () => {
    setEditingId(null);
    setForm({
      ...EMPTY_FORM,
      triggerSource: sourceFilter === 'ALL' || sourceFilter === 'CUSTOM' ? '' : sourceFilter,
    });
    setErrMsg('');
    setDrawerOpen(true);
  };

  // Mở Drawer chỉnh sửa một mẫu câu hỏi xác minh có sẵn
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

  // Cập nhật nội dung câu hỏi con tại vị trí idx trong form
  const handleQuestionChange = (idx, value) => {
    setForm((prev) => {
      const next = [...prev.questions];
      next[idx] = value;
      return { ...prev, questions: next };
    });
  };

  // Thêm một dòng nhập câu hỏi mới (tối đa 10 câu hỏi/mẫu)
  const addQuestionField = () => {
    if (form.questions.length >= 10) return;
    setForm((prev) => ({ ...prev, questions: [...prev.questions, ''] }));
  };

  // Xóa một dòng câu hỏi tại vị trí idx (luôn giữ tối thiểu 1 câu)
  const removeQuestionField = (idx) => {
    if (form.questions.length <= 1) return;
    setForm((prev) => ({
      ...prev,
      questions: prev.questions.filter((_, i) => i !== idx),
    }));
  };

  // Lưu mẫu câu hỏi xác minh (tạo mới POST hoặc cập nhật PUT /api/v1/verification-templates)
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

  // Bắt đầu kéo-thả mẫu câu hỏi để đổi thứ tự ưu tiên hiển thị
  const handleDragStart = (e, tplId) => {
    if (reorderingId) {
      e.preventDefault();
      return;
    }
    setDraggingId(tplId);
    e.dataTransfer.effectAllowed = 'move';
    e.dataTransfer.setData('text/plain', tplId);
  };

  // Xử lý sự kiện di chuột kéo qua mục đích để highlight vị trí thả
  const handleDragOver = (e, tplId) => {
    e.preventDefault();
    e.dataTransfer.dropEffect = 'move';
    if (dragOverId !== tplId) {
      setDragOverId(tplId);
    }
  };

  // Dọn trạng thái kéo-thả sau khi kết thúc thao tác
  const handleDragEnd = () => {
    setDraggingId(null);
    setDragOverId(null);
  };

  // Thả mẫu vào vị trí đích: cập nhật giao diện lạc quan rồi gọi PATCH /{id}/reorder lưu DB
  const handleDrop = async (e, targetId) => {
    e.preventDefault();
    const sourceId = draggingId || e.dataTransfer.getData('text/plain');
    setDraggingId(null);
    setDragOverId(null);
    if (!sourceId || sourceId === targetId || reorderingId) return;

    const fromIndex = templates.findIndex((t) => t.id === sourceId);
    const toIndex = templates.findIndex((t) => t.id === targetId);
    if (fromIndex < 0 || toIndex < 0 || fromIndex === toIndex) return;

    const previous = templates;
    const optimistic = [...templates];
    const [moved] = optimistic.splice(fromIndex, 1);
    optimistic.splice(toIndex, 0, moved);
    setTemplates(optimistic.map((item, idx) => ({ ...item, sortOrder: idx + 1 })));

    setReorderingId(sourceId);
    try {
      await reorderTemplate(sourceId, { sortOrder: toIndex + 1 });
      await loadTemplates();
      notify(`Đã chuyển "${moved.title}" sang vị trí #${toIndex + 1}.`);
    } catch (err) {
      setTemplates(previous);
      notify(err.message || 'Không thay đổi được thứ tự.');
    } finally {
      setReorderingId(null);
    }
  };

  // Bật/tắt trạng thái kích hoạt mẫu câu hỏi (PATCH /api/v1/verification-templates/{id}/toggle)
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

  // Xóa mẫu câu hỏi xác minh sau khi xác nhận (DELETE /api/v1/verification-templates/{id})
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
              ...(customCount > 0 ? [['CUSTOM', `Tình huống khác (${customCount})`]] : []),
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

        <small style={{ display: 'flex', alignItems: 'center', gap: 6, color: 'var(--muted)', marginBottom: 10 }}>
          <Icon name="drag_indicator" size={16} />
          Kéo thả từng dòng để sắp xếp thứ tự ưu tiên hiển thị cho nhân viên trực ca.
        </small>

        <Table
          head={['Thứ tự', 'Bộ câu hỏi xác minh', 'Loại tình huống', 'Trạng thái', 'Thao tác']}
          empty={loading ? 'Đang tải danh sách mẫu câu hỏi...' : 'Chưa có mẫu câu hỏi nào phù hợp bộ lọc.'}
        >
          {pagedTemplates.map((tpl) => {
            const src = getTriggerSourceMeta(tpl.triggerSource);
            const isDragging = draggingId === tpl.id;
            const isDragOver = dragOverId === tpl.id && draggingId && draggingId !== tpl.id;
            return (
              <tr
                key={tpl.id}
                draggable={!reorderingId}
                onDragStart={(e) => handleDragStart(e, tpl.id)}
                onDragOver={(e) => handleDragOver(e, tpl.id)}
                onDrop={(e) => handleDrop(e, tpl.id)}
                onDragEnd={handleDragEnd}
                className={`drag-row ${isDragging ? 'row-dragging' : ''} ${isDragOver ? 'row-drag-over' : ''}`}
              >
                <td>
                  <div className="row tight drag-handle" title="Giữ và kéo để đổi thứ tự">
                    <Icon name="drag_indicator" size={18} />
                    <Badge tone="teal">#{tpl.sortOrder}</Badge>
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

              <div>
                <label>
                  Loại tình huống cảnh báo *
                  <input
                    required
                    maxLength={120}
                    placeholder="Nhập tình huống (VD: Phát hiện ngã trong phòng tắm, Đi ra ngoài ban đêm...)"
                    value={form.triggerSource}
                    onChange={(e) => setForm((p) => ({ ...p, triggerSource: e.target.value }))}
                  />
                </label>
                <div className="row tight wrap" style={{ marginTop: 6 }}>
                  <small style={{ color: 'var(--muted)' }}>Chọn nhanh:</small>
                  {Object.entries(TEMPLATE_TRIGGER_SOURCES).map(([key, meta]) => (
                    <button
                      key={key}
                      type="button"
                      className={`chip-more ${form.triggerSource === key ? 'active-chip' : ''}`}
                      onClick={() => setForm((p) => ({ ...p, triggerSource: key }))}
                    >
                      {meta.short}
                    </button>
                  ))}
                </div>
              </div>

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
