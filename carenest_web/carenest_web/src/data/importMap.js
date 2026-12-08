// Chuyển dòng Excel thành dữ liệu hiển thị ở "Hồ sơ chung" và "Quản lý tài khoản"
const account = (email, role) => ({ email, role, last: 'Chưa đăng nhập', locked: false });

export function toProfiles(key, data) {
  if (key === 'family') {
    return (data.Gia_dinh || []).map((g) => {
      const elders = (data.Nguoi_cao_tuoi || []).filter((e) => e['Mã gia đình'] === g['Mã gia đình']);
      return {
        group: 'Gia đình',
        name: `Gia đình ${elders.map((e) => e['Họ và tên']).join(', ') || g['Họ tên người đại diện']}`,
        info: `Đại diện: ${g['Họ tên người đại diện']} · ${g['Số điện thoại']}`,
        scope: [...elders.flatMap((e) => [e['Mã camera'], e['Mã đồng hồ']]).filter(Boolean)].join(' · ') || g['Gói dịch vụ'],
        status: 'Mới nhập', tone: 'orange',
      };
    });
  }
  const map = {
    staff: ['Staff', 'Staff trực camera', (r) => [r['Cụm camera'], r['Ca trực']]],
    caregiver: ['Caregiver', 'Caregiver', (r) => [r['Dịch vụ'], r['Khu vực hoạt động']]],
  }[key];
  if (!map) return []; // Manager không nằm trong Hồ sơ chung
  const [sheet, group, scope] = map;
  return (data[sheet] || []).map((r) => ({
    group, name: r['Họ và tên'], info: `${r[`Mã ${sheet}`]} · ${r['Số điện thoại']}`,
    scope: scope(r).filter(Boolean).join(' · '), status: 'Mới nhập', tone: 'orange',
  }));
}

export function toAccounts(key, data) {
  const [sheet, role] = { family: ['Gia_dinh', 'Family'], staff: ['Staff', 'Staff trực camera'], manager: ['Manager', 'Manager'], caregiver: ['Caregiver', 'Caregiver'] }[key];
  return (data[sheet] || []).filter((r) => r.Email).map((r) => account(r.Email, role));
}
