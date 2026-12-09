import readXlsxFile from 'read-excel-file/browser';

const blank = (v) => v === null || v === undefined || String(v).trim() === '';
const pad = (n) => String(n).padStart(2, '0');

function parseDate(v) {
  if (v instanceof Date) return `${pad(v.getUTCDate())}/${pad(v.getUTCMonth() + 1)}/${v.getUTCFullYear()}`;
  const m = String(v).trim().match(/^(\d{1,2})\/(\d{1,2})\/(\d{4})$/);
  if (!m) return null;
  const [, d, mo, y] = m.map(Number);
  const date = new Date(Date.UTC(y, mo - 1, d));
  return date.getUTCDate() === d && date.getUTCMonth() === mo - 1 ? `${pad(d)}/${pad(mo)}/${y}` : null;
}

// Trả về [giá trị đã chuẩn hóa, lỗi]
function check(field, raw) {
  if (blank(raw)) return ['', field.required ? 'bắt buộc nhập' : null];
  const text = String(raw).trim();
  switch (field.type) {
    case 'date': {
      const d = parseDate(raw);
      return d ? [d, null] : [text, 'ngày phải có dạng dd/mm/yyyy'];
    }
    case 'phone': {
      const p = text.replace(/[\s.-]/g, '');
      return [p, /^0\d{9}$/.test(p) ? null : 'cần 10 số, bắt đầu bằng 0'];
    }
    case 'cccd': return [text, /^\d{12}$/.test(text) ? null : 'cần đúng 12 chữ số'];
    case 'email': return [text.toLowerCase(), /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(text) ? null : 'email không hợp lệ'];
    case 'enum': return [text, field.options.includes(text) ? null : `chỉ nhận: ${field.options.join(', ')}`];
    case 'number': {
      const n = Number(text);
      return [n, Number.isFinite(n) && n >= field.min && n <= field.max ? null : `cần số từ ${field.min} đến ${field.max}`];
    }
    default: return [text, null];
  }
}

/**
 * Đọc và kiểm tra file Excel theo schema.
 * existing: các dòng đã nhập trước đó { tênSheet: [row] } để phát hiện trùng.
 */
export async function readImport(file, type, existing = {}) {
  const book = await readXlsxFile(file);
  const result = [];
  for (const sheet of type.sheets) {
    const found = book.find((s) => s.sheet === sheet.name);
    if (!found) throw new Error(`Thiếu sheet "${sheet.name}". Hãy dùng đúng file mẫu ${type.label}.`);
    const [head = [], ...body] = found.data;
    const titles = head.map((h) => String(h ?? '').replace('*', '').trim());
    const missing = sheet.fields.filter((f) => !titles.includes(f.header)).map((f) => f.header);
    if (missing.length) throw new Error(`Sheet "${sheet.name}" thiếu cột: ${missing.join(', ')}.`);

    const seen = {};
    for (const f of sheet.fields.filter((x) => x.unique)) {
      seen[f.header] = new Set((existing[sheet.name] || []).map((r) => r[f.header]).filter(Boolean));
    }
    // Mã tham chiếu hợp lệ: dòng không lỗi trong file này hoặc đã nhập trước đó
    const refs = (name) => {
      const code = type.sheets.find((s) => s.name === name).fields[0].header;
      const inFile = result.find((s) => s.name === name)?.rows.filter((r) => !r.errors.length).map((r) => r.values[code]) || [];
      return new Set([...inFile, ...(existing[name] || []).map((r) => r[code])]);
    };

    const rows = [];
    body.forEach((cells, i) => {
      if (cells.every(blank)) return;
      const values = {};
      const errors = [];
      for (const f of sheet.fields) {
        const [value, error] = check(f, cells[titles.indexOf(f.header)]);
        values[f.header] = value;
        if (error) errors.push(`${f.header}: ${error}`);
        else if (value !== '' && f.unique && seen[f.header].has(value)) errors.push(`${f.header}: bị trùng (${value})`);
        else if (value !== '' && f.ref && !refs(f.ref).has(value)) errors.push(`${f.header}: không có "${value}" hợp lệ ở sheet ${f.ref}`);
        if (value !== '' && f.unique) seen[f.header].add(value);
      }
      const lo = values['Nhịp tim tối thiểu'];
      const hi = values['Nhịp tim tối đa'];
      if (typeof lo === 'number' && typeof hi === 'number' && lo >= hi) errors.push('Nhịp tim tối thiểu phải nhỏ hơn tối đa');
      rows.push({ line: i + 2, values, errors });
    });
    result.push({ name: sheet.name, fields: sheet.fields, rows });
  }
  return result;
}
