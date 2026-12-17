import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import readXlsxFile from 'read-excel-file/browser';
import { Badge, Button, Icon, PageHead, Table } from '../components/ui.jsx';
import { carenestApi } from '../data/api.js';
import { useStore } from '../store.jsx';

const MAX_EXCEL_SIZE = 5 * 1024 * 1024;

function javaHashCode(str) {
  let h = 0;
  for (let i = 0; i < str.length; i += 1) {
    h = (Math.imul(31, h) + str.charCodeAt(i)) | 0;
  }
  return h;
}

function formatShortUserId(id) {
  const clean = String(id || '').trim();
  if (!clean) return '';
  const seqMatch = clean.match(/^e0{7}-0{4}-0{4}-0{4}-0*(\d+)$/i);
  if (seqMatch) {
    return `u${String(Number(seqMatch[1])).padStart(3, '0')}`;
  }
  const shortMatch = clean.match(/^u(\d+)$/i);
  if (shortMatch) {
    return `u${String(Number(shortMatch[1])).padStart(3, '0')}`;
  }
  const mod = (((javaHashCode(clean.toLowerCase()) % 900) + 900) % 900) + 100;
  return `u${mod}`;
}

function downloadBlob(blob, filename) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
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

function normalizeHeader(raw) {
  return String(raw ?? '')
    .replace(/\*/g, '')
    .trim()
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/\s+/g, ' ');
}

function findColumnIndex(headers, aliases) {
  return headers.findIndex((h) => aliases.includes(h));
}

function inferDeviceType(rawType, modelName, serial) {
  const t = normalizeHeader(rawType);
  if (t.includes('watch') || t.includes('dong ho') || t === 'smartwatch') return 'SMARTWATCH';
  if (t.includes('cam') || t === 'camera') return 'CAMERA';
  const combined = `${modelName} ${serial}`.toLowerCase();
  if (combined.includes('watch') || combined.includes('đồng hồ') || combined.includes('dong ho')) {
    return 'SMARTWATCH';
  }
  return 'CAMERA';
}

const NAME_ALIASES = ['ten', 'ten thiet bi', 'model', 'model name', 'name', 'device name', 'thiet bi'];
const SERIAL_ALIASES = ['seri', 'serial', 'ma serial', 'ma seri', 'serial number', 'serial_number', 'so seri'];
const ID_ALIASES = ['id', 'id ho so', 'id ho so nguoi dung', 'ma ho so', 'elder id', 'elder_id', 'ho so', 'ho so nguoi dung', 'user id', 'id nguoi dung'];
const TYPE_ALIASES = ['loai', 'loai thiet bi', 'type', 'device type', 'device_type'];

function parseCsvRows(text) {
  const clean = String(text || '').replace(/^\uFEFF/, '');
  const lines = clean.split(/\r?\n/).filter((l) => l.trim().length > 0);
  if (!lines.length) return [];
  const delimiter = lines[0].includes(';') && !lines[0].includes(',') ? ';' : ',';
  return lines.map((line) => {
    const cells = [];
    let current = '';
    let inQuotes = false;
    for (let i = 0; i < line.length; i += 1) {
      const ch = line[i];
      if (ch === '"') {
        if (inQuotes && line[i + 1] === '"') {
          current += '"';
          i += 1;
        } else {
          inQuotes = !inQuotes;
        }
      } else if (ch === delimiter && !inQuotes) {
        cells.push(current.trim());
        current = '';
      } else {
        current += ch;
      }
    }
    cells.push(current.trim());
    return cells;
  });
}

