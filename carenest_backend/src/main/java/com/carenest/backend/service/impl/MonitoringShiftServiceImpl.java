package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AutoScheduleRequest;
import com.carenest.backend.dto.request.ShiftRequest;
import com.carenest.backend.dto.response.AssignedElderResponse;
import com.carenest.backend.dto.response.AutoScheduleResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ShiftResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.MonitoringShiftElder;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.StaffElderAssignment;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.StaffElderAssignmentRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.MonitoringShiftService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MonitoringShiftServiceImpl implements MonitoringShiftService {
    private static final List<ShiftStatus> OPEN_SHIFT_STATUSES =
            List.of(ShiftStatus.ACTIVE, ShiftStatus.SCHEDULED);

    private final MonitoringShiftRepository shifts;
    private final StaffRepository staffs;
    private final ElderRepository elders;

    @Autowired(required = false)
    private StaffElderAssignmentRepository staffElderAssignments;

    @Autowired(required = false)
    private ShiftAutoScheduler autoScheduler;

    /**
     * Lấy danh sách kế hoạch ca trực có phân trang, hỗ trợ lọc theo ngày, loại ca (Sáng/Chiều/Đêm) hoặc nhân viên.
     */
    @Override
    public PageResponse<ShiftResponse> list(
            LocalDate date, WorkShift workShift, String staffId, int page, int size) {
        var pageRequest = ApiPage.of(page, size);
        Page<MonitoringShift> result;
        if (date != null && workShift != null) {
            result = shifts.findByShiftDateAndWorkShift(date, workShift, pageRequest);
        } else if (date != null) {
            result = shifts.findByShiftDate(date, pageRequest);
        } else if (staffId != null) {
            result = shifts.findByStaff_Id(staffId, pageRequest);
        } else {
            result = shifts.findAll(pageRequest);
        }
        return PageResponse.from(result.map(this::toResponse));
    }

    /**
     * Tạo ca trực mới sau khi kiểm tra nhân viên còn hoạt động, hạn mức hộ tối đa và không trùng khung giờ của chính nhân viên đó
     * (cho phép nhiều nhân viên cùng giám sát 1 người cao tuổi); nếu ca ACTIVE sẽ đồng bộ người trực vào bảng elders.
     */
    /** Tạo ca trực mới (Sáng/Chiều/Đêm), kiểm tra chồng lấn giờ của Staff và gán danh sách Người cao tuổi. */
    @Override
    @Transactional
    public ShiftResponse create(ShiftRequest request) {
        if (request.shiftDate().isBefore(LocalDate.now())) {
            throw new BadRequestException("Cannot create a shift for a past date");
        }
        Staff staff = validateActiveStaff(request.staffId());
        List<Elder> targetElders = resolveElders(request.elderIds());
        validateAssignedEldersForStaff(staff, targetElders);
        validateStaffCapacity(staff, targetElders);
        validateTimingAndConflicts(request, null);

        MonitoringShift shift = new MonitoringShift();
        applyRequest(shift, staff, targetElders, request);
        MonitoringShift saved = shifts.save(shift);
        return toResponse(saved);
    }

    /**
     * Cập nhật ca trực hiện có (giờ trực, nhân viên, danh sách người cao tuổi) kèm kiểm tra chống trùng lịch.
     */
    /** Cập nhật ca trực và đồng bộ lại danh sách hộ gia đình được phân công. */
    @Override
    @Transactional
    public ShiftResponse update(String id, ShiftRequest request) {
        MonitoringShift shift = shifts.findById(id).orElseThrow(ResourceNotFoundException::new);
        LocalDate today = LocalDate.now();
        if (shift.getShiftDate().isBefore(today)) {
            throw new ConflictException("Cannot edit a historical shift from a past date");
        }
        if (request.shiftDate().isBefore(today)) {
            throw new BadRequestException("Cannot move a shift to a past date");
        }
        Staff staff = validateActiveStaff(request.staffId());
        List<Elder> targetElders = resolveElders(request.elderIds());
        validateAssignedEldersForStaff(staff, targetElders);
        validateStaffCapacity(staff, targetElders);
        validateTimingAndConflicts(request, id);

        shift.getShiftElders().clear();
        applyRequest(shift, staff, targetElders, request);
        MonitoringShift saved = shifts.save(shift);
        return toResponse(saved);
    }

    /**
     * Xóa ca trực theo mã UUID (tự động xóa các bản ghi liên kết người cao tuổi trong monitoring_shift_elders).
     */
    /** Xóa ca trực theo ID (tự động xóa liên kết hộ trong monitoring_shift_elders). */
    @Override
    @Transactional
    public void delete(String id) {
        MonitoringShift shift = shifts.findById(id).orElseThrow(ResourceNotFoundException::new);
        shifts.delete(shift);
    }

    /**
     * Lấy danh sách người cao tuổi được phân công cho nhân viên đang đăng nhập từ các ca ACTIVE và SCHEDULED.
     */
    /** Lấy danh sách hộ người cao tuổi thuộc ca trực hiện tại của Staff đang đăng nhập. */
    @Override
    public List<AssignedElderResponse> listMyAssignedElders(CustomUserDetails actor) {
        List<MonitoringShift> myShifts = shifts.findByStaff_IdAndShiftStatusIn(actor.id(), OPEN_SHIFT_STATUSES)
                .stream()
                .sorted((a, b) -> {
                    int statusCmp = Integer.compare(
                            a.getShiftStatus() == ShiftStatus.ACTIVE ? 0 : 1,
                            b.getShiftStatus() == ShiftStatus.ACTIVE ? 0 : 1);
                    if (statusCmp != 0) {
                        return statusCmp;
                    }
                    if (a.getShiftDate() != null && b.getShiftDate() != null) {
                        int dateCmp = b.getShiftDate().compareTo(a.getShiftDate());
                        if (dateCmp != 0) {
                            return dateCmp;
                        }
                    }
                    return a.getShiftStart() != null && b.getShiftStart() != null
                            ? a.getShiftStart().compareTo(b.getShiftStart())
                            : 0;
                })
                .toList();
        Map<String, AssignedElderResponse> unique = new LinkedHashMap<>();
        for (MonitoringShift sh : myShifts) {
            List<Elder> shiftElderEntities = resolveEldersForShift(sh);
            for (Elder elder : shiftElderEntities) {
                unique.putIfAbsent(elder.getId(), new AssignedElderResponse(
                        elder.getId(),
                        elder.getFullName(),
                        elder.getHomeAddress(),
                        elder.getLocalEmergencyPhone(),
                        elder.getMedicalHistoryNotes(),
                        elder.getProfileStatus(),
                        sh.getId(),
                        sh.getShiftDate(),
                        sh.getWorkShift(),
                        sh.getShiftStart(),
                        sh.getShiftEnd(),
                        sh.getShiftStatus()));
            }
        }
        if (staffElderAssignments != null) {
            for (StaffElderAssignment assignment : staffElderAssignments.findByStaffIdWithElder(actor.id())) {
                Elder elder = assignment.getElder();
                unique.putIfAbsent(elder.getId(), new AssignedElderResponse(
                        elder.getId(),
                        elder.getFullName(),
                        elder.getHomeAddress(),
                        elder.getLocalEmergencyPhone(),
                        elder.getMedicalHistoryNotes(),
                        elder.getProfileStatus(),
                        null,
                        null,
                        null,
                        null,
                        null,
                        null));
            }
        }
        return List.copyOf(unique.values());
    }

    /**
     * Tự động tìm nhân viên chịu trách nhiệm giám sát một người cao tuổi khi phát sinh cảnh báo SOS/AI:
     * ưu tiên ca ACTIVE → ca SCHEDULED → nhân viên gán trực tiếp trên hồ sơ → bất kỳ nhân viên ONLINE nào.
     */
    @Override
    public Optional<Staff> findResponsibleStaffForElder(String elderId) {
        List<MonitoringShift> covering = shifts.findCoveringElder(elderId, OPEN_SHIFT_STATUSES);
        if (!covering.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            Optional<Staff> activeNow = covering.stream()
                    .filter(sh -> StaffAttendanceServiceImpl.isWithinShiftWindow(sh, now))
                    .map(MonitoringShift::getStaff)
                    .findFirst();
            if (activeNow.isPresent()) {
                return activeNow;
            }
            return Optional.of(covering.getFirst().getStaff());
        }
        Optional<Staff> directStaff = elders.findById(elderId)
                .map(Elder::getAssignedStaff)
                .filter(s -> s.getAccountStatus() == AccountStatus.ACTIVE);
        if (directStaff.isPresent()) {
            return directStaff;
        }
        return staffs.findByIsOnlineOnDutyTrueAndAccountStatus(AccountStatus.ACTIVE).stream().findFirst();
    }

    @Override
    public AutoScheduleResponse previewAutoSchedule(AutoScheduleRequest request) {
        return runAutoSchedule(request, false);
    }

    @Override
    @Transactional
    public AutoScheduleResponse applyAutoSchedule(AutoScheduleRequest request) {
        return runAutoSchedule(request, true);
    }

    private AutoScheduleResponse runAutoSchedule(AutoScheduleRequest request, boolean apply) {
        if (request == null || request.startDate() == null) {
            throw new BadRequestException("Vui lòng chọn ngày bắt đầu xếp lịch.");
        }
        LocalDate today = LocalDate.now();
        LocalDate tomorrow = today.plusDays(1);
        LocalDate startDate = request.startDate();
        LocalDate endDate = request.resolvedEndDate();
        if (startDate.isBefore(today) || endDate.isAfter(tomorrow)) {
            throw new BadRequestException("Chỉ hỗ trợ tự động xếp lịch trực cho hôm nay và ngày mai.");
        }
        if (endDate.isBefore(startDate)) {
            throw new BadRequestException("Ngày kết thúc không được nhỏ hơn ngày bắt đầu.");
        }

        List<Staff> allStaffs = staffs.findAll();
        List<Elder> allElders = elders.findAll();
        Map<String, Set<String>> assignedByStaff = new LinkedHashMap<>();
        for (Staff s : allStaffs) {
            List<String> ids = staffElderAssignments != null
                    ? staffElderAssignments.extractElderIds(s)
                    : List.of();
            assignedByStaff.put(s.getId(), new LinkedHashSet<>(ids));
        }

        List<MonitoringShift> existingShifts = new ArrayList<>();
        for (LocalDate d = startDate.minusDays(1); !d.isAfter(endDate.plusDays(1)); d = d.plusDays(1)) {
            existingShifts.addAll(shifts.findByShiftDateAndShiftStatusNot(d, ShiftStatus.CANCELLED));
        }
        Map<String, List<String>> existingElderMap = new LinkedHashMap<>();
        for (MonitoringShift sh : existingShifts) {
            existingElderMap.put(sh.getId(), extractElderIds(sh));
        }

        ShiftAutoScheduler scheduler = autoScheduler != null ? autoScheduler : new ShiftAutoScheduler();
        ShiftAutoScheduler.PlanResult plan = scheduler.buildPlan(
                request, allStaffs, allElders, assignedByStaff, existingShifts, existingElderMap);

        int newAssignCount = plan.newAssignmentsByStaffId().values().stream()
                .mapToInt(Set::size)
                .sum();

        if (apply) {
            // 1. Bổ sung liên kết hộ–Staff vào staffs.assigned_elder_ids_json nếu có
            if (staffElderAssignments != null && !plan.newAssignmentsByStaffId().isEmpty()) {
                Map<String, Staff> staffMap = new LinkedHashMap<>();
                for (Staff s : allStaffs) staffMap.put(s.getId(), s);
                Map<String, Elder> elderMap = new LinkedHashMap<>();
                for (Elder e : allElders) elderMap.put(e.getId(), e);
                for (var entry : plan.newAssignmentsByStaffId().entrySet()) {
                    Staff st = staffMap.get(entry.getKey());
                    if (st == null) continue;
                    for (String eid : entry.getValue()) {
                        Elder el = elderMap.get(eid);
                        if (el == null) continue;
                        StaffElderAssignment link = new StaffElderAssignment();
                        link.setStaff(st);
                        link.setElder(el);
                        staffElderAssignments.save(link);
                    }
                }
            }

            // 2. Xóa các ca SCHEDULED cũ nếu chọn ghi đè
            if (!plan.shiftIdsToDelete().isEmpty()) {
                shifts.deleteAllById(plan.shiftIdsToDelete());
                shifts.flush();
            }

            // 3. Lưu các ca mới / cập nhật qua đúng pipeline validation của create/update
            for (AutoScheduleResponse.PlannedShiftItem item : plan.plannedShifts()) {
                ShiftRequest req = new ShiftRequest(
                        item.staffId(),
                        item.shiftDate(),
                        item.workShift(),
                        item.shiftStart(),
                        item.shiftEnd(),
                        item.elderIds(),
                        ShiftStatus.SCHEDULED,
                        "Tự động xếp lịch theo thuật toán");
                if ("UPDATE".equals(item.action()) && item.existingShiftId() != null) {
                    update(item.existingShiftId(), req);
                } else {
                    create(req);
                }
            }
        }

        return new AutoScheduleResponse(
                startDate,
                endDate,
                apply,
                ShiftAutoScheduler.MAX_STAFF_PER_ELDER_PER_DAY,
                plan.createdCount(),
                plan.updatedCount(),
                plan.shiftIdsToDelete().size(),
                newAssignCount,
                plan.plannedShifts(),
                plan.elderCoverage(),
                plan.staffWorkloads(),
                plan.gaps());
    }

    private Staff validateActiveStaff(String staffId) {
        Staff staff = staffs.findById(staffId).orElseThrow(ResourceNotFoundException::new);
        if (staff.getAccountStatus() == AccountStatus.LOCKED) {
            throw new ConflictException("Cannot assign shifts to locked staff account: " + staff.getFullName());
        }
        return staff;
    }

    /**
     * Đảm bảo đúng luồng nghiệp vụ Bước 1 (Phân công hộ cho Staff) -> Bước 2 (Lên lịch trực ca):
     * mọi hộ đưa vào ca trực phải đã được phân công cho nhân viên đó trước.
     */
    private void validateAssignedEldersForStaff(Staff staff, List<Elder> targetElders) {
        if (staffElderAssignments == null) {
            return;
        }
        Set<String> assignedIds = new LinkedHashSet<>(staffElderAssignments.findElderIdsByStaffId(staff.getId()));
        if (assignedIds.isEmpty()) {
            throw new BadRequestException("Nhân viên " + staff.getFullName()
                    + " chưa được phân công hộ giám sát nào. Vui lòng phân công hộ ở mục Quản lý Staff trước khi xếp ca trực.");
        }
        List<String> unassignedNames = targetElders.stream()
                .filter(e -> !assignedIds.contains(e.getId()))
                .map(Elder::getFullName)
                .toList();
        if (!unassignedNames.isEmpty()) {
            throw new ConflictException("Hộ chưa được phân công cho " + staff.getFullName()
                    + ": " + String.join(", ", unassignedNames)
                    + ". Vui lòng phân công hộ cho nhân viên trước khi xếp ca.");
        }
    }

    /** Kiểm tra ngưỡng tải giám sát đồng thời (maxConcurrentElders) để tránh quá tải ca trực. */
    private void validateStaffCapacity(Staff staff, List<Elder> targetElders) {
        Integer limit = staff.getMaxConcurrentElders();
        if (limit != null && targetElders.size() > limit) {
            throw new ConflictException("Staff " + staff.getFullName() + " exceeds max concurrent elders limit ("
                    + limit + ", requested " + targetElders.size() + ")");
        }
    }

    private List<Elder> resolveElders(List<String> elderIds) {
        Set<String> uniqueIds = new LinkedHashSet<>(elderIds);
        return uniqueIds.stream()
                .map(eid -> elders.findById(eid).orElseThrow(ResourceNotFoundException::new))
                .toList();
    }

    /**
     * Kiểm tra tính hợp lệ của khung giờ và chặn trùng khung giờ của cùng 1 nhân viên trong ngày
     * (cho phép nhiều nhân viên khác nhau cùng giám sát 1 người cao tuổi trong cùng khung giờ).
     */
    private void validateTimingAndConflicts(ShiftRequest request, String editingId) {
        if (request.shiftStart().equals(request.shiftEnd())) {
            throw new BadRequestException("Shift start and end times cannot be identical");
        }

        LocalDateTime reqStart = request.shiftDate().atTime(request.shiftStart());
        LocalDateTime reqEnd = request.shiftDate().atTime(request.shiftEnd());
        if (!request.shiftEnd().isAfter(request.shiftStart())) {
            reqEnd = reqEnd.plusDays(1);
        }

        List<MonitoringShift> candidateShifts = new ArrayList<>();
        for (LocalDate d : List.of(
                request.shiftDate().minusDays(1),
                request.shiftDate(),
                request.shiftDate().plusDays(1))) {
            candidateShifts.addAll(shifts.findByShiftDateAndShiftStatusNot(d, ShiftStatus.CANCELLED));
        }

        for (MonitoringShift existing : candidateShifts) {
            if (editingId != null && editingId.equals(existing.getId())) {
                continue;
            }
            if (!existing.getStaff().getId().equals(request.staffId())) {
                continue;
            }
            LocalDateTime exStart = existing.getShiftDate().atTime(existing.getShiftStart());
            LocalDateTime exEnd = existing.getShiftDate().atTime(existing.getShiftEnd());
            if (!existing.getShiftEnd().isAfter(existing.getShiftStart())) {
                exEnd = exEnd.plusDays(1);
            }
            if (reqStart.isBefore(exEnd) && exStart.isBefore(reqEnd)) {
                throw new ConflictException(
                        "Staff schedule overlap: " + existing.getStaff().getFullName()
                                + " already has a shift " + existing.getShiftStart() + "-" + existing.getShiftEnd()
                                + " on " + existing.getShiftDate());
            }
        }
    }

    /**
     * Kiểm tra hai khoảng thời gian [startA, endA] và [startB, endB] có giao nhau hay không
     * (tự động cộng 1440 phút cho ca đêm vắt qua nửa đêm như 23:00–07:00).
     */
    static boolean intervalsOverlap(LocalTime startA, LocalTime endA, LocalTime startB, LocalTime endB) {
        int a0 = startA.getHour() * 60 + startA.getMinute();
        int a1 = endA.getHour() * 60 + endA.getMinute();
        if (a1 <= a0) {
            a1 += 1440;
        }
        int b0 = startB.getHour() * 60 + startB.getMinute();
        int b1 = endB.getHour() * 60 + endB.getMinute();
        if (b1 <= b0) {
            b1 += 1440;
        }
        return a0 < b1 && b0 < a1;
    }

    private void applyRequest(
            MonitoringShift shift, Staff staff, List<Elder> targetElders, ShiftRequest request) {
        shift.setStaff(staff);
        shift.setShiftDate(request.shiftDate());
        shift.setWorkShift(request.workShift());
        shift.setShiftStart(request.shiftStart());
        shift.setShiftEnd(request.shiftEnd());
        shift.setShiftStatus(request.shiftStatus() == null ? ShiftStatus.SCHEDULED : request.shiftStatus());
        shift.setNote(request.note() == null ? null : request.note().trim());

        List<String> elderIds = new java.util.ArrayList<>();
        for (Elder elder : targetElders) {
            elderIds.add(elder.getId());
            MonitoringShiftElder link = new MonitoringShiftElder();
            link.setShift(shift);
            link.setElder(elder);
            shift.getShiftElders().add(link);
        }
        try {
            shift.setElderIdsJson(new ObjectMapper().writeValueAsString(elderIds));
        } catch (Exception ex) {
            shift.setElderIdsJson("[]");
        }
    }

    private List<String> extractElderIds(MonitoringShift entity) {
        if (entity.getElderIdsJson() != null && !entity.getElderIdsJson().isBlank()) {
            try {
                List<String> parsed = new ObjectMapper().readValue(
                        entity.getElderIdsJson(), new TypeReference<List<String>>() {});
                if (parsed != null) {
                    return parsed;
                }
            } catch (Exception ignored) {
                // fallback below
            }
        }
        return entity.getShiftElders().stream()
                .map(se -> se.getElder().getId())
                .toList();
    }

    private List<Elder> resolveEldersForShift(MonitoringShift sh) {
        if (sh.getShiftElders() != null && !sh.getShiftElders().isEmpty()) {
            return sh.getShiftElders().stream().map(MonitoringShiftElder::getElder).toList();
        }
        List<String> ids = extractElderIds(sh);
        return ids.isEmpty() ? List.of() : elders.findAllById(ids);
    }

    private ShiftResponse toResponse(MonitoringShift entity) {
        List<String> elderIds = extractElderIds(entity);
        return new ShiftResponse(
                entity.getId(),
                entity.getStaff().getId(),
                entity.getStaff().getFullName(),
                entity.getShiftDate(),
                entity.getWorkShift(),
                entity.getShiftStart(),
                entity.getShiftEnd(),
                entity.getShiftStatus(),
                entity.getNote(),
                elderIds,
                entity.getCheckInAt(),
                entity.getCheckOutAt());
    }
}
