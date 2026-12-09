import json
def f(h, type='text', req=False, ex='', note='', options=None, **kw):
    d = dict(header=h, type=type, required=req, example=ex, note=note, **kw)
    if options: d.update(type='enum', options=options)
    return d
SEX = ['Nam', 'Nữ', 'Khác']
def person(code_h, prefix, n, name, dob, sex, cccd, phone, email, addr):
    return [
        f(code_h, 'code', True, f'{prefix}-{n}', 'Mã duy nhất, không trùng', unique=True),
        f('Họ và tên', req=True, ex=name),
        f('Ngày sinh', 'date', True, dob, 'dd/mm/yyyy'),
        f('Giới tính', req=True, ex=sex, options=SEX),
        f('Số CCCD', 'cccd', True, cccd, 'Đúng 12 chữ số', unique=True),
        f('Số điện thoại', 'phone', True, phone, '10 số, bắt đầu bằng 0'),
        f('Email', 'email', True, email, 'Dùng làm tài khoản đăng nhập', unique=True),
        f('Địa chỉ', req=True, ex=addr),
    ]
types = {
  'family': {'label': 'Family & Elder', 'file': 'CareNest_Family_Elder.xlsx', 'sheets': [
    {'name': 'Gia_dinh', 'fields': [
      f('Mã gia đình', 'code', True, 'GD-001', 'Mã duy nhất, không trùng', unique=True),
      f('Họ tên người đại diện', req=True, ex='Nguyễn Minh Anh'),
      f('Quan hệ với người cao tuổi', req=True, ex='Con gái', options=['Con trai', 'Con gái', 'Cháu', 'Vợ/Chồng', 'Khác']),
      f('Số điện thoại', 'phone', True, '0900000101', '10 số, bắt đầu bằng 0'),
      f('Email', 'email', True, 'minhanh@example.com', 'Dùng làm tài khoản đăng nhập', unique=True),
      f('Địa chỉ', req=True, ex='Số 1 ngõ Mẫu, phường Dịch Vọng'),
      f('Tỉnh/Thành phố', req=True, ex='Hà Nội'),
      f('Số điện thoại khẩn cấp phụ', 'phone', ex='0900000102'),
      f('Gói dịch vụ', req=True, ex='Camera + Đồng hồ', options=['Camera', 'Đồng hồ', 'Camera + Đồng hồ']),
    ]},
    {'name': 'Nguoi_cao_tuoi', 'fields': [
      f('Mã người cao tuổi', 'code', True, 'NCT-001', 'Mã duy nhất, không trùng', unique=True),
      f('Mã gia đình', 'code', True, 'GD-001', 'Phải có ở sheet Gia_dinh', ref='Gia_dinh'),
      f('Họ và tên', req=True, ex='Nguyễn Thị Lan'),
      f('Ngày sinh', 'date', True, '12/03/1958', 'dd/mm/yyyy'),
      f('Giới tính', req=True, ex='Nữ', options=SEX),
      f('Số CCCD', 'cccd', ex='000000000101', note='Đúng 12 chữ số', unique=True),
      f('Nhóm máu', ex='O+', options=['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-', 'Chưa rõ']),
      f('Bệnh nền', ex='Tăng huyết áp'),
      f('Dị ứng', ex='Không'),
      f('Thuốc đang dùng', ex='Theo đơn bác sĩ'),
      f('Mã camera', ex='CAM-012'),
      f('Vị trí lắp camera', ex='Phòng khách'),
      f('Mã đồng hồ', ex='DH-012'),
      f('Nhịp tim tối thiểu', 'number', ex=50, note='bpm, theo chỉ định bác sĩ', min=30, max=220),
      f('Nhịp tim tối đa', 'number', ex=110, note='bpm, theo chỉ định bác sĩ', min=30, max=220),
      f('SpO2 tối thiểu', 'number', ex=94, note='%, theo chỉ định bác sĩ', min=50, max=100),
      f('Ghi chú', ex=''),
    ]},
  ]},
  'staff': {'label': 'Staff trực camera', 'file': 'CareNest_Staff.xlsx', 'sheets': [{'name': 'Staff', 'fields':
    person('Mã Staff', 'STF', '101', 'Trần Văn Mẫu', '05/09/1998', 'Nam', '000000000201', '0900000201', 'staff101@example.com', 'Cầu Giấy, Hà Nội') + [
      f('Cụm camera', ex='Cụm A', options=['Cụm A', 'Cụm B', 'Cụm C']),
      f('Ca trực', req=True, ex='Ca tối', options=['Ca sáng', 'Ca chiều', 'Ca tối', 'Ca đêm']),
      f('Chứng chỉ', ex='Sơ cấp cứu'),
      f('Số năm kinh nghiệm', 'number', ex=2, min=0, max=60),
      f('Ngày vào làm', 'date', ex='01/12/2026', note='dd/mm/yyyy'),
    ]}]},
  'manager': {'label': 'Manager', 'file': 'CareNest_Manager.xlsx', 'sheets': [{'name': 'Manager', 'fields':
    person('Mã Manager', 'MNG', '101', 'Lê Thị Mẫu', '20/04/1990', 'Nữ', '000000000301', '0900000301', 'manager101@example.com', 'Thanh Xuân, Hà Nội') + [
      f('Khu vực phụ trách', req=True, ex='Cầu Giấy'),
      f('Ngày vào làm', 'date', ex='01/11/2026', note='dd/mm/yyyy'),
    ]}]},
  'caregiver': {'label': 'Caregiver', 'file': 'CareNest_Caregiver.xlsx', 'sheets': [{'name': 'Caregiver', 'fields':
    person('Mã Caregiver', 'CG', '101', 'Phạm Thị Mẫu', '15/07/1992', 'Nữ', '000000000401', '0900000401', 'caregiver101@example.com', 'Đống Đa, Hà Nội') + [
      f('Khu vực hoạt động', req=True, ex='Đống Đa'),
      f('Dịch vụ', req=True, ex='Tắm rửa + Dọn dẹp', options=['Tắm rửa', 'Dọn dẹp', 'Tắm rửa + Dọn dẹp', 'Chăm sóc cá nhân']),
      f('Ngày làm việc', ex='Thứ 2 - Thứ 6'),
      f('Khung giờ', ex='08:00 - 17:00'),
      f('Chứng chỉ', ex='Điều dưỡng'),
      f('Lý lịch tư pháp', req=True, ex='Đã nộp', options=['Đã nộp', 'Chưa nộp']),
      f('Số năm kinh nghiệm', 'number', ex=3, min=0, max=60),
    ]}]},
}
for fd in types['caregiver']['sheets'][0]['fields']:
    if fd['header'] == 'Email': fd.update(required=False, note='Có email thì được tạo tài khoản')
json.dump(types, open('src/data/importSchema.json', 'w'), ensure_ascii=False, indent=1)
