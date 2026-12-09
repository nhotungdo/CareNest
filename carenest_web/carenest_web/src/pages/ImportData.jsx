import { useRef, useState } from 'react';
import { Badge, Button, Icon, PageHead, Table, Tabs } from '../components/ui.jsx';
import schema from '../data/importSchema.json';
import { readImport } from '../data/excel.js';
import { useStore } from '../store.jsx';

// Manager không được nhập tài khoản Manager
const allowed = { manager: ['family', 'staff', 'caregiver'], admin: ['family', 'staff', 'manager', 'caregiver'] };
const MAX_SIZE = 5 * 1024 * 1024;

export default function ImportData({ role }) {
  const { imported, importRows, notify, match } = useStore();
  const [key, setKey] = useState('family');
  const [preview, setPreview] = useState(null); // { fileName, sheets }
  const [error, setError] = useState('');
  const input = useRef(null);
  const type = schema[key];

  const reset = () => { setPreview(null); setError(''); };
  const load = async (file) => {
    reset();
    if (!file) return;
    if (!file.name.toLowerCase().endsWith('.xlsx')) return setError('Chỉ nhận file .xlsx.');
    if (file.size > MAX_SIZE) return setError('File lớn hơn 5 MB.');
    try {
      setPreview({ fileName: file.name, sheets: await readImport(file, type, imported) });
    } catch (e) {
      setError(e.message || 'Không đọc được file.');
    }
  };

  const all = preview?.sheets.flatMap((s) => s.rows) || [];
  const valid = all.filter((r) => !r.errors.length).length;

  const submit = () => {
    importRows(key, preview.sheets);
    notify(`Đã nhập ${valid} dòng ${type.label}.`);
    reset();
  };

  return (
    <>
      <PageHead title="Nhập dữ liệu từ Excel" sub="Tải file mẫu, điền thông tin, kiểm tra trước rồi nhập vào hệ thống">
        <Tabs value={key} onChange={(k) => { setKey(k); reset(); }} items={allowed[role].map((k) => [k, schema[k].label])} />
      </PageHead>

      <div className="grid-2">
        <section className="card import-step">
          <div className="card-head"><h2><Icon name="download" size={20} />1. Tải file mẫu</h2></div>
          <p>Mẫu {type.label} gồm sheet {type.sheets.map((s) => s.name).join(' và ')}, có sheet hướng dẫn.</p>
          <div className="row wrap">
            <a className="btn primary lg" href={`${import.meta.env.BASE_URL}templates/${type.file}`} download>File mẫu trống</a>
            <a className="btn outline lg" href={`${import.meta.env.BASE_URL}samples/Demo_${type.file}`} download>File dữ liệu demo</a>
          </div>
        </section>
        <section
          className="card import-step drop"
          onDragOver={(e) => e.preventDefault()}
          onDrop={(e) => { e.preventDefault(); load(e.dataTransfer.files[0]); }}
        >
          <div className="card-head"><h2><Icon name="upload_file" size={20} />2. Tải file lên</h2></div>
          <p>{preview ? `Đang xem: ${preview.fileName}` : 'Kéo file .xlsx vào đây hoặc chọn từ máy (tối đa 5 MB).'}</p>
          <div><Button variant="tint" icon="folder_open" className="lg" onClick={() => input.current.click()}>Chọn file Excel</Button></div>
          <input ref={input} type="file" accept=".xlsx" hidden onChange={(e) => { load(e.target.files[0]); e.target.value = ''; }} />
        </section>
      </div>

      {error && <div className="card import-error" role="alert">{error}</div>}

      {preview && (
        <>
          <div className="card row between wrap">
            <div className="row wrap">
              <b>3. Kiểm tra dữ liệu</b>
              <Badge tone="green">{valid} dòng hợp lệ</Badge>
              <Badge tone={all.length - valid ? 'red' : 'teal'}>{all.length - valid} dòng lỗi (sẽ bỏ qua)</Badge>
            </div>
            <div className="row">
              <Button variant="outline" className="lg" onClick={reset}>Hủy</Button>
              <Button variant="primary" icon="cloud_upload" className="lg" disabled={!valid} onClick={submit}>Nhập {valid} dòng</Button>
            </div>
          </div>
          {preview.sheets.map((s) => (
            <div className="card flush" key={s.name}>
              <div className="card-head pad"><h2>Sheet {s.name}</h2><small className="strong">{s.rows.length} dòng</small></div>
              <Table head={['Dòng', ...s.fields.slice(0, 4).map((f) => f.header), 'Kết quả']} empty="Sheet không có dữ liệu.">
                {s.rows.filter((r) => match(...Object.values(r.values))).map((r) => (
                  <tr key={r.line}>
                    <td>{r.line}</td>
                    {s.fields.slice(0, 4).map((f) => <td key={f.header}>{r.values[f.header] || '—'}</td>)}
                    <td className="result">
                      {r.errors.length ? r.errors.map((e) => <small className="danger-text" key={e}>{e}</small>) : <Badge tone="green">Hợp lệ</Badge>}
                    </td>
                  </tr>
                ))}
              </Table>
            </div>
          ))}
        </>
      )}
    </>
  );
}