function DeviceEditModal({ item, elders, onSave, onClose }) {
  const isNew = !item;
  const [deviceType, setDeviceType] = useState(item?.deviceType || 'CAMERA');
  const [serialNumber, setSerialNumber] = useState(item?.serialNumber || '');
  const [modelName, setModelName] = useState(item?.modelName || '');
  const [assignedElderId, setAssignedElderId] = useState(() =>
    item?.assignedElderId ? formatShortUserId(item.assignedElderId) : ''
  );
  const [inventoryStatus, setInventoryStatus] = useState(item?.inventoryStatus || 'IN_STOCK');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  const matchedElder = useMemo(() => {
    const raw = assignedElderId.trim().toLowerCase();
    if (!raw) return undefined;
    const shortNorm = /^u\d+$/i.test(raw) ? formatShortUserId(raw).toLowerCase() : '';
    return elders.find(
      (e) =>
        String(e.id).toLowerCase() === raw ||
        (shortNorm && formatShortUserId(e.id).toLowerCase() === shortNorm)
    );
  }, [elders, assignedElderId]);

  const handleElderSelect = (nextId) => {
    setAssignedElderId(nextId);
    if (nextId.trim()) {
      if (inventoryStatus === 'IN_STOCK') setInventoryStatus('ASSIGNED');
    } else if (inventoryStatus === 'ASSIGNED') {
      setInventoryStatus('IN_STOCK');
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    const cleanSerial = serialNumber.trim();
    const cleanModel = modelName.trim();
    const cleanElderId = matchedElder ? matchedElder.id : assignedElderId.trim();
    if (!cleanSerial) {
      setError('Vui lòng nhập mã Serial.');
      return;
    }
    if (!cleanModel) {
      setError('Vui lòng nhập tên thiết bị / Model.');
      return;
    }
    setSaving(true);
    setError('');
    try {
      await onSave({
        deviceType,
        serialNumber: cleanSerial,
        modelName: cleanModel,
        inventoryStatus,
        assignedElderId: cleanElderId || null,
      });
    } catch (err) {
      setError(err?.message || 'Không thể lưu thiết bị.');
      setSaving(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} className="stack">
      <div className="grid-2 form">
        <label>
          Mã Serial *
          <input
            value={serialNumber}
            onChange={(e) => setSerialNumber(e.target.value)}
            placeholder="VD: CAM-AI-021"
          />
        </label>
        <label>
          Loại thiết bị *
          <select value={deviceType} onChange={(e) => setDeviceType(e.target.value)}>
            <option value="CAMERA">Camera AI</option>
            <option value="SMARTWATCH">Smartwatch AI</option>
          </select>
        </label>
        <label>
          Tên thiết bị / Model *
          <input
            value={modelName}
            onChange={(e) => setModelName(e.target.value)}
            placeholder="VD: CareNest Cam Pro 2K"
          />
        </label>
        <label>
          Trạng thái kho
          <select
            value={inventoryStatus}
            onChange={(e) => setInventoryStatus(e.target.value)}
          >
            <option value="IN_STOCK">Sẵn sàng trong kho (IN_STOCK)</option>
            <option value="ASSIGNED">Đã gắn hồ sơ (ASSIGNED)</option>
            <option value="MAINTENANCE">Bảo trì (MAINTENANCE)</option>
          </select>
        </label>
      </div>

      <div className="form" style={{ marginTop: 4 }}>
        <label>
          Chọn hồ sơ người dùng (tương ứng ID)
          <select
            value={matchedElder ? matchedElder.id : ''}
            onChange={(e) => handleElderSelect(e.target.value)}
          >
            <option value="">-- Chưa gán hồ sơ (Trong kho) --</option>
            {elders.map((elder) => {
              const shortId = formatShortUserId(elder.id);
              return (
                <option key={elder.id} value={shortId}>
                  {elder.fullName} · {elder.phone || 'Chưa có SĐT'} ({shortId})
                </option>
              );
            })}
          </select>
        </label>
        <label>
          ID hồ sơ người dùng (VD: u001)
          <input
            value={assignedElderId}
            onChange={(e) => handleElderSelect(e.target.value)}
            placeholder="Nhập u001 hoặc chọn hồ sơ (để trống nếu chưa gán)"
          />
        </label>
        {assignedElderId.trim() && (
          <small style={{ color: matchedElder ? '#0f766e' : '#b45309', fontWeight: 600 }}>
            {matchedElder
              ? `Khớp hồ sơ: ${matchedElder.fullName}${matchedElder.phone ? ` (${matchedElder.phone})` : ''}`
              : 'Lưu ý: ID này chưa khớp trong danh sách đã tải; hệ thống sẽ kiểm tra lại trên máy chủ khi lưu.'}
          </small>
        )}
      </div>

      {error && (
        <div className="import-error" role="alert">
          {error}
        </div>
      )}

      <div className="row" style={{ justifyContent: 'flex-end', gap: 8, marginTop: 8 }}>
        <Button variant="outline" onClick={onClose} disabled={saving}>
          Hủy
        </Button>
        <Button type="submit" variant="primary" icon="save" disabled={saving}>
          {saving ? 'Đang lưu...' : isNew ? 'Thêm thiết bị' : 'Lưu thay đổi'}
        </Button>
      </div>
    </form>
  );
}

function DeviceExcelImportModal({ elders, existingItems = [], onImported }) {
  const inputRef = useRef(null);
  const [fileName, setFileName] = useState('');
  const [rows, setRows] = useState([]);
  const [parseError, setParseError] = useState('');
  const [importing, setImporting] = useState(false);
  const [totalCostVnd, setTotalCostVnd] = useState('');
  const [supplierNote, setSupplierNote] = useState('');

  const elderMap = useMemo(() => {
    const map = new Map();
    elders.forEach((e) => {
      map.set(String(e.id).toLowerCase(), e);
      map.set(formatShortUserId(e.id).toLowerCase(), e);
    });
    return map;
  }, [elders]);

  const existingSerialMap = useMemo(() => {
    const map = new Map();
    existingItems.forEach((item) => {
      if (item?.serialNumber) {
        map.set(String(item.serialNumber).trim().toUpperCase(), item);
      }
    });
    return map;
  }, [existingItems]);

  const handleDownloadSampleCsv = () => {
    const sample = [
      'Tên thiết bị,Seri,ID,Loại',
      'CareNest Cam Pro 2K,CAM-AI-101,,Camera AI',
      'CareNest Watch S3,WATCH-AI-101,,Smartwatch AI',
    ].join('\r\n');
    const blob = new Blob([`\uFEFF${sample}`], { type: 'text/csv;charset=utf-8;' });
    downloadBlob(blob, 'Mau_NhapKho_ThietBi.csv');
  };

  const handleFile = async (file) => {
    setParseError('');
    setRows([]);
    setFileName('');
    if (!file) return;
    const lowerName = file.name.toLowerCase();
    if (!lowerName.endsWith('.xlsx') && !lowerName.endsWith('.csv')) {
      setParseError('Chỉ hỗ trợ file Excel (.xlsx) hoặc CSV (.csv).');
      return;
    }
    if (file.size > MAX_EXCEL_SIZE) {
      setParseError('Dung lượng file vượt quá giới hạn 5 MB.');
      return;
    }
    try {
      let tableRows = [];
      if (lowerName.endsWith('.csv')) {
        const text = await file.text();
        tableRows = parseCsvRows(text);
      } else {
        const sheets = await readXlsxFile(file);
        const firstSheet = sheets[0];
        tableRows = firstSheet?.data || [];
      }
      if (!tableRows.length) {
        setParseError('File trống, không có dữ liệu.');
        return;
      }
      const [headerRow = [], ...bodyRows] = tableRows;
      const headers = headerRow.map(normalizeHeader);

      const nameIdx = findColumnIndex(headers, NAME_ALIASES);
      const serialIdx = findColumnIndex(headers, SERIAL_ALIASES);
      const idIdx = findColumnIndex(headers, ID_ALIASES);
      const typeIdx = findColumnIndex(headers, TYPE_ALIASES);

      if (nameIdx === -1 || serialIdx === -1) {
        setParseError(
          'File Excel cần có tối thiểu cột "Tên" (hoặc "Tên thiết bị") và cột "Seri" (hoặc "Serial"). Có thể thêm cột "ID" để gắn trực tiếp với hồ sơ người dùng.'
        );
        return;
      }

      const seenSerials = new Set();
      const parsed = [];

      bodyRows.forEach((cells, idx) => {
        if (!cells || cells.every((c) => c === null || c === undefined || String(c).trim() === '')) {
          return;
        }
        const modelName = String(cells[nameIdx] ?? '').trim();
        const serialNumber = String(cells[serialIdx] ?? '').trim();
        const rawId = idIdx >= 0 ? String(cells[idIdx] ?? '').trim() : '';
        const rawType = typeIdx >= 0 ? String(cells[typeIdx] ?? '').trim() : '';
        const deviceType = inferDeviceType(rawType, modelName, serialNumber);

        const errors = [];
        if (!modelName) errors.push('Thiếu tên thiết bị');
        if (!serialNumber) errors.push('Thiếu mã Serial');
        if (serialNumber) {
          const key = serialNumber.toUpperCase();
          if (seenSerials.has(key)) errors.push(`Trùng Serial trong file (${serialNumber})`);
          if (existingSerialMap.has(key)) {
            const dup = existingSerialMap.get(key);
            errors.push(`Trùng Serial đã có trong kho (${dup.serialNumber})`);
          }
          seenSerials.add(key);
        }

        let matchedElder = null;
        if (rawId) {
          const lookupKey = /^u\d+$/i.test(rawId)
            ? formatShortUserId(rawId).toLowerCase()
            : rawId.toLowerCase();
          matchedElder = elderMap.get(lookupKey) || elderMap.get(rawId.toLowerCase()) || null;
          if (!matchedElder) {
            errors.push(`Không tìm thấy hồ sơ người dùng ứng với ID "${rawId}"`);
          }
        }

        parsed.push({
          line: idx + 2,
          modelName,
          serialNumber,
          deviceType,
          assignedElderId: matchedElder ? matchedElder.id : rawId,
          matchedElder,
          errors,
        });
      });

      if (!parsed.length) {
        setParseError('Không tìm thấy dòng dữ liệu nào trong sheet đầu tiên.');
        return;
      }

      setFileName(file.name);
      setRows(parsed);
    } catch (err) {
      setParseError(err?.message || 'Không thể đọc file Excel.');
    }
  };

  const validRows = useMemo(() => rows.filter((r) => r.errors.length === 0), [rows]);
  const errorCount = rows.length - validRows.length;

  const handleConfirmImport = async () => {
    if (!validRows.length) return;
    setImporting(true);
    setParseError('');
    try {
      const parsedCost = Number(String(totalCostVnd || '').replace(/[^\d]/g, '')) || 0;
      const payload = {
        items: validRows.map((r) => ({
          deviceType: r.deviceType,
          serialNumber: r.serialNumber,
          modelName: r.modelName,
          assignedElderId: r.assignedElderId || null,
        })),
        totalCostVnd: parsedCost > 0 ? parsedCost : null,
        supplierNote: supplierNote.trim() || null,
      };
      const res = await carenestApi.importDeviceInventory(payload);
      onImported(res, parsedCost > 0);
    } catch (err) {
      setParseError(err?.message || 'Lỗi khi nhập danh sách thiết bị lên máy chủ.');
      setImporting(false);
    }
  };

  return (
    <div className="stack">
      <div className="info-box row between wrap" style={{ gap: 10 }}>
        <div style={{ flex: 1, minWidth: 260 }}>
          <b>Định dạng file từ nhà cung cấp (.xlsx hoặc .csv):</b>
          <div style={{ marginTop: 6, fontSize: 13 }}>
            Cột bắt buộc: <b>Tên</b> (hoặc <b>Tên thiết bị / Model</b>), <b>Seri</b> (hoặc <b>Serial / Mã Serial</b>).
            <br />
            Cột tùy chọn: <b>ID</b> (ID hồ sơ người dùng — nếu có sẽ tự động gắn ngay), <b>Loại</b> (Camera AI / Smartwatch AI). Hệ thống tự tạo UUID thiết bị và chặn các mã Serial bị trùng.
          </div>
        </div>
        <Button variant="outline" icon="download" onClick={handleDownloadSampleCsv}>
          Tải file mẫu CSV
        </Button>
      </div>

      <section
        className="card import-step drop"
        style={{ padding: 20 }}
        onDragOver={(e) => e.preventDefault()}
        onDrop={(e) => {
          e.preventDefault();
          handleFile(e.dataTransfer.files?.[0]);
        }}
      >
        <div className="row between wrap" style={{ gap: 12 }}>
          <div>
            <b>{fileName ? `Đang xem: ${fileName}` : 'Kéo file .xlsx / .csv vào đây hoặc chọn từ máy (tối đa 5 MB)'}</b>
            <small style={{ display: 'block', opacity: 0.75 }}>
              Hệ thống kiểm tra trùng Serial trong file + trong kho và đối chiếu cột ID trước khi lưu.
            </small>
          </div>
          <Button variant="tint" icon="folder_open" onClick={() => inputRef.current?.click()}>
            Chọn file Excel / CSV
          </Button>
          <input
            ref={inputRef}
            type="file"
            accept=".xlsx,.csv"
            hidden
            onChange={(e) => {
              handleFile(e.target.files?.[0]);
              e.target.value = '';
            }}
          />
        </div>
      </section>

      {parseError && (
        <div className="import-error" role="alert">
          {parseError}
        </div>
      )}

      {rows.length > 0 && (
        <>
          <div className="row between wrap" style={{ gap: 8 }}>
            <div className="row wrap" style={{ gap: 8 }}>
              <Badge tone="green">{validRows.length} thiết bị hợp lệ</Badge>
              <Badge tone={errorCount ? 'red' : 'teal'}>{errorCount} dòng lỗi (sẽ bỏ qua)</Badge>
            </div>
          </div>

          <div className="card flush" style={{ maxHeight: 340, overflow: 'auto' }}>
            <Table
              head={['Dòng', 'Tên thiết bị', 'Mã Serial', 'Loại', 'ID & Hồ sơ người dùng', 'Kết quả']}
              empty="Không có dòng dữ liệu."
            >
              {rows.map((r) => (
                <tr key={r.line}>
                  <td>{r.line}</td>
                  <td>{r.modelName || '—'}</td>
                  <td><b>{r.serialNumber || '—'}</b></td>
                  <td>
                    <Badge tone={r.deviceType === 'CAMERA' ? 'teal' : 'blue'}>
                      {r.deviceType === 'CAMERA' ? 'Camera AI' : 'Smartwatch AI'}
                    </Badge>
                  </td>
                  <td>
                    {r.matchedElder ? (
                      <div>
                        <b>{r.matchedElder.fullName}</b>
                        <small style={{ display: 'block', opacity: 0.7 }}>{formatShortUserId(r.matchedElder.id)}</small>
                      </div>
                    ) : r.assignedElderId ? (
                      <small className="danger-text">{r.assignedElderId}</small>
                    ) : (
                      <small>Chưa gán (Trong kho)</small>
                    )}
                  </td>
                  <td className="result">
                    {r.errors.length ? (
                      r.errors.map((err) => (
                        <small className="danger-text" key={err} style={{ display: 'block' }}>
                          {err}
                        </small>
                      ))
                    ) : (
                      <Badge tone="green">Hợp lệ</Badge>
                    )}
                  </td>
                </tr>
              ))}
            </Table>
          </div>

          <div className="grid-2 form" style={{ marginTop: 4 }}>
            <label>
              Tổng tiền chi nhập lô thiết bị (VNĐ - tùy chọn)
              <input
                type="number"
                min={0}
                step={100000}
                value={totalCostVnd}
                onChange={(e) => setTotalCostVnd(e.target.value)}
                placeholder="VD: 15000000 (tự ghi nhận vào Dòng tiền đi)"
              />
            </label>
            <label>
              Ghi chú hóa đơn nhà cung cấp (tùy chọn)
              <input
                value={supplierNote}
                onChange={(e) => setSupplierNote(e.target.value)}
                placeholder="VD: Nhập lô Cam + Watch đợt tháng 12"
              />
            </label>
          </div>
        </>
      )}

      <div className="row" style={{ justifyContent: 'flex-end', gap: 8 }}>
        <Button
          variant="primary"
          icon="cloud_upload"
          disabled={!validRows.length || importing}
          onClick={handleConfirmImport}
        >
          {importing ? 'Đang import...' : `Import ${validRows.length} thiết bị`}
        </Button>
      </div>
    </div>
  );
}

export default function AdminDeviceManagement({ tabBar = null }) {
  const { match, notify, setModal } = useStore();
  const [inventory, setInventory] = useState(null);
  const [elders, setElders] = useState([]);
  const [invLoading, setInvLoading] = useState(false);
  const [invError, setInvError] = useState('');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [exporting, setExporting] = useState(false);

  const loadData = useCallback(async () => {
    setInvLoading(true);
    setInvError('');
    try {
      const [invRes, eldersRes] = await Promise.allSettled([
        carenestApi.getDeviceInventory(),
        carenestApi.listElders(0, 200),
      ]);
      if (invRes.status === 'fulfilled') {
        setInventory(invRes.value || null);
      } else {
        setInvError(invRes.reason?.message || 'Không thể tải kho thiết bị từ máy chủ.');
      }
      if (eldersRes.status === 'fulfilled') {
        setElders(eldersRes.value?.items || []);
      }
    } finally {
      setInvLoading(false);
    }
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      loadData();
    }, 0);
    return () => window.clearTimeout(timer);
  }, [loadData]);

  const filteredInventory = useMemo(() => {
    const items = inventory?.items || [];
    return items.filter((item) => {
      if (typeFilter !== 'ALL' && item.deviceType !== typeFilter) return false;
      if (statusFilter !== 'ALL' && item.inventoryStatus !== statusFilter) return false;
      return match(
        item.id || '',
        item.serialNumber,
        item.modelName,
        item.deviceType,
        item.inventoryStatus,
        item.assignedElderName || '',
        item.assignedElderId || '',
        formatShortUserId(item.assignedElderId)
      );
    });
  }, [inventory, typeFilter, statusFilter, match]);

  const openEditModal = (item = null) => {
    setModal({
      title: item ? `Chỉnh sửa thiết bị · ${item.serialNumber}` : 'Thêm thiết bị mới vào kho',
      className: 'modal-wide',
      content: (
        <DeviceEditModal
          item={item}
          elders={elders}
          onClose={() => setModal(null)}
          onSave={async (payload) => {
            if (item) {
              await carenestApi.updateDeviceInventoryItem(item.id, payload);
              notify(`Đã cập nhật thiết bị ${payload.serialNumber}.`);
            } else {
              await carenestApi.createDeviceInventoryItem(payload);
              notify(`Đã thêm thiết bị ${payload.serialNumber} vào kho.`);
            }
            setModal(null);
            await loadData();
          }}
        />
      ),
    });
  };

  const openImportModal = () => {
    setModal({
      title: 'Import danh sách thiết bị từ Excel / CSV nhà cung cấp',
      className: 'modal-wide',
      content: (
        <DeviceExcelImportModal
          elders={elders}
          existingItems={inventory?.items || []}
          onImported={(res, recordedCost) => {
            if (res?.summary) setInventory(res.summary);
            setModal(null);
            notify(
              recordedCost
                ? `Import thành công ${res?.createdCount ?? 0} thiết bị mới, đã sinh ID & ghi nhận dòng tiền chi.`
                : `Import thành công ${res?.createdCount ?? 0} thiết bị mới và tự động sinh ID.`
            );
          }}
        />
      ),
    });
  };

  const handleExportExcel = async () => {
    setExporting(true);
    try {
      const blob = await carenestApi.exportDeviceInventoryExcel({
        deviceType: typeFilter,
        status: statusFilter,
      });
      downloadBlob(blob, 'danh-sach-thiet-bi-kho.xlsx');
      notify('Đã xuất file Excel danh sách thiết bị.');
    } catch (err) {
      notify(err?.message || 'Không thể xuất file Excel.');
    } finally {
      setExporting(false);
    }
  };

  const handleDelete = async (item) => {
    if (!window.confirm(`Xóa thiết bị "${item.serialNumber}" (${item.modelName}) khỏi kho?`)) return;
    try {
      await carenestApi.deleteDeviceInventoryItem(item.id);
      notify(`Đã xóa thiết bị ${item.serialNumber}.`);
      await loadData();
    } catch (err) {
      notify(err?.message || 'Không thể xóa thiết bị.');
    }
  };

  return (
    <>
      <PageHead
        title="Quản lý thiết bị & Kho Serial"
        sub="Quản lý kho Camera AI, Smartwatch AI, import danh sách Excel từ nhà cung cấp và gắn Serial với ID hồ sơ người dùng"
      >
        <div className="row wrap" style={{ gap: 8 }}>
          <Button
            variant="primary"
            icon="download"
            className="lg"
            onClick={handleExportExcel}
            disabled={exporting}
          >
            {exporting ? 'Đang xuất...' : 'Export Excel thiết bị'}
          </Button>
          <Button variant="primary" icon="upload_file" className="lg" onClick={openImportModal}>
            Import Excel thiết bị
          </Button>
        </div>
      </PageHead>

      {tabBar}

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
                value={typeFilter}
                onChange={(e) => setTypeFilter(e.target.value)}
                aria-label="Lọc loại thiết bị"
              >
                <option value="ALL">Tất cả loại</option>
                <option value="CAMERA">Camera AI</option>
                <option value="SMARTWATCH">Smartwatch AI</option>
              </select>
              <select
                className="compact-select"
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
                aria-label="Lọc trạng thái kho"
              >
                <option value="ALL">Tất cả trạng thái</option>
                <option value="IN_STOCK">Trong kho (IN_STOCK)</option>
                <option value="ASSIGNED">Đã cấp phát (ASSIGNED)</option>
                <option value="MAINTENANCE">Bảo trì (MAINTENANCE)</option>
              </select>
            </div>
          </div>

          {invError ? (
            <div className="empty" style={{ padding: 24, color: '#b91c1c' }}>
              {invError}
            </div>
          ) : (
            <Table
              head={[
                'Mã Serial / ID',
                'Tên thiết bị / Model',
                'Loại thiết bị',
                'Trạng thái kho',
                'Ngày giờ nhập kho',
                'ID & Hồ sơ người dùng',
                'Thời điểm match',
                'Thao tác',
              ]}
              empty={invLoading ? 'Đang tải dữ liệu kho từ Backend...' : 'Không có thiết bị phù hợp bộ lọc.'}
            >
              {filteredInventory.map((item) => (
                <tr key={item.id}>
                  <td>
                    <b>{item.serialNumber}</b>
                    <small style={{ display: 'block', opacity: 0.65 }}>{item.id}</small>
                  </td>
                  <td>{item.modelName || '—'}</td>
                  <td>
                    <Badge tone={item.deviceType === 'CAMERA' ? 'teal' : 'blue'}>
                      {item.deviceType === 'CAMERA' ? 'Camera AI' : 'Smartwatch AI'}
                    </Badge>
                  </td>
                  <td>
                    <Badge
                      tone={
                        item.inventoryStatus === 'ASSIGNED'
                          ? 'green'
                          : item.inventoryStatus === 'MAINTENANCE'
                            ? 'red'
                            : 'orange'
                      }
                    >
                      {item.inventoryStatus === 'ASSIGNED'
                        ? 'Đã gắn hồ sơ'
                        : item.inventoryStatus === 'MAINTENANCE'
                          ? 'Bảo trì'
                          : 'Sẵn sàng trong kho'}
                    </Badge>
                  </td>
                  <td>{formatDateTime(item.createdAt)}</td>
                  <td>
                    {item.assignedElderName ? (
                      <div>
                        <b>{item.assignedElderName}</b>
                        <small style={{ display: 'block', opacity: 0.7 }} title={item.assignedElderId}>
                          {formatShortUserId(item.assignedElderId)}
                        </small>
                      </div>
                    ) : (
                      <small>Chưa gán</small>
                    )}
                  </td>
                  <td>{formatDateTime(item.assignedAt)}</td>
                  <td>
                    <div className="row" style={{ gap: 6 }}>
                      <Button variant="soft" icon="edit" onClick={() => openEditModal(item)}>
                        Sửa
                      </Button>
                      {item.inventoryStatus !== 'ASSIGNED' && (
                        <Button variant="outline" icon="delete" onClick={() => handleDelete(item)}>
                          Xóa
                        </Button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </Table>
          )}
        </div>
      </div>
    </>
  );
}
