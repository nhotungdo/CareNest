import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Avatar, Badge, Button, GoogleMapLink, Icon, PageHead, Pagination, Table, Tabs } from '../components/ui.jsx';
import { SHIFT_TYPES, TODAY, addDays, formatDateVi } from '../data/constants.js';
import {
  formatAttendanceTime,
  formatDurationMinutes,
  listStaffAttendance,
  sourceLabelVi,
} from '../services/attendanceService.js';
import { applyAutoSchedule, intervalsOverlap, previewAutoSchedule } from '../services/shiftService.js';
import { useStore } from '../store.jsx';

const SHIFT_FILTER = {
  ALL: 'ALL',
  MORNING: SHIFT_TYPES.MORNING.code,
  AFTERNOON: SHIFT_TYPES.AFTERNOON.code,
  NIGHT: SHIFT_TYPES.NIGHT.code,
};

const SHIFT_STATUS_META = {
  ACTIVE: { label: 'Đang trực', tone: 'green' },
  SCHEDULED: { label: 'Đã lên lịch', tone: 'blue' },
  COMPLETED: { label: 'Hoàn tất', tone: 'teal' },
  CANCELLED: { label: 'Đã hủy', tone: 'orange' },
};

const MAX_INLINE_CHIPS = 2;

// Kiểm tra một ca trực có khớp với tab bộ lọc đang chọn hay không (Ca sáng / Ca chiều / Ca đêm / Tất cả)
// Kiểm tra một ca trực có khớp bộ lọc ca đang chọn (Sáng/Chiều/Đêm/Tất cả) hay không
function matchesShiftFilter(shift, activeFilter) {
  switch (activeFilter) {
    case SHIFT_TYPES.MORNING.code:
      return shift.shiftType === SHIFT_TYPES.MORNING.code;
    case SHIFT_TYPES.AFTERNOON.code:
      return shift.shiftType === SHIFT_TYPES.AFTERNOON.code;
    case SHIFT_TYPES.NIGHT.code:
      return shift.shiftType === SHIFT_TYPES.NIGHT.code;
    case SHIFT_FILTER.ALL:
    default:
      return true;
  }
}

// Tạo dữ liệu mặc định cho form tạo ca trực mới theo ngày và loại ca
function defaultForm(staffs, date, presetType = SHIFT_TYPES.AFTERNOON.code, initialElderlyIds = []) {
  const preset = SHIFT_TYPES[presetType] || SHIFT_TYPES.AFTERNOON;
  return {
    staffId: staffs[0]?.id || '',
    shiftDate: date || TODAY,
    shiftType: preset.code,
    shiftStart: preset.start,
    shiftEnd: preset.end,
    elderlyIds: initialElderlyIds,
    status: 'SCHEDULED',
    note: '',
  };
}

