"""Tạo file mẫu và file dữ liệu demo từ src/data/importSchema.json (chạy ở thư mục gốc project)."""
import json, datetime as dt
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
from openpyxl.comments import Comment
from openpyxl.worksheet.datavalidation import DataValidation
from openpyxl.utils import get_column_letter

schema = json.load(open('src/data/importSchema.json', encoding='utf-8'))
ROWS = 500
thin = Side(style='thin', color='DFE3E2')
BORDER = Border(left=thin, right=thin, top=thin, bottom=thin)
fill = lambda c: PatternFill('solid', fgColor=c)

def style(c, bold=False, color='191C1C', bg=None, size=11):
    c.font = Font(name='Arial', bold=bold, color=color, size=size)
    if bg: c.fill = fill(bg)
    c.border = BORDER
    c.alignment = Alignment(vertical='center', wrap_text=True)

def to_value(fd, v):
    if v == '': return None
    if fd['type'] == 'date': return dt.datetime.strptime(v, '%d/%m/%Y')
    return v

def data_sheet(wb, sheet, rows):
    ws = wb.create_sheet(sheet['name'])
    ws.freeze_panes = 'B2'
    ws.row_dimensions[1].height = 34
    for i, fd in enumerate(sheet['fields'], 1):
        col = get_column_letter(i)
        h = ws.cell(1, i, fd['header'] + (' *' if fd['required'] else ''))
        style(h, True, 'FFFFFF' if fd['required'] else '005C55', '005C55' if fd['required'] else 'CCFBF1')
        if fd['note']: h.comment = Comment(fd['note'], 'CareNest')
        ws.column_dimensions[col].width = max(18, len(fd['header']) + 6, len(str(fd['example'])) + 4)
        fmt = 'dd/mm/yyyy' if fd['type'] == 'date' else '0' if fd['type'] == 'number' else '@'
        # định dạng cả cột để người dùng nhập SĐT/CCCD không mất số 0 đầu
        ws.column_dimensions[col].number_format = fmt
        for r in range(2, ROWS + 2):
            c = ws.cell(r, i); c.number_format = fmt; c.font = Font(name='Arial')
        rng = f'{col}2:{col}{ROWS + 1}'
        dv = None
        if fd['type'] == 'enum':
            dv = DataValidation(type='list', formula1='"%s"' % ','.join(fd['options']), allow_blank=True)
            dv.error = 'Hãy chọn một giá trị trong danh sách.'
        elif fd['type'] == 'number':
            dv = DataValidation(type='whole', operator='between', formula1=str(fd['min']), formula2=str(fd['max']), allow_blank=True)
            dv.error = f"Nhập số nguyên từ {fd['min']} đến {fd['max']}."
        elif fd['type'] == 'date':
            dv = DataValidation(type='date', operator='between', formula1='DATE(1900,1,1)', formula2='DATE(2100,1,1)', allow_blank=True)
            dv.error = 'Nhập ngày theo dạng dd/mm/yyyy.'
        if dv:
            dv.showErrorMessage = True; ws.add_data_validation(dv); dv.add(rng)
        for r, row in enumerate(rows, 2):
            c = ws.cell(r, i, to_value(fd, row[i - 1]))
    ws.auto_filter.ref = f'A1:{get_column_letter(len(sheet["fields"]))}{ROWS + 1}'

def guide(wb, t):
    ws = wb.active; ws.title = 'Huong_dan'
    for col, w in zip('ABCDE', (18, 30, 14, 40, 30)): ws.column_dimensions[col].width = w
    ws['A1'] = f"CareNest - Mẫu nhập dữ liệu {t['label']}"; ws['A1'].font = Font(name='Arial', bold=True, size=15, color='005C55')
    notes = [
        'Nhập dữ liệu vào các sheet ' + ', '.join(s['name'] for s in t['sheets']) + ', từ dòng 2. Không đổi tên sheet và tiêu đề cột.',
        'Cột có dấu * (tiêu đề nền xanh đậm) là bắt buộc. Ngày nhập dạng dd/mm/yyyy.',
        f'Tối đa {ROWS} dòng mỗi sheet. Bảng bên dưới có một dòng ví dụ cho từng cột (dữ liệu giả, không được nhập).',
        'File chứa dữ liệu cá nhân: chỉ chia sẻ cho người có quyền và xóa bản tạm sau khi nhập.',
    ]
    for i, n in enumerate(notes, 3):
        ws.cell(i, 1, f'{i - 2}. {n}').font = Font(name='Arial')
    r = 8
    for i, h in enumerate(['Sheet', 'Cột', 'Bắt buộc', 'Quy định', 'Ví dụ'], 1):
        style(ws.cell(r, i, h), True, 'FFFFFF', '005C55')
    for s in t['sheets']:
        for fd in s['fields']:
            r += 1
            rule = ' / '.join(fd['options']) if fd['type'] == 'enum' else fd['note'] or (f"Số từ {fd['min']} đến {fd['max']}" if fd['type'] == 'number' else 'Văn bản')
            for i, v in enumerate([s['name'], fd['header'], 'Có' if fd['required'] else 'Không', rule, str(fd['example'])], 1):
                style(ws.cell(r, i, v))