// Trang lập lịch ca trực và kiểm tra độ phủ 24/7 theo hộ người cao tuổi (UC-37)
export function ShiftPlanner() {
  const {
    staffs,
    shifts,
    families,
    match,
    loadShiftsForDate,
    refreshFromApi,
    createShift,
    updateShift,
    deleteShift,
    setModal,
    notify,
  } = useStore();

  const [searchParams, setSearchParams] = useSearchParams();
  const preselectedStaffIdParam = searchParams.get('staffId') || '';

  const yesterday = addDays(TODAY, -1);
  const tomorrow = addDays(TODAY, 1);

  // Chế độ xem toàn chiều rộng: 'shifts' (Lịch ca trực) | 'attendance' (Chấm công vào/ra ca) | 'coverage' (Độ phủ người cao tuổi)
  const [mainView, setMainView] = useState('shifts');
  const [selectedDate, setSelectedDate] = useState(TODAY);
  const [dateLoading, setDateLoading] = useState(false);

  // Nhật ký Check-in / Check-out của Staff theo ngày đang chọn
  const [attendanceLogs, setAttendanceLogs] = useState([]);
  const [attendanceLoading, setAttendanceLoading] = useState(false);
  const [attendanceFilter, setAttendanceFilter] = useState('ALL'); // ALL | CHECKED_IN | CHECKED_OUT
  const [attendancePage, setAttendancePage] = useState(1);
  const [attendancePageSize, setAttendancePageSize] = useState(10);

  const isPastDate = selectedDate < TODAY;
  const isFutureDate = selectedDate > TODAY;

  // Bộ lọc & phân trang cho Tab Lịch ca trực
  const [shiftTab, setShiftTab] = useState(SHIFT_FILTER.ALL);
  const [shiftPage, setShiftPage] = useState(1);
  const [shiftPageSize, setShiftPageSize] = useState(5);

  // Bộ lọc & phân trang cho Tab Độ phủ người cao tuổi
  const [coverageFilter, setCoverageFilter] = useState('all'); // all | uncovered | covered
  const [coverageQuery, setCoverageQuery] = useState('');
  const [coveragePage, setCoveragePage] = useState(1);
  const [coveragePageSize, setCoveragePageSize] = useState(10);

  // Slide-over Drawer cho Tạo / Sửa ca trực + Smart Elder Picker
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [editingId, setEditingId] = useState(null);
  const [form, setForm] = useState(() => defaultForm(staffs, TODAY));
  const [conflictError, setConflictError] = useState('');
  const [elderQuery, setElderQuery] = useState('');
  const [elderPickerTab, setElderPickerTab] = useState('available'); // available | all | selected
  const [staffQuery, setStaffQuery] = useState('');
  const [staffOpen, setStaffOpen] = useState(false);
  const [staffFilter, setStaffFilter] = useState('free'); // free | online | all

  // Popup xác nhận nhanh Tự động xếp lịch trực (1 chạm: chỉ hỗ trợ Hôm nay hoặc Ngày mai)
  const [autoOpen, setAutoOpen] = useState(false);
  const [autoDate, setAutoDate] = useState(TODAY);
  const [autoPreview, setAutoPreview] = useState(null);
  const [autoBusy, setAutoBusy] = useState(false);
  const [autoError, setAutoError] = useState('');

  const buildAutoPayload = (targetDate) => ({
    startDate: targetDate,
    endDate: targetDate,
    workShifts: ['MORNING', 'AFTERNOON', 'NIGHT'],
    overwriteScheduled: false,
    autoAssignMissingElders: true,
  });

  const loadAutoPreviewForDate = async (targetDate) => {
    setAutoDate(targetDate);
    setAutoBusy(true);
    setAutoError('');
    setAutoPreview(null);
    try {
      const res = await previewAutoSchedule(buildAutoPayload(targetDate));
      setAutoPreview(res);
    } catch (err) {
      setAutoError(err?.message || 'Không thể tải danh sách lịch trực dự kiến.');
    } finally {
      setAutoBusy(false);
    }
  };

  const openAutoModal = () => {
    const initialDate = selectedDate === tomorrow ? tomorrow : TODAY;
    setAutoOpen(true);
    loadAutoPreviewForDate(initialDate);
  };

  const runAutoApply = async () => {
    setAutoBusy(true);
    setAutoError('');
    try {
      const res = await applyAutoSchedule(buildAutoPayload(autoDate));
      setAutoOpen(false);
      setAutoPreview(null);
      setSelectedDate(autoDate);
      await loadShiftsForDate(autoDate);
      if (refreshFromApi) {
        await refreshFromApi();
      }
      notify(
        `Đã lưu lịch trực ngày ${formatDateVi(autoDate)}: tạo mới ${res.createdCount} ca, cập nhật ${res.updatedCount} ca.`
      );
    } catch (err) {
      setAutoError(err?.message || 'Không thể lưu lịch trực tự động.');
    } finally {
      setAutoBusy(false);
    }
  };

  const loadAttendanceForDate = useCallback(async (dateStr) => {
    setAttendanceLoading(true);
    try {
      const rows = await listStaffAttendance({ date: dateStr, size: 100 });
      setAttendanceLogs(rows);
    } catch {
      setAttendanceLogs([]);
    } finally {
      setAttendanceLoading(false);
    }
  }, []);

  // Tự động tải ca trực và lịch sử chấm công trực tiếp từ MySQL mỗi khi chuyển ngày
  useEffect(() => {
    let cancelled = false;
    const timer = setTimeout(async () => {
      if (cancelled) return;
      setDateLoading(true);
      try {
        await Promise.all([
          loadShiftsForDate(selectedDate),
          loadAttendanceForDate(selectedDate),
        ]);
      } catch (err) {
        if (!cancelled) notify(err.message || 'Không tải được lịch ca trực cho ngày đã chọn.');
      } finally {
        if (!cancelled) setDateLoading(false);
      }
    }, 0);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [selectedDate, loadShiftsForDate, loadAttendanceForDate, notify]);

  // Khi mở ngăn đặt lịch và đổi ngày trực sang ngày tương lai khác, tải sẵn ca trực ngày đó để kiểm tra trùng giờ chính xác
  useEffect(() => {
    if (!drawerOpen || !form.shiftDate || form.shiftDate === selectedDate) return undefined;
    let cancelled = false;
    const timer = setTimeout(async () => {
      if (cancelled) return;
      try {
        await loadShiftsForDate(form.shiftDate);
      } catch {
        // Không chặn giao diện
      }
    }, 0);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [drawerOpen, form.shiftDate, selectedDate, loadShiftsForDate]);

  // Đổi ngày trực đang xem và đưa trang danh sách ca về trang 1
  const selectDate = (nextDate) => {
    if (!nextDate) return;
    setSelectedDate(nextDate);
    setShiftPage(1);
    setCoveragePage(1);
    setAttendancePage(1);
    if (!editingId && nextDate >= TODAY) {
      setForm((prev) => ({
        ...prev,
        shiftDate: nextDate,
        status: nextDate > TODAY ? 'SCHEDULED' : prev.status,
      }));
    }
  };

  // Tự động chọn nhân viên đầu tiên khi danh sách Staff tải xong từ database
  const effectiveStaffId = staffs.some((s) => s.id === form.staffId) ? form.staffId : (staffs[0]?.id || '');
  const selectedStaff = staffs.find((s) => s.id === effectiveStaffId) || null;
  const maxEldersForStaff = selectedStaff?.maxConcurrentElders || 10;

  // Danh sách hộ đã được phân công cho Staff đang chọn (Bước 1 -> Bước 2)
  const selectedStaffAssignedIds = useMemo(
    () => (Array.isArray(selectedStaff?.assignedElderIds) ? selectedStaff.assignedElderIds : []),
    [selectedStaff]
  );
  const selectedStaffElders = useMemo(() => {
    const idSet = new Set(selectedStaffAssignedIds);
    return families.filter((f) => idSet.has(f.id));
  }, [families, selectedStaffAssignedIds]);

  const dayShifts = useMemo(
    () => shifts.filter((s) => s.shiftDate === selectedDate),
    [shifts, selectedDate]
  );

  const morningCount = useMemo(
    () => dayShifts.filter((s) => s.shiftType === SHIFT_TYPES.MORNING.code).length,
    [dayShifts]
  );
  const afternoonCount = useMemo(
    () => dayShifts.filter((s) => s.shiftType === SHIFT_TYPES.AFTERNOON.code).length,
    [dayShifts]
  );
  const nightCount = useMemo(
    () => dayShifts.filter((s) => s.shiftType === SHIFT_TYPES.NIGHT.code).length,
    [dayShifts]
  );

  // Xử lý chuyển tab lọc ca (Tất cả / Ca sáng / Ca chiều / Ca đêm) và đồng bộ khung giờ mặc định trên form
  // Lọc danh sách ca trực và ma trận độ phủ theo nút bấm chọn ca (Tất cả / Sáng / Chiều / Đêm)
  const handleShiftFilterChange = (nextFilter) => {
    setShiftTab(nextFilter);
    setShiftPage(1);
    if (editingId) return;

    let selectedPreset = null;
    if (nextFilter === SHIFT_TYPES.MORNING.code) {
      selectedPreset = SHIFT_TYPES.MORNING;
    } else if (nextFilter === SHIFT_TYPES.AFTERNOON.code) {
      selectedPreset = SHIFT_TYPES.AFTERNOON;
    } else if (nextFilter === SHIFT_TYPES.NIGHT.code) {
      selectedPreset = SHIFT_TYPES.NIGHT;
    }

    if (selectedPreset) {
      setForm((prev) => ({
        ...prev,
        shiftType: selectedPreset.code,
        shiftStart: selectedPreset.start,
        shiftEnd: selectedPreset.end,
      }));
    }
  };

  const visibleShifts = useMemo(
    () =>
      dayShifts.filter((s) => {
        if (!matchesShiftFilter(s, shiftTab)) return false;
        const st = staffs.find((x) => x.id === s.staffId);
        const elderNames = s.elderlyIds
          .map((eid) => families.find((f) => f.id === eid)?.name || '')
          .join(' ');
        return match(st?.fullName, st?.staffCode, s.note, elderNames, s.shiftStart, s.shiftEnd);
      }),
    [dayShifts, shiftTab, staffs, families, match]
  );

  const shiftTotalPages = Math.max(1, Math.ceil(visibleShifts.length / shiftPageSize));
  const safeShiftPage = Math.min(shiftPage, shiftTotalPages);
  const pagedShifts = visibleShifts.slice((safeShiftPage - 1) * shiftPageSize, safeShiftPage * shiftPageSize);

  const filteredAttendance = useMemo(
    () =>
      attendanceLogs.filter((row) => {
        if (attendanceFilter !== 'ALL' && row.attendanceStatus !== attendanceFilter) return false;
        return match(row.staffName, row.staffCode, row.staffPhone, row.workShift, row.note);
      }),
    [attendanceLogs, attendanceFilter, match]
  );
  const checkedInCount = useMemo(
    () => attendanceLogs.filter((r) => r.attendanceStatus === 'CHECKED_IN').length,
    [attendanceLogs]
  );
  const attendanceTotalPages = Math.max(1, Math.ceil(filteredAttendance.length / attendancePageSize));
  const safeAttendancePage = Math.min(attendancePage, attendanceTotalPages);
  const pagedAttendance = filteredAttendance.slice(
    (safeAttendancePage - 1) * attendancePageSize,
    safeAttendancePage * attendancePageSize
  );

  // Tính độ phủ giám sát cho toàn bộ người cao tuổi (tự động đưa hộ CHƯA CÓ CA lên đầu)
  const coverageByElderly = useMemo(
    () =>
      families
        .map((f) => {
          const covering = dayShifts
            .filter((s) => s.status !== 'CANCELLED' && s.elderlyIds.includes(f.id))
            .map((s) => {
              const st = staffs.find((x) => x.id === s.staffId);
              return {
                shiftId: s.id,
                shiftType: s.shiftType,
                time: `${s.shiftStart}–${s.shiftEnd}`,
                staffName: st ? `${st.fullName} (${st.staffCode})` : s.staffId,
              };
            });
          return { elder: f, covering };
        })
        .sort((a, b) => a.covering.length - b.covering.length),
    [families, dayShifts, staffs]
  );

  const uncoveredCount = coverageByElderly.filter((c) => c.covering.length === 0).length;
  const coveredCount = coverageByElderly.length - uncoveredCount;
  const coveragePct = families.length ? Math.round((coveredCount / families.length) * 100) : 100;
  const scheduledStaffCount = useMemo(
    () => new Set(dayShifts.filter((s) => s.status !== 'CANCELLED').map((s) => s.staffId)).size,
    [dayShifts]
  );

  // Lọc + phân trang bảng Độ phủ người cao tuổi
  const filteredCoverage = useMemo(() => {
    const q = coverageQuery.trim().toLowerCase();
    return coverageByElderly.filter(({ elder, covering }) => {
      if (coverageFilter === 'uncovered' && covering.length > 0) return false;
      if (coverageFilter === 'covered' && covering.length === 0) return false;
      if (!match(elder.name, elder.cam, elder.address, elder.phone)) return false;
      if (!q) return true;
      return [elder.name, elder.cam, elder.address, elder.phone, elder.room]
        .filter(Boolean)
        .join(' ')
        .toLowerCase()
        .includes(q);
    });
  }, [coverageByElderly, coverageFilter, coverageQuery, match]);

  const coverageTotalPages = Math.max(1, Math.ceil(filteredCoverage.length / coveragePageSize));
  const safeCoveragePage = Math.min(coveragePage, coverageTotalPages);
  const pagedCoverage = filteredCoverage.slice(
    (safeCoveragePage - 1) * coveragePageSize,
    safeCoveragePage * coveragePageSize
  );

  // Theo dõi các Staff khác đang cùng giám sát hộ trong khung giờ chọn (chỉ hiển thị thông tin, vẫn cho phép gán thêm Staff)
  const sharedElderMap = useMemo(() => {
    const map = new Map();
    const sameDay = shifts.filter(
      (s) => s.id !== editingId && s.shiftDate === form.shiftDate && s.status !== 'CANCELLED'
    );
    for (const sh of sameDay) {
      if (!intervalsOverlap(form.shiftStart, form.shiftEnd, sh.shiftStart, sh.shiftEnd)) continue;
      const st = staffs.find((x) => x.id === sh.staffId);
      const label = `${st ? st.fullName : sh.staffId} (${sh.shiftStart}–${sh.shiftEnd})`;
      for (const eid of sh.elderlyIds) {
        if (!map.has(eid)) map.set(eid, []);
        map.get(eid).push(label);
      }
    }
    return map;
  }, [shifts, editingId, form.shiftDate, form.shiftStart, form.shiftEnd, staffs]);

  const pickerElders = useMemo(() => {
    const q = elderQuery.trim().toLowerCase();
    return selectedStaffElders.filter((f) => {
      const isChecked = form.elderlyIds.includes(f.id);
      const hasStaff = sharedElderMap.has(f.id);
      if (elderPickerTab === 'available' && hasStaff && !isChecked) return false;
      if (elderPickerTab === 'selected' && !isChecked) return false;
      if (!q) return true;
      return [f.name, f.cam, f.address, f.phone, f.room]
        .filter(Boolean)
        .join(' ')
        .toLowerCase()
        .includes(q);
    });
  }, [selectedStaffElders, elderQuery, elderPickerTab, form.elderlyIds, sharedElderMap]);

  // Số ca mà mỗi Staff đã có trong ngày đang đặt lịch (để Manager chọn người còn rảnh)
  const staffDayLoad = useMemo(() => {
    const map = new Map();
    for (const s of shifts) {
      if (s.id === editingId || s.shiftDate !== form.shiftDate || s.status === 'CANCELLED') continue;
      map.set(s.staffId, (map.get(s.staffId) || 0) + 1);
    }
    return map;
  }, [shifts, editingId, form.shiftDate]);

  const pickerStaffs = useMemo(() => {
    const q = staffQuery.trim().toLowerCase();
    return staffs
      .filter((s) => {
        if (staffFilter === 'free' && (staffDayLoad.get(s.id) || 0) > 0) return false;
        if (staffFilter === 'free' && s.accountStatus === 'LOCKED') return false;
        if (staffFilter === 'online' && (s.dutyStatus !== 'ONLINE' || s.accountStatus === 'LOCKED')) return false;
        if (!q) return true;
        return [s.fullName, s.staffCode, s.clusterName, s.phone, s.skills]
          .filter(Boolean)
          .join(' ')
          .toLowerCase()
          .includes(q);
      })
      .sort((a, b) => {
        const lockA = a.accountStatus === 'LOCKED' ? 1 : 0;
        const lockB = b.accountStatus === 'LOCKED' ? 1 : 0;
        if (lockA !== lockB) return lockA - lockB;
        return (staffDayLoad.get(a.id) || 0) - (staffDayLoad.get(b.id) || 0);
      });
  }, [staffs, staffQuery, staffFilter, staffDayLoad]);

  const freeStaffCount = useMemo(
    () => staffs.filter((s) => s.accountStatus !== 'LOCKED' && !(staffDayLoad.get(s.id) || 0)).length,
    [staffs, staffDayLoad]
  );
  const onlineStaffCount = useMemo(
    () => staffs.filter((s) => s.accountStatus !== 'LOCKED' && s.dutyStatus === 'ONLINE').length,
    [staffs]
  );

  const availableEldersCount = useMemo(
    () => selectedStaffElders.filter((f) => !sharedElderMap.has(f.id)).length,
    [selectedStaffElders, sharedElderMap]
  );

  // Mở Drawer tạo ca trực mới — tự động nạp sẵn danh sách hộ đã được phân công cho Staff (Bước 1 -> Bước 2)
  const openCreateDrawer = useCallback((preselectedElderId = null, targetDateOverride = null, preferredStaffId = null) => {
    const presetType = shiftTab !== SHIFT_FILTER.ALL ? shiftTab : SHIFT_TYPES.AFTERNOON.code;
    const defaultScheduleDate =
      targetDateOverride || (selectedDate < TODAY ? tomorrow : selectedDate);

    let chosenStaff = null;
    if (preferredStaffId) {
      chosenStaff = staffs.find((s) => s.id === preferredStaffId) || null;
    }
    if (!chosenStaff && preselectedElderId) {
      chosenStaff = staffs.find(
        (s) => s.accountStatus !== 'LOCKED' && (s.assignedElderIds || []).includes(preselectedElderId)
      ) || null;
    }
    if (!chosenStaff) {
      chosenStaff =
        staffs.find((s) => s.accountStatus !== 'LOCKED' && (s.assignedElderIds || []).length > 0) ||
        staffs[0] ||
        null;
    }

    const assignedForChosen = chosenStaff?.assignedElderIds || [];
    const initialIds = preselectedElderId
      ? (assignedForChosen.includes(preselectedElderId) ? [preselectedElderId] : assignedForChosen)
      : [...assignedForChosen];

    setEditingId(null);
    setConflictError('');
    setElderQuery('');
    setElderPickerTab('all');
    const base = defaultForm(staffs, defaultScheduleDate, presetType, initialIds);
    setForm({
      ...base,
      staffId: chosenStaff?.id || base.staffId,
    });
    setDrawerOpen(true);
  }, [shiftTab, selectedDate, tomorrow, staffs]);

  // Nếu đi từ trang Hồ sơ Staff (?staffId=...) thì tự mở Drawer xếp ca cho đúng Staff đó
  useEffect(() => {
    if (!preselectedStaffIdParam || staffs.length === 0) return;
    if (!staffs.some((s) => s.id === preselectedStaffIdParam)) return;
    const timer = setTimeout(() => {
      openCreateDrawer(null, null, preselectedStaffIdParam);
      const next = new URLSearchParams(searchParams);
      next.delete('staffId');
      setSearchParams(next, { replace: true });
    }, 0);
    return () => clearTimeout(timer);
  }, [preselectedStaffIdParam, staffs, openCreateDrawer, searchParams, setSearchParams]);

  // Mở Drawer chỉnh sửa một ca trực có sẵn
  // Mở Drawer ở chế độ chỉnh sửa một ca trực hiện có
  const startEdit = (shift) => {
    setEditingId(shift.id);
    setConflictError('');
    setElderQuery('');
    setElderPickerTab('all');
    setForm({
      staffId: shift.staffId,
      shiftDate: shift.shiftDate,
      shiftType: shift.shiftType,
      shiftStart: shift.shiftStart,
      shiftEnd: shift.shiftEnd,
      elderlyIds: [...shift.elderlyIds],
      status: shift.status,
      note: shift.note || '',
    });
    setDrawerOpen(true);
  };

  // Đóng Drawer tạo/sửa ca và reset lỗi form
  const closeDrawer = () => {
    setDrawerOpen(false);
    setEditingId(null);
    setConflictError('');
  };

  // Tự động điền khung giờ bắt đầu/kết thúc mặc định khi Manager chọn loại ca (Sáng/Chiều/Đêm)
  // Chọn loại ca trong form tạo/sửa ca và tự động điền khung giờ tương ứng (07:00-15:00 / 15:00-23:00 / 23:00-07:00)
  const handleShiftTypeChange = (type) => {
    const preset = SHIFT_TYPES[type];
    setForm((prev) => ({
      ...prev,
      shiftType: type,
      shiftStart: preset?.start || prev.shiftStart,
      shiftEnd: preset?.end || prev.shiftEnd,
    }));
  };

  // Chọn hoặc bỏ chọn một người cao tuổi trong danh sách gán cho ca trực
  // Tích chọn hoặc bỏ chọn một hộ người cao tuổi trong ca trực
  const toggleElderly = (eid) => {
    setForm((prev) => {
      const exists = prev.elderlyIds.includes(eid);
      return {
        ...prev,
        elderlyIds: exists ? prev.elderlyIds.filter((x) => x !== eid) : [...prev.elderlyIds, eid],
      };
    });
  };

  // Chọn nhanh tất cả các hộ đã phân công cho Staff hiện tại (trong giới hạn hạn mức)
  const autoPickAvailableElders = () => {
    const freeIds = selectedStaffElders
      .map((f) => f.id)
      .slice(0, maxEldersForStaff);
    setForm((prev) => ({ ...prev, elderlyIds: freeIds }));
  };

  // Mở Modal xem đầy đủ danh sách Người cao tuổi được gán cho 1 ca trực (bảng rộng, có cuộn, dễ quan sát)
  // Mở modal xem đầy đủ danh sách hộ người cao tuổi thuộc một ca trực
  const openShiftEldersModal = (shift, staffObj) => {
    const shMeta = SHIFT_TYPES[shift.shiftType] || SHIFT_TYPES.AFTERNOON;
    const maxCap = staffObj?.maxConcurrentElders || 10;
    const items = shift.elderlyIds.map((eid, idx) => ({
      idx: idx + 1,
      id: eid,
      elder: families.find((f) => f.id === eid) || null,
    }));

    setModal({
      title: `Hộ giám sát của ${staffObj?.fullName || shift.staffId}`,
      className: 'shift-elders-modal',
      content: (
        <>
          <div className="shift-modal-summary">
            <Badge tone={shMeta.tone}>{shMeta.label}</Badge>
            <span><b>{shift.shiftStart} – {shift.shiftEnd}</b> · Ngày {shift.shiftDate}</span>
            <Badge tone="teal">{items.length} / {maxCap} hộ</Badge>
          </div>
          <div className="shift-modal-scroll">
            <table className="shift-modal-table">
              <thead>
                <tr>
                  <th style={{ width: 38 }}>#</th>
                  <th>Người cao tuổi & Địa chỉ</th>
                  <th>Phòng / Khu vực</th>
                  <th>Liên hệ khẩn cấp</th>
                  <th style={{ width: 88 }}>Đồng hồ</th>
                </tr>
              </thead>
              <tbody>
                {items.map(({ idx, id, elder }) => (
                  <tr key={id}>
                    <td className="muted-cell">{idx}</td>
                    <td>
                      <div className="row tight">
                        <Avatar
                          src={elder?.avatar}
                          letter={elder?.letter || '?'}
                          tone={elder?.tone || 'teal'}
                          size={32}
                        />
                        <div className="shift-modal-cell-main">
                          <b>
                            {elder ? elder.name : id}
                            {elder?.age ? <span className="elder-age"> · {elder.age}t</span> : null}
                          </b>
                          <small>{elder?.address || 'Hồ sơ từ hệ thống'}</small>
                        </div>
                      </div>
                    </td>
                    <td>
                      <b>{elder?.cam || '—'}</b>
                      <small>{elder?.room || 'Chưa rõ phòng'}</small>
                    </td>
                    <td>
                      <b>{elder?.phone || '115'}</b>
                      <small>{elder?.relative || 'Người giám hộ'}</small>
                    </td>
                    <td>
                      <Badge tone={elder?.watchOnline ? 'green' : 'orange'}>
                        {elder?.watchOnline ? 'Trực tuyến' : 'Ngoại tuyến'}
                      </Badge>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      ),
    });
  };

  // Lưu ca trực mới hoặc cập nhật ca trực; nếu đặt cho ngày tương lai khác thì tự động chuyển tới ngày đó để quan sát ngay
  // Tạo mới hoặc cập nhật ca trực sau khi validate trùng giờ qua shiftService (POST / PUT /api/v1/shifts)
  const handleSubmit = async (e) => {
    e.preventDefault();
    setConflictError('');
    try {
      const normalizedStatus = form.shiftDate > TODAY ? 'SCHEDULED' : form.status;
      const payload = { ...form, staffId: effectiveStaffId, status: normalizedStatus };
      if (editingId) {
        await updateShift(editingId, payload);
      } else {
        await createShift(payload);
      }
      if (payload.shiftDate && payload.shiftDate !== selectedDate) {
        setSelectedDate(payload.shiftDate);
        setShiftPage(1);
        setCoveragePage(1);
      }
      closeDrawer();
    } catch (err) {
      setConflictError(err.message || 'Không thể lưu ca trực do xung đột dữ liệu.');
    }
  };

  // Xác nhận và xóa một ca trực khỏi lịch phân công
  // Xóa ca trực khỏi lịch và cập nhật lại trạng thái độ phủ hộ gia đình (DELETE /api/v1/shifts/{id})
  const handleDelete = async (shift) => {
    const st = staffs.find((x) => x.id === shift.staffId);
    if (!window.confirm(`Xóa ca trực ${shift.shiftStart}–${shift.shiftEnd} của ${st?.fullName || 'nhân viên'}?`)) return;
    await deleteShift(shift.id);
    if (editingId === shift.id) closeDrawer();
  };

  const capacityRatio = Math.min(100, Math.round((form.elderlyIds.length / Math.max(1, maxEldersForStaff)) * 100));
  const capacityTone =
    form.elderlyIds.length > maxEldersForStaff
      ? 'danger'
      : form.elderlyIds.length === maxEldersForStaff
        ? 'warn'
        : '';

  return (
    <>
      <PageHead
        title="Lập lịch ca trực"
        sub="Quản lý ca trực theo ngày và tự động chặn trùng khung giờ."
      >
        <div className="row wrap">
          <Link to="/manager/staffs" className="btn outline lg">
            <Icon name="badge" size={16} />
            Nhân viên trực
          </Link>
          <Button variant="outline" icon="auto_awesome" className="lg" onClick={openAutoModal}>
            Tự động xếp lịch
          </Button>
          <Button variant="primary" icon="add_circle" className="lg" onClick={() => openCreateDrawer()}>
            {isFutureDate ? `Đặt lịch ngày ${formatDateVi(selectedDate).split(', ')[1]}` : 'Tạo ca trực mới'}
          </Button>
        </div>
      </PageHead>

      {/* Thanh điều hướng ngày: xem lịch hôm trước / hôm nay / đặt lịch tương lai */}
      <div className="card date-nav-bar">
        <div className="row wrap" style={{ gap: 8 }}>
          <Button
            variant="outline"
            icon="chevron_left"
            onClick={() => selectDate(addDays(selectedDate, -1))}
            title="Xem ngày hôm trước"
          >
            Ngày trước
          </Button>
          <Button
            variant={selectedDate === yesterday ? 'primary' : 'soft'}
            onClick={() => selectDate(yesterday)}
          >
            Hôm qua
          </Button>
          <Button
            variant={selectedDate === TODAY ? 'primary' : 'soft'}
            onClick={() => selectDate(TODAY)}
          >
            Hôm nay
          </Button>
          <Button
            variant={selectedDate === tomorrow ? 'primary' : 'soft'}
            onClick={() => selectDate(tomorrow)}
          >
            Ngày mai
          </Button>
          <input
            type="date"
            className="date-input"
            value={selectedDate}
            onChange={(e) => selectDate(e.target.value)}
            aria-label="Chọn ngày xem hoặc đặt lịch"
          />
          <Button
            variant="outline"
            icon="chevron_right"
            onClick={() => selectDate(addDays(selectedDate, 1))}
            title="Xem / đặt lịch ngày tiếp theo"
          >
            Ngày sau
          </Button>
        </div>
        <div className="row tight wrap">
          <b style={{ fontSize: 13.5 }}>{formatDateVi(selectedDate)}</b>
          {isPastDate && <Badge tone="orange">Lịch sử (Chỉ xem)</Badge>}
          {selectedDate === TODAY && <Badge tone="green">Hôm nay</Badge>}
          {isFutureDate && <Badge tone="blue">Kế hoạch tương lai</Badge>}
          {dateLoading && <Badge tone="teal">Đang tải...</Badge>}
        </div>
      </div>

      {isPastDate && (
        <div className="alert-banner warn" role="status" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
          <span className="row tight">
            <Icon name="history" size={18} />
            <span>
              Đang xem <b>lịch sử ca trực ngày {formatDateVi(selectedDate)}</b> (chế độ chỉ xem để tra cứu, không chỉnh sửa ca đã qua).
            </span>
          </span>
          <div className="row tight">
            <Button variant="outline" onClick={() => selectDate(TODAY)}>Về hôm nay</Button>
            <Button variant="primary" icon="event_upcoming" onClick={() => openCreateDrawer(null, tomorrow)}>
              Đặt lịch ngày mai
            </Button>
          </div>
        </div>
      )}

      {/* Thanh KPI tổng quan nhanh độ phủ giám sát trong ngày */}
      <div className="grid-4">
        <div
          className="card stat clickable"
          onClick={() => setMainView('shifts')}
          title="Xem bảng Lịch ca trực"
        >
          <div>
            <small>Tổng ca ngày {selectedDate}</small>
            <strong>{dayShifts.length}</strong>
            <small>Sáng {morningCount} · Chiều {afternoonCount} · Đêm {nightCount}</small>
          </div>
          <span className="square lg blue"><Icon name="calendar_month" size={22} /></span>
        </div>

        <div
          className="card stat clickable"
          onClick={() => {
            setMainView('coverage');
            setCoverageFilter('covered');
            setCoveragePage(1);
          }}
          title="Xem các hộ đã được phủ ca"
        >
          <div>
            <small>Hộ đã được phủ ca</small>
            <strong>{coveredCount} / {families.length}</strong>
            <small className="ok-text">Độ phủ đạt {coveragePct}%</small>
          </div>
          <span className="square lg green"><Icon name="verified_user" size={22} /></span>
        </div>

        <div
          className="card stat clickable"
          onClick={() => {
            setMainView('coverage');
            setCoverageFilter('uncovered');
            setCoveragePage(1);
          }}
          title="Bấm để lọc ngay các hộ chưa có ca trực"
        >
          <div>
            <small>Hộ chưa có ca trực</small>
            <strong>{uncoveredCount}</strong>
            <small className={uncoveredCount ? 'warn-text' : 'ok-text'}>
              {uncoveredCount ? 'Bấm để gán Staff ngay' : '100% hộ an toàn'}
            </small>
          </div>
          <span className={`square lg ${uncoveredCount ? 'orange' : 'teal'}`}>
            <Icon name={uncoveredCount ? 'warning' : 'check_circle'} size={22} />
          </span>
        </div>

        <div className="card stat">
          <div>
            <small>Staff tham gia trực</small>
            <strong>{scheduledStaffCount} / {staffs.length}</strong>
            <small>Nhân sự có lịch hôm nay</small>
          </div>
          <span className="square lg teal"><Icon name="badge" size={22} /></span>
        </div>
      </div>

      {/* Thanh chuyển 3 góc nhìn toàn chiều rộng */}
      <div className="view-bar">
        <Tabs
          value={mainView}
          onChange={setMainView}
          items={[
            ['shifts', `Lịch ca trực (${dayShifts.length})`],
            ['attendance', `Chấm công Vào / Ra (${attendanceLogs.length})`],
            ['coverage', `Độ phủ người cao tuổi (${uncoveredCount ? `${uncoveredCount} chưa có ca` : `${families.length} hộ`})`],
          ]}
        />
        <small>
          {mainView === 'shifts'
            ? 'Bấm "Tạo ca trực mới" hoặc "Sửa" để mở ngăn phân ca bên phải.'
            : mainView === 'attendance'
              ? 'Ghi nhận tự động giờ đăng nhập (Check-in) và đăng xuất (Check-out) của Staff trực ca.'
              : 'Các hộ chưa có ca trực được ưu tiên xếp trên cùng để tránh bỏ sót SOS.'}
        </small>
      </div>

      {/* TAB 1: Bảng Lịch ca trực toàn chiều rộng */}
      {mainView === 'shifts' && (
        <section className="card flush">
          <div className="card-head pad">
            <h2>
              <Icon name="calendar_month" size={20} />
              Danh sách ca trực ngày {selectedDate}
            </h2>
            <Tabs
              value={shiftTab}
              onChange={handleShiftFilterChange}
              items={[
                [SHIFT_FILTER.ALL, `Tất cả (${dayShifts.length})`],
                [SHIFT_TYPES.MORNING.code, `${SHIFT_TYPES.MORNING.label} (${morningCount})`],
                [SHIFT_TYPES.AFTERNOON.code, `${SHIFT_TYPES.AFTERNOON.label} (${afternoonCount})`],
                [SHIFT_TYPES.NIGHT.code, `${SHIFT_TYPES.NIGHT.label} (${nightCount})`],
              ]}
            />
          </div>

          <Table
            head={['Nhân viên trực', 'Khung giờ ca', 'Check-in / Check-out', 'Người cao tuổi được gán', 'Trạng thái', 'Thao tác']}
            empty={`Chưa có ca trực nào cho ngày ${selectedDate}.`}
          >
            {pagedShifts.map((sh) => {
              const st = staffs.find((x) => x.id === sh.staffId);
              const shMeta = SHIFT_TYPES[sh.shiftType] || SHIFT_TYPES.AFTERNOON;
              const statusMeta = SHIFT_STATUS_META[sh.status] || SHIFT_STATUS_META.SCHEDULED;
              const maxCap = st?.maxConcurrentElders || 10;
              const previewIds = sh.elderlyIds.slice(0, MAX_INLINE_CHIPS);
              const extraCount = sh.elderlyIds.length - previewIds.length;
              const matchedLog = attendanceLogs.find((r) => r.shiftId === sh.id)
                || attendanceLogs.find((r) => r.staffId === sh.staffId && r.workShift === sh.shiftType);
              const effectiveIn = sh.checkInAt || matchedLog?.checkInAt || null;
              const effectiveOut = sh.checkOutAt || matchedLog?.checkOutAt || null;

              return (
                <tr key={sh.id} className={editingId === sh.id ? 'row-editing' : ''}>
                  <td>
                    <div className="row">
                      <Avatar letter={st?.letter || 'S'} tone={st?.tone || 'teal'} size={34} />
                      <div>
                        <b>{st ? st.fullName : sh.staffId}</b>
                        <small>{st?.staffCode} · {st?.clusterName || sh.note || 'Trực giám sát'}</small>
                      </div>
                    </div>
                  </td>
                  <td>
                    <Badge tone={shMeta.tone}>{shMeta.label}</Badge>
                    <small className="strong dark">{sh.shiftStart} – {sh.shiftEnd}</small>
                  </td>
                  <td>
                    {effectiveIn ? (
                      <>
                        <b className="ok-text">Vào: {formatAttendanceTime(effectiveIn)}</b>
                        <small>
                          {effectiveOut ? `Ra: ${formatAttendanceTime(effectiveOut)}` : 'Đang trong ca trực'}
                        </small>
                      </>
                    ) : (
                      <small style={{ color: 'var(--muted)' }}>Chưa Check-in</small>
                    )}
                  </td>
                  <td>
                    <div className="chip-list">
                      {previewIds.map((eid) => {
                        const el = families.find((f) => f.id === eid);
                        return (
                          <span className="mini-chip" key={eid}>
                            {el ? `${el.name.split('(')[0].trim()} · ${el.cam}` : eid}
                          </span>
                        );
                      })}
                      {extraCount > 0 && (
                        <button
                          type="button"
                          className="chip-more"
                          onClick={() => openShiftEldersModal(sh, st)}
                        >
                          +{extraCount} hộ khác
                        </button>
                      )}
                    </div>
                    <small>
                      Tải ca: <b>{sh.elderlyIds.length} / {maxCap} hộ</b>
                      {sh.elderlyIds.length > 0 && (
                        <>
                          {' · '}
                          <button type="button" className="link" onClick={() => openShiftEldersModal(sh, st)}>
                            Xem chi tiết
                          </button>
                        </>
                      )}
                    </small>
                  </td>
                  <td>
                    <Badge tone={statusMeta.tone}>{statusMeta.label}</Badge>
                  </td>
                  <td>
                    {isPastDate ? (
                      <div className="row tight right">
                        <Badge tone="gray">Lịch sử</Badge>
                      </div>
                    ) : (
                      <div className="row tight right">
                        <Button variant="outline" icon="edit" onClick={() => startEdit(sh)}>Sửa</Button>
                        <Button variant="ghost" icon="delete" onClick={() => handleDelete(sh)}>Xóa</Button>
                      </div>
                    )}
                  </td>
                </tr>
              );
            })}
          </Table>

          <Pagination
            page={safeShiftPage}
            pageSize={shiftPageSize}
            totalItems={visibleShifts.length}
            onPageChange={setShiftPage}
            onPageSizeChange={setShiftPageSize}
            label="ca trực"
          />
        </section>
      )}

      {/* TAB 2: Bảng Chấm công Check-in / Check-out của Staff */}
      {mainView === 'attendance' && (
        <section className="card flush">
          <div className="card-head pad">
            <h2>
              <Icon name="schedule" size={20} />
              Nhật ký Đăng nhập (Check-in) &amp; Đăng xuất (Check-out) ngày {selectedDate}
            </h2>
            <div className="row tight wrap">
              <Tabs
                value={attendanceFilter}
                onChange={(next) => {
                  setAttendanceFilter(next);
                  setAttendancePage(1);
                }}
                items={[
                  ['ALL', `Tất cả (${attendanceLogs.length})`],
                  ['CHECKED_IN', `Đang trực (${checkedInCount})`],
                  ['CHECKED_OUT', `Đã ra ca (${attendanceLogs.length - checkedInCount})`],
                ]}
              />
              <Button
                variant="outline"
                icon="refresh"
                disabled={attendanceLoading}
                onClick={() => loadAttendanceForDate(selectedDate)}
              >
                {attendanceLoading ? 'Đang tải...' : 'Làm mới'}
              </Button>
            </div>
          </div>

          <Table
            head={[
              'Nhân viên trực',
              'Ca làm việc',
              'Giờ đăng nhập (Check-in)',
              'Giờ đăng xuất (Check-out)',
              'Thời lượng trực',
              'Trạng thái',
            ]}
            empty={
              attendanceLoading
                ? 'Đang tải nhật ký chấm công...'
                : `Chưa có lượt đăng nhập / Check-in nào của Staff trong ngày ${selectedDate}.`
            }
          >
            {pagedAttendance.map((row) => {
              const shMeta = SHIFT_TYPES[row.workShift] || null;
              const isIn = row.attendanceStatus === 'CHECKED_IN';
              const isForgotCheckout = row.checkOutSource === 'FORGOT_CHECKOUT';
              const letter = (row.staffName || 'S').trim().split(/\s+/).pop().charAt(0).toUpperCase();
              return (
                <tr key={row.id}>
                  <td>
                    <div className="row">
                      <Avatar letter={letter} tone={isForgotCheckout ? 'red' : (isIn ? 'green' : 'teal')} size={34} />
                      <div>
                        <b>
                          <Link to={`/manager/staffs/${row.staffId}`} className="link">
                            {row.staffName}
                          </Link>{' '}
                          <span className="muted-code">({row.staffCode})</span>
                        </b>
                        <small>{row.staffPhone || '—'}</small>
                      </div>
                    </div>
                  </td>
                  <td>
                    {shMeta ? <Badge tone={shMeta.tone}>{shMeta.label}</Badge> : <Badge tone="blue">Ca trực</Badge>}
                    <small>
                      {row.shiftStart && row.shiftEnd
                        ? `${String(row.shiftStart).slice(0, 5)} – ${String(row.shiftEnd).slice(0, 5)}`
                        : 'Không gắn ca định sẵn'}
                    </small>
                  </td>
                  <td>
                    <b className="ok-text">{formatAttendanceTime(row.checkInAt)}</b>
                    <small>{sourceLabelVi(row.checkInSource)}</small>
                  </td>
                  <td>
                    {row.checkOutAt ? (
                      <>
                        <b>{formatAttendanceTime(row.checkOutAt)}</b>
                        <small>{sourceLabelVi(row.checkOutSource)}</small>
                      </>
                    ) : isForgotCheckout ? (
                      <Badge tone="red">Quên Check-out</Badge>
                    ) : (
                      <small style={{ color: '#15803d', fontWeight: 600 }}>Chưa Check-out</small>
                    )}
                  </td>
                  <td>
                    <b>{formatDurationMinutes(row.durationMinutes)}</b>
                    {row.note ? (
                      <small style={isForgotCheckout ? { color: '#b91c1c', fontWeight: 600 } : undefined}>
                        {row.note}
                      </small>
                    ) : null}
                  </td>
                  <td>
                    <Badge tone={isForgotCheckout ? 'red' : (isIn ? 'green' : 'teal')}>
                      {isForgotCheckout ? 'Quên Check-out' : (isIn ? 'Đang trực ca' : 'Đã kết ca')}
                    </Badge>
                  </td>
                </tr>
              );
            })}
          </Table>

          <Pagination
            page={safeAttendancePage}
            pageSize={attendancePageSize}
            totalItems={filteredAttendance.length}
            onPageChange={setAttendancePage}
            onPageSizeChange={setAttendancePageSize}
            label="lượt chấm công"
          />
        </section>
      )}

      {/* TAB 2: Bảng Độ phủ người cao tuổi toàn chiều rộng (có tìm kiếm, lọc chưa phủ ca & phân trang) */}
      {mainView === 'coverage' && (
        <section className="card flush">
          <div className="card-head pad">
            <Tabs
              value={coverageFilter}
              onChange={(next) => {
                setCoverageFilter(next);
                setCoveragePage(1);
              }}
              items={[
                ['all', `Tất cả (${families.length})`],
                ['uncovered', `Chưa có ca (${uncoveredCount})`],
                ['covered', `Đã phủ ca (${coveredCount})`],
              ]}
            />
            <label className="inline-search">
              <Icon name="search" size={16} />
              <input
                value={coverageQuery}
                onChange={(e) => {
                  setCoverageQuery(e.target.value);
                  setCoveragePage(1);
                }}
                placeholder="Tìm tên, địa chỉ, SĐT..."
              />
            </label>
          </div>

          <Table
            head={['Người cao tuổi & Địa chỉ', 'Liên hệ khẩn cấp', `Ca trực ngày ${selectedDate}`, 'Trạng thái phủ', 'Thao tác']}
            empty="Không tìm thấy người cao tuổi phù hợp bộ lọc."
          >
            {pagedCoverage.map(({ elder, covering }) => (
              <tr key={elder.id}>
                <td>
                  <div className="row">
                    <Avatar src={elder.avatar} letter={elder.letter} tone={elder.tone} size={34} />
                    <div>
                      <b>{elder.name}</b>
                      <div className="addr-inline">
                        <small>{elder.address}</small>
                        {elder.address && <GoogleMapLink address={elder.address} label="Map" />}
                      </div>
                    </div>
                  </div>
                </td>
                <td>
                  <b>{elder.relative || 'Người giám hộ'}</b>
                  <small>Khẩn cấp: {elder.phone}</small>
                </td>
                <td>
                  {covering.length > 0 ? (
                    <div className="coverage-lines">
                      {covering.map((c) => (
                        <small key={c.shiftId} className="dark">
                          • <b>{SHIFT_TYPES[c.shiftType]?.label || c.shiftType}</b> ({c.time}): {c.staffName}
                        </small>
                      ))}
                    </div>
                  ) : (
                    <small className="warn-text">Chưa có Staff phụ trách trong ngày.</small>
                  )}
                </td>
                <td>
                  <Badge tone={covering.length ? 'green' : 'orange'}>
                    {covering.length ? `Đã phủ (${covering.length} ca)` : 'Chưa có ca'}
                  </Badge>
                </td>
                <td>
                  <div className="row tight right">
                    {isPastDate ? (
                      <Badge tone="gray">Chỉ xem</Badge>
                    ) : (
                      <Button
                        variant={covering.length ? 'outline' : 'primary'}
                        icon="add_task"
                        onClick={() => openCreateDrawer(elder.id)}
                      >
                        Gán ca nhanh
                      </Button>
                    )}
                  </div>
                </td>
              </tr>
            ))}
          </Table>

          <Pagination
            page={safeCoveragePage}
            pageSize={coveragePageSize}
            totalItems={filteredCoverage.length}
            onPageChange={setCoveragePage}
            onPageSizeChange={setCoveragePageSize}
            pageSizeOptions={[10, 20, 50]}
            label="người cao tuổi"
          />
        </section>
      )}

      {/* SLIDE-OVER DRAWER: Tạo / Chỉnh sửa ca trực + Smart Elder Picker */}
      {drawerOpen && (
        <div className="drawer-overlay" onClick={closeDrawer}>
          <aside className="drawer wide" role="dialog" aria-modal="true" onClick={(e) => e.stopPropagation()}>
            <div className="drawer-head">
              <h2>
                <Icon name={editingId ? 'edit_calendar' : 'add_task'} size={20} />
                {editingId ? 'Chỉnh sửa ca trực' : 'Tạo ca trực mới'}
              </h2>
              <Button variant="ghost" icon="close" onClick={closeDrawer}>Đóng</Button>
            </div>

            <form className="drawer-body split form" id="shift-drawer-form" onSubmit={handleSubmit}>
              <div className="drawer-col info">
              <p>
                Tự động chặn <b>trùng khung giờ</b> và <b>vượt hạn mức hộ</b> của mỗi nhân viên.
              </p>

              {conflictError && (
                <div className="alert-banner danger" role="alert">
                  <Icon name="warning" size={18} />
                  <span>{conflictError}</span>
                </div>
              )}

              <div className="staff-picker">
                <span className="field-label">Nhân viên trực *</span>

                {/* Thẻ tóm tắt Staff đang chọn — bấm để mở bảng tìm & chọn */}
                <button
                  type="button"
                  className={`staff-selected ${staffOpen ? 'open' : ''}`}
                  onClick={() => setStaffOpen((v) => !v)}
                  aria-expanded={staffOpen}
                >
                  {selectedStaff ? (
                    <>
                      <Avatar letter={selectedStaff.letter} tone={selectedStaff.tone} size={36} />
                      <span className="staff-info">
                        <b>{selectedStaff.fullName}</b>
                        <small>
                          {selectedStaff.staffCode} · {selectedStaff.clusterName} · tối đa {maxEldersForStaff} hộ
                          {(staffDayLoad.get(selectedStaff.id) || 0) > 0
                            ? ` · đã có ${staffDayLoad.get(selectedStaff.id)} ca`
                            : ' · chưa có ca'}
                        </small>
                      </span>
                    </>
                  ) : (
                    <span className="staff-info"><b>Chưa chọn nhân viên</b></span>
                  )}
                  <span className="staff-change">
                    {staffOpen ? 'Thu gọn' : 'Đổi'}
                    <Icon name={staffOpen ? 'expand_less' : 'expand_more'} size={18} />
                  </span>
                </button>

                {staffOpen && (
                  <div className="staff-panel">
                    <label className="picker-search">
                      <Icon name="search" size={16} />
                      <input
                        autoFocus
                        value={staffQuery}
                        onChange={(e) => setStaffQuery(e.target.value)}
                        placeholder="Gõ tên, mã STF, SĐT, khu vực trực..."
                      />
                      {staffQuery && (
                        <button type="button" className="link" onClick={() => setStaffQuery('')}>Xóa</button>
                      )}
                    </label>
                    <Tabs
                      value={staffFilter}
                      onChange={setStaffFilter}
                      items={[
                        ['free', `Còn rảnh (${freeStaffCount})`],
                        ['online', `Đang trực (${onlineStaffCount})`],
                        ['all', `Tất cả (${staffs.length})`],
                      ]}
                    />
                    <div className="staff-rows" role="listbox" aria-label="Danh sách nhân viên trực">
                      {pickerStaffs.length === 0 && (
                        <small style={{ padding: '10px 4px', textAlign: 'center' }}>
                          Không có nhân viên phù hợp — thử chuyển sang tab "Tất cả" hoặc đổi từ khóa.
                        </small>
                      )}
                      {pickerStaffs.map((s) => {
                        const locked = s.accountStatus === 'LOCKED';
                        const selected = s.id === effectiveStaffId;
                        const dayLoad = staffDayLoad.get(s.id) || 0;
                        return (
                          <button
                            type="button"
                            key={s.id}
                            role="option"
                            aria-selected={selected}
                            disabled={locked}
                            className={`staff-row ${selected ? 'picked' : ''}`}
                            onClick={() => {
                              setForm((prev) => ({
                                ...prev,
                                staffId: s.id,
                                elderlyIds: [...(s.assignedElderIds || [])],
                              }));
                              setConflictError('');
                              setStaffOpen(false);
                              setStaffQuery('');
                            }}
                          >
                            <Avatar letter={s.letter} tone={s.tone} size={28} />
                            <span className="staff-row-main">
                              <b>{s.fullName}</b>
                              <small>{s.staffCode} · {s.clusterName}</small>
                            </span>
                            <span className="staff-row-tags">
                              {locked ? (
                                <Badge tone="red">Đã khóa</Badge>
                              ) : (
                                <Badge tone={s.dutyStatus === 'ONLINE' ? 'green' : 'blue'}>
                                  {s.dutyStatus === 'ONLINE' ? 'Đang trực' : 'Nghỉ ca'}
                                </Badge>
                              )}
                              <Badge tone={dayLoad ? 'orange' : 'gray'}>{dayLoad ? `${dayLoad} ca` : 'Rảnh'}</Badge>
                            </span>
                            {selected && <Icon name="check_circle" size={18} />}
                          </button>
                        );
                      })}
                    </div>
                    <small className="muted">
                      Hiển thị {pickerStaffs.length} / {staffs.length} nhân viên · Ưu tiên người còn rảnh ở trên cùng
                    </small>
                  </div>
                )}
              </div>

              <div className="grid-2">
                <label>
                  Ngày trực *
                  <input
                    type="date"
                    min={TODAY}
                    value={form.shiftDate}
                    onChange={(e) => {
                      const nextD = e.target.value;
                      setForm((prev) => ({
                        ...prev,
                        shiftDate: nextD,
                        status: nextD > TODAY ? 'SCHEDULED' : prev.status,
                      }));
                    }}
                    required
                  />
                </label>
                <label>
                  Loại ca
                  <select
                    value={form.shiftType}
                    onChange={(e) => handleShiftTypeChange(e.target.value)}
                  >
                    {Object.values(SHIFT_TYPES).map((sh) => (
                      <option key={sh.code} value={sh.code}>{sh.label}</option>
                    ))}
                  </select>
                </label>
              </div>

              <div className="grid-2">
                <label>
                  Giờ bắt đầu *
                  <input
                    type="time"
                    value={form.shiftStart}
                    onChange={(e) => setForm({ ...form, shiftStart: e.target.value })}
                    required
                  />
                </label>
                <label>
                  Giờ kết thúc *
                  <input
                    type="time"
                    value={form.shiftEnd}
                    onChange={(e) => setForm({ ...form, shiftEnd: e.target.value })}
                    required
                  />
                </label>
              </div>

              <label>
                Trạng thái ca
                <select
                  value={form.shiftDate > TODAY ? 'SCHEDULED' : form.status}
                  onChange={(e) => setForm({ ...form, status: e.target.value })}
                  disabled={form.shiftDate > TODAY}
                >
                  {form.shiftDate <= TODAY && <option value="ACTIVE">Đang trực</option>}
                  <option value="SCHEDULED">Đã lên lịch</option>
                  {form.shiftDate <= TODAY && <option value="COMPLETED">Hoàn tất</option>}
                </select>
              </label>

              <label>
                Ghi chú ca trực
                <input
                  placeholder="VD: Theo dõi nhóm nguy cơ cao..."
                  value={form.note}
                  onChange={(e) => setForm({ ...form, note: e.target.value })}
                />
              </label>
              </div>

              {/* Cột phải: chọn Người cao tuổi — khu vực rộng, thẻ lớn, dễ quan sát */}
              <div className="drawer-col picker-col">
              <div className="picker-box">
                <div className="row between">
                  <span className="field-label">
                    Hộ được giao cho nhân viên * ({form.elderlyIds.length}/{selectedStaffElders.length})
                  </span>
                  <div className="row tight">
                    <button
                      type="button"
                      className="link"
                      disabled={selectedStaffElders.length === 0}
                      onClick={autoPickAvailableElders}
                    >
                      Chọn tất cả hộ được giao
                    </button>
                    <span className="muted">·</span>
                    <button
                      type="button"
                      className="link"
                      onClick={() => setForm((p) => ({ ...p, elderlyIds: [] }))}
                    >
                      Bỏ chọn
                    </button>
                  </div>
                </div>

                <div className="capacity-track" aria-label="Tỷ lệ tải giám sát của Staff">
                  <div
                    className={`capacity-fill ${capacityTone}`}
                    style={{ width: `${capacityRatio}%` }}
                  />
                </div>

                <label className="picker-search">
                  <Icon name="search" size={16} />
                  <input
                    value={elderQuery}
                    onChange={(e) => setElderQuery(e.target.value)}
                    placeholder="Tìm tên, địa chỉ, SĐT..."
                  />
                </label>

                <Tabs
                  value={elderPickerTab}
                  onChange={setElderPickerTab}
                  items={[
                    ['all', `Hộ được giao (${selectedStaffElders.length})`],
                    ['available', `Chưa có ca (${availableEldersCount})`],
                    ['selected', `Đã chọn (${form.elderlyIds.length})`],
                  ]}
                />

                {form.elderlyIds.length > 0 && (
                  <div className="selected-bar">
                    <small className="field-label">Đã chọn ({form.elderlyIds.length}):</small>
                    {form.elderlyIds.map((eid) => {
                      const el = families.find((f) => f.id === eid);
                      return (
                        <button
                          type="button"
                          key={eid}
                          className="sel-chip"
                          title="Bấm để bỏ chọn"
                          onClick={() => toggleElderly(eid)}
                        >
                          {el ? el.name.split('(')[0].trim() : eid}
                          <Icon name="close" size={13} />
                        </button>
                      );
                    })}
                  </div>
                )}

                <div className="elder-card-grid">
                  {selectedStaffElders.length === 0 ? (
                    <div className="alert-banner warn" style={{ gridColumn: '1 / -1', flexDirection: 'column', alignItems: 'flex-start', gap: 10 }}>
                      <div className="row tight">
                        <Icon name="warning" size={18} />
                        <b>Nhân viên {selectedStaff?.fullName || ''} chưa có hộ được giao nào (Bước 1).</b>
                      </div>
                      <small>Vui lòng giao hộ cần giám sát cho nhân viên này trước khi lên lịch trực ca.</small>
                      {selectedStaff && (
                        <Link to={`/manager/staffs/${selectedStaff.id}`} className="btn primary" onClick={closeDrawer}>
                          <Icon name="family_restroom" size={16} />
                          Giao hộ cho nhân viên này ngay
                        </Link>
                      )}
                    </div>
                  ) : pickerElders.length === 0 ? (
                    <small style={{ padding: '12px 4px', textAlign: 'center' }}>
                      Không có người cao tuổi phù hợp bộ lọc.
                    </small>
                  ) : (
                    pickerElders.map((f) => {
                      const checked = form.elderlyIds.includes(f.id);
                      const otherStaffs = sharedElderMap.get(f.id) || [];
                      return (
                        <label
                          key={f.id}
                          className={`elder-pick ${checked ? 'picked' : ''}`}
                        >
                          <input
                            type="checkbox"
                            checked={checked}
                            onChange={() => toggleElderly(f.id)}
                          />
                          <Avatar src={f.avatar} letter={f.letter} tone={f.tone} size={38} />
                          <div className="elder-info">
                            <div className="elder-card-top">
                              <b className="elder-name">
                                {f.name}
                                {f.age ? <span className="elder-age"> · {f.age}t</span> : null}
                              </b>
                              <Badge tone={f.watchOnline ? 'green' : 'orange'}>
                                {f.watchOnline ? 'Trực tuyến' : 'Ngoại tuyến'}
                              </Badge>
                            </div>
                            <div className="elder-meta-line" title={f.address}>
                              <Icon name="location_on" size={14} />
                              <span>{f.address}</span>
                            </div>
                            <div className="elder-meta-row">
                              <span className="elder-meta-item">
                                <Icon name="watch" size={14} />
                                {f.watchSerial || 'Đồng hồ AI'}
                              </span>
                              <span className="elder-meta-item">
                                <Icon name="call" size={14} />
                                {f.phone}
                              </span>
                            </div>
                            {(otherStaffs.length > 0 || checked) && (
                              <span className="elder-tags">
                                {otherStaffs.length > 0 && (
                                  <Badge tone="blue" title={otherStaffs.join(', ')}>
                                    {otherStaffs.length} nhân viên đang trực
                                  </Badge>
                                )}
                                {checked && <Badge tone="teal">Đã chọn</Badge>}
                              </span>
                            )}
                          </div>
                        </label>
                      );
                    })
                  )}
                </div>
              </div>
              </div>
            </form>

            <div className="drawer-foot">
              <Button variant="outline" className="lg" onClick={closeDrawer}>Hủy</Button>
              <Button
                type="submit"
                form="shift-drawer-form"
                variant="primary"
                icon={editingId ? 'save' : 'add_circle'}
                className="lg"
                disabled={selectedStaffElders.length === 0}
              >
                {editingId ? 'Cập nhật ca trực' : 'Lưu ca trực mới'}
              </Button>
            </div>
          </aside>
        </div>
      )}

      {autoOpen && (
        <div className="overlay" onClick={() => !autoBusy && setAutoOpen(false)}>
          <div
            className="modal"
            role="dialog"
            aria-modal="true"
            style={{ maxWidth: 780, width: '94vw', maxHeight: '88vh', overflowY: 'auto' }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="row between" style={{ marginBottom: 12 }}>
              <div>
                <h3 style={{ margin: 0 }}>Xác nhận lịch trực tự động</h3>
                <small className="muted">
                  Chọn <b>Hôm nay</b> hoặc <b>Ngày mai</b> — tối đa 2 Staff/hộ/ngày, tự xoay 3 ca Sáng · Chiều · Đêm.
                </small>
              </div>
              <Button variant="ghost" icon="close" disabled={autoBusy} onClick={() => setAutoOpen(false)}>
                Đóng
              </Button>
            </div>

            <div className="row wrap" style={{ gap: 8, marginBottom: 14 }}>
              <Button
                variant={autoDate === TODAY ? 'primary' : 'outline'}
                icon="today"
                disabled={autoBusy}
                onClick={() => loadAutoPreviewForDate(TODAY)}
              >
                Hôm nay ({formatDateVi(TODAY)})
              </Button>
              <Button
                variant={autoDate === tomorrow ? 'primary' : 'outline'}
                icon="event"
                disabled={autoBusy}
                onClick={() => loadAutoPreviewForDate(tomorrow)}
              >
                Ngày mai ({formatDateVi(tomorrow)})
              </Button>
            </div>

            {autoError && (
              <div className="alert-box danger" style={{ marginBottom: 12 }}>
                {autoError}
              </div>
            )}

            {autoBusy && !autoPreview && (
              <div className="info-box" style={{ marginBottom: 12 }}>
                Đang tính toán danh sách Staff trực ca cho {autoDate === TODAY ? 'hôm nay' : 'ngày mai'}...
              </div>
            )}

            {autoPreview && (
              <div className="stack" style={{ gap: 12 }}>
                <div className="row wrap" style={{ gap: 8 }}>
                  <Badge tone="blue">Tạo mới: {autoPreview.createdCount} ca</Badge>
                  {autoPreview.updatedCount > 0 && (
                    <Badge tone="teal">Cập nhật: {autoPreview.updatedCount} ca</Badge>
                  )}
                  <Badge tone={autoPreview.gaps.length === 0 ? 'green' : 'red'}>
                    {autoPreview.gaps.length === 0
                      ? 'Đủ 3 ca · Tối đa 2 Staff/hộ'
                      : `Thiếu ${autoPreview.gaps.length} ca`}
                  </Badge>
                </div>

                {autoPreview.gaps.length > 0 && (
                  <div className="card" style={{ padding: 10, borderColor: 'var(--danger)' }}>
                    <b className="danger-text">Cảnh báo thiếu nhân sự ({autoPreview.gaps.length})</b>
                    <ul style={{ margin: '6px 0 0 18px', fontSize: 13 }}>
                      {autoPreview.gaps.slice(0, 6).map((g, i) => (
                        <li key={`${g.shiftDate}-${g.workShift}-${g.elderId}-${i}`}>
                          <b>{g.elderName}</b> ({SHIFT_TYPES[g.workShift]?.label || g.workShift}): {g.reason}
                        </li>
                      ))}
                    </ul>
                  </div>
                )}

                <div>
                  <b style={{ display: 'block', marginBottom: 6 }}>
                    Những Staff sẽ trực ca ngày {formatDateVi(autoDate)}
                  </b>
                  {autoPreview.plannedShifts.length === 0 ? (
                    <div
                      className="info-box"
                      style={{
                        background: '#ecfdf5',
                        borderColor: '#10b981',
                        color: '#065f46',
                        fontWeight: 600,
                      }}
                    >
                      Đã giao trực hết tất cả các hộ cho ngày {formatDateVi(autoDate)} rồi (đủ 3 ca Sáng · Chiều · Đêm).
                    </div>
                  ) : (
                    <div style={{ maxHeight: 200, overflowY: 'auto' }}>
                      <table className="tbl">
                        <thead>
                          <tr>
                            <th>Ca trực</th>
                            <th>Nhân viên trực</th>
                            <th>Hộ phụ trách</th>
                          </tr>
                        </thead>
                        <tbody>
                          {autoPreview.plannedShifts.map((sh, idx) => (
                            <tr key={`${sh.staffId}-${sh.workShift}-${idx}`}>
                              <td>
                                <Badge tone={SHIFT_TYPES[sh.workShift]?.tone || 'blue'}>
                                  {SHIFT_TYPES[sh.workShift]?.label || sh.workShift} ({String(sh.shiftStart).slice(0, 5)}–{String(sh.shiftEnd).slice(0, 5)})
                                </Badge>
                              </td>
                              <td>
                                <b>{sh.staffName}</b> {sh.staffCode ? `(${sh.staffCode})` : ''}
                              </td>
                              <td style={{ fontSize: 13 }}>
                                {(sh.elderNames || []).join(', ')}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>

                <div>
                  <b style={{ display: 'block', marginBottom: 6 }}>
                    Phân bổ theo từng hộ (Tối đa 2 Staff/ngày)
                  </b>
                  <div style={{ maxHeight: 200, overflowY: 'auto' }}>
                    <table className="tbl">
                      <thead>
                        <tr>
                          <th>Hộ người cao tuổi</th>
                          <th>Ca sáng</th>
                          <th>Ca chiều</th>
                          <th>Ca đêm</th>
                          <th>Staff/ngày</th>
                        </tr>
                      </thead>
                      <tbody>
                        {autoPreview.elderCoverage.map((row) => (
                          <tr key={`${row.shiftDate}-${row.elderId}`}>
                            <td><b>{row.elderName}</b></td>
                            <td>{(row.morningStaffNames || []).join(', ') || '—'}</td>
                            <td>{(row.afternoonStaffNames || []).join(', ') || '—'}</td>
                            <td>{(row.nightStaffNames || []).join(', ') || '—'}</td>
                            <td>
                              <Badge tone={row.fullyCovered ? 'green' : 'orange'}>
                                {row.distinctStaffInDay} / {autoPreview.maxStaffPerElderPerDay || 2} Staff
                              </Badge>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              </div>
            )}

            <div className="row right wrap" style={{ gap: 8, marginTop: 16 }}>
              <Button variant="outline" disabled={autoBusy} onClick={() => setAutoOpen(false)}>
                Hủy
              </Button>
              <Button
                variant="primary"
                icon="check_circle"
                disabled={autoBusy || !autoPreview || (autoPreview.createdCount === 0 && autoPreview.updatedCount === 0)}
                onClick={runAutoApply}
              >
                {autoBusy
                  ? 'Đang lưu...'
                  : `Xác nhận xếp lịch (${autoDate === TODAY ? 'Hôm nay' : 'Ngày mai'})`}
              </Button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