def build(key, path, rows_by_sheet):
    t = schema[key]; wb = Workbook(); guide(wb, t)
    for s in t['sheets']:
        data_sheet(wb, s, rows_by_sheet.get(s['name'], []))
    wb.save(path)

# ---- Dữ liệu demo (hoàn toàn giả) ----
samples = {
 'family': {
  'Gia_dinh': [
   ['GD-001','Đỗ Thu Trang','Con gái','0900001001','trang.family@example.com','Số 1 ngõ Mẫu, Dịch Vọng','Hà Nội','0900001002','Camera + Đồng hồ'],
   ['GD-002','Vũ Quang Huy','Con trai','0900001003','huy.family@example.com','Số 2 phố Mẫu, Láng Hạ','Hà Nội','','Đồng hồ'],
   ['GD-003','Hoàng Mai Chi','Cháu','0900001004','chi.family@example.com','Số 3 đường Mẫu, Mỹ Đình','Hà Nội','','Camera']],
  'Nguoi_cao_tuoi': [
   ['NCT-001','GD-001','Đỗ Văn Phúc','02/05/1950','Nam','000000001001','O+','Tăng huyết áp','Không','Theo đơn bác sĩ','CAM-201','Phòng khách','DH-201',50,110,94,''],
   ['NCT-002','GD-002','Vũ Thị Sen','18/11/1947','Nữ','000000001002','A+','Tiểu đường','Hải sản','Theo đơn bác sĩ','','','DH-202',55,115,93,''],
   ['NCT-003','GD-003','Hoàng Văn Lộc','25/01/1953','Nam','000000001003','Chưa rõ','','','','CAM-203','Phòng ngủ','','','','','Sống cùng cháu']]},
 'staff': {'Staff': [
   ['STF-101','Ngô Đức Anh','05/09/1998','Nam','000000002001','0900002001','ducanh.staff@example.com','Cầu Giấy, Hà Nội','Cụm A','Ca tối','Sơ cấp cứu',2,'01/12/2026'],
   ['STF-102','Bùi Khánh Linh','14/02/2000','Nữ','000000002002','0900002002','linh.staff@example.com','Nam Từ Liêm, Hà Nội','Cụm B','Ca đêm','Điều dưỡng',1,'01/12/2026'],
   ['STF-103','Đặng Minh Quân','30/06/1996','Nam','000000002003','0900002003','quan.staff@example.com','Đống Đa, Hà Nội','Cụm C','Ca sáng','',4,'']]},
 'manager': {'Manager': [
   ['MNG-101','Phan Thị Ngọc','20/04/1990','Nữ','000000003001','0900003001','ngoc.manager@example.com','Thanh Xuân, Hà Nội','Cầu Giấy','01/11/2026'],
   ['MNG-102','Trịnh Văn Sơn','08/08/1987','Nam','000000003002','0900003002','son.manager@example.com','Hà Đông, Hà Nội','Hà Đông','']]},
 'caregiver': {'Caregiver': [
   ['CG-101','Lương Thị Hạnh','15/07/1992','Nữ','000000004001','0900004001','hanh.care@example.com','Đống Đa, Hà Nội','Đống Đa','Tắm rửa + Dọn dẹp','Thứ 2 - Thứ 6','08:00 - 17:00','Điều dưỡng','Đã nộp',3],
   ['CG-102','Mai Văn Tú','03/03/1989','Nam','000000004002','0900004002','','Cầu Giấy, Hà Nội','Cầu Giấy','Chăm sóc cá nhân','Cuối tuần','07:00 - 11:00','','Đã nộp',5],
   ['CG-103','Chu Thị Yến','27/10/1995','Nữ','000000004003','0900004003','yen.care@example.com','Ba Đình, Hà Nội','Ba Đình','Dọn dẹp','Thứ 2, 4, 6','13:00 - 18:00','','Chưa nộp',1]]},
}
for key, t in schema.items():
    build(key, f"public/templates/{t['file']}", {})
    build(key, f"public/samples/Demo_{t['file']}", samples[key])
print('ok')
