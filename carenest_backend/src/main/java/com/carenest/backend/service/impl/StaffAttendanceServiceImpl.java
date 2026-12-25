package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.StaffAttendanceActionRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffAttendanceResponse;
import com.carenest.backend.dto.response.StaffMyAttendanceResponse;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.StaffAttendanceLog;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AttendanceStatus;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.StaffAttendanceLogRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.StaffAttendanceService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffAttendanceServiceImpl implements StaffAttendanceService {
    private static final List<ShiftStatus> OPEN_SHIFT_STATUSES =
            List.of(ShiftStatus.ACTIVE, ShiftStatus.SCHEDULED);

    private final StaffAttendanceLogRepository logs;
    private final StaffRepository staffs;
    private final MonitoringShiftRepository shifts;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public StaffAttendanceResponse recordLoginCheckIn(String staffId) {
        if (staffId == null || staffId.isBlank()) {
            return null;
        }
        Staff staff = staffs.findById(staffId).orElse(null);
        if (staff == null || staff.getAccountStatus() == AccountStatus.LOCKED) {
            return null;
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();

        // Chỉ tính Check-in khi Staff đang trong khung giờ ca trực được Manager giao
        MonitoringShift currentShift = findActiveShiftInWindow(staffId, now).orElse(null);
        Optional<StaffAttendanceLog> existingOpen =
                logs.findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(staffId, AttendanceStatus.CHECKED_IN);
        // Nếu có phiên Check-in cũ của ca đã kết thúc mà chưa bấm Check-out -> đánh dấu Quên Check-out
        if (existingOpen.isPresent()) {
            StaffAttendanceLog stale = existingOpen.get();
            boolean sameActiveShift = currentShift != null
                    && stale.getShift() != null
                    && currentShift.getId().equals(stale.getShift().getId());
            if (!sameActiveShift && (stale.getShift() == null || isShiftEnded(stale.getShift(), now))) {
                markForgotCheckOut(stale);
                logs.save(stale);
            }
        }

        if (currentShift == null) {
            if (Boolean.TRUE.equals(staff.getIsOnlineOnDuty())) {
                staff.setIsOnlineOnDuty(false);
                staffs.save(staff);
            }
            return null;
        }

        // Check-in chỉ tính lần đăng nhập đầu tiên của ca; thoát ra đăng nhập lại vẫn giữ nguyên mốc ban đầu
        Optional<StaffAttendanceLog> existingForShift =
                logs.findFirstByStaff_IdAndShift_IdOrderByCheckInAtAsc(staffId, currentShift.getId());
        if (existingForShift.isPresent()) {
            StaffAttendanceLog existing = existingForShift.get();
            if (existing.getAttendanceStatus() == AttendanceStatus.CHECKED_IN) {
                if (!Boolean.TRUE.equals(staff.getIsOnlineOnDuty())) {
                    staff.setIsOnlineOnDuty(true);
                    staffs.save(staff);
                }
            }
            return toResponse(existing);
        }

        return createCheckInEntry(staff, currentShift, "LOGIN", null, now);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public StaffAttendanceResponse recordLogoutCheckOut(String staffId) {
        if (staffId == null || staffId.isBlank()) {
            return null;
        }
        // Thoát tài khoản KHÔNG tính là Check-out; Staff phải bấm nút Check-out kết ca mới chốt giờ ra
        Staff staff = staffs.findById(staffId).orElse(null);
        if (staff != null && Boolean.TRUE.equals(staff.getIsOnlineOnDuty())) {
            staff.setIsOnlineOnDuty(false);
            staffs.save(staff);
        }
        return null;
    }

    @Override
    @Transactional
    public StaffAttendanceResponse manualCheckIn(CustomUserDetails actor, StaffAttendanceActionRequest request) {
        if (actor == null || actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        if (staff.getAccountStatus() == AccountStatus.LOCKED) {
            throw new ForbiddenException();
        }

        LocalDateTime now = LocalDateTime.now();
        Optional<StaffAttendanceLog> existingOpen =
                logs.findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(actor.id(), AttendanceStatus.CHECKED_IN);
        if (existingOpen.isPresent()) {
            throw new ConflictException("Bạn đã Check-in vào ca trực hiện tại.");
        }

        MonitoringShift explicitShift = null;
        if (request != null && request.shiftId() != null && !request.shiftId().isBlank()) {
            explicitShift = shifts.findById(request.shiftId().trim()).orElseThrow(ResourceNotFoundException::new);
            if (!explicitShift.getStaff().getId().equals(actor.id())) {
                throw new ForbiddenException();
            }
            if (!isWithinShiftWindow(explicitShift, now)) {
                throw new ForbiddenException("Ca trực này không nằm trong khung giờ làm việc hiện tại.");
            }
        } else {
            explicitShift = findActiveShiftInWindow(actor.id(), now)
                    .orElseThrow(() -> new ForbiddenException(
                            "Bạn không được giao ca trực trong khung giờ hiện tại nên chỉ được phép xem."));
        }
        String note = request == null ? null : trimOrNull(request.note());
        return createCheckInEntry(staff, explicitShift, "MANUAL", note, now);
    }

    @Override
    @Transactional
    public StaffAttendanceResponse manualCheckOut(CustomUserDetails actor, StaffAttendanceActionRequest request) {
        if (actor == null || actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        StaffAttendanceLog open = logs
                .findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(actor.id(), AttendanceStatus.CHECKED_IN)
                .orElseThrow(() -> new ConflictException("Hiện chưa có phiên Check-in nào đang mở để Check-out."));
        if (open.getShift() == null) {
            throw new ForbiddenException("Không thể Check-out vì bạn không được giao ca trực trong khung giờ hiện tại.");
        }

        String note = request == null ? null : trimOrNull(request.note());
        StaffAttendanceResponse response = closeEntry(open, "MANUAL", note, LocalDateTime.now());
        if (Boolean.TRUE.equals(staff.getIsOnlineOnDuty())) {
            staff.setIsOnlineOnDuty(false);
            staffs.save(staff);
        }
        return response;
    }

    @Override
    public StaffMyAttendanceResponse getMyCurrent(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.STAFF) {
            throw new ForbiddenException();
        }
        Staff staff = staffs.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        MonitoringShift currentShift = findActiveShiftInWindow(actor.id(), LocalDateTime.now()).orElse(null);
        StaffAttendanceResponse active = currentShift == null
                ? null
                : logs.findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(actor.id(), AttendanceStatus.CHECKED_IN)
                        .filter(log -> log.getShift() != null && currentShift.getId().equals(log.getShift().getId()))
                        .map(this::toResponse)
                        .orElse(null);
        List<StaffAttendanceResponse> todayLogs = logs
                .findByStaff_IdAndWorkDateOrderByCheckInAtDesc(actor.id(), LocalDate.now())
                .stream()
                .map(this::toResponse)
                .toList();
        List<String> elderIds = currentShift == null ? Collections.emptyList() : extractShiftElderIds(currentShift);
        return new StaffMyAttendanceResponse(
                staff.getId(),
                staff.getFullName(),
                Boolean.TRUE.equals(staff.getIsOnlineOnDuty()),
                active,
                todayLogs,
                currentShift != null,
                currentShift == null ? null : currentShift.getId(),
                currentShift == null || currentShift.getShiftDate() == null ? null : currentShift.getShiftDate().toString(),
                currentShift == null || currentShift.getShiftStart() == null ? null : currentShift.getShiftStart().toString(),
                currentShift == null || currentShift.getShiftEnd() == null ? null : currentShift.getShiftEnd().toString(),
                elderIds);
    }

    @Override
    public boolean hasActiveShiftNow(String staffId) {
        if (staffId == null || staffId.isBlank()) {
            return false;
        }
        return findActiveShiftInWindow(staffId, LocalDateTime.now()).isPresent();
    }

    @Override
    public void requireActiveShiftNow(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.STAFF) {
            return;
        }
        if (findActiveShiftInWindow(actor.id(), LocalDateTime.now()).isEmpty()) {
            throw new ForbiddenException(
                    "Bạn không được giao ca trực trong khung giờ hiện tại nên chỉ được phép xem.");
        }
    }

    @Override
    public void requireActiveShiftForElder(CustomUserDetails actor, String elderId) {
        if (actor == null || actor.role() != UserRole.STAFF) {
            return;
        }
        MonitoringShift shift = findActiveShiftInWindow(actor.id(), LocalDateTime.now())
                .orElseThrow(() -> new ForbiddenException(
                        "Bạn không được giao ca trực trong khung giờ hiện tại nên chỉ được phép xem."));
        if (elderId == null || elderId.isBlank()) {
            return;
        }
        List<String> assignedIds = extractShiftElderIds(shift);
        if (!assignedIds.contains(elderId)) {
            throw new ForbiddenException(
                    "Người cao tuổi này không thuộc danh sách hộ được giao trong ca trực hiện tại của bạn.");
        }
    }

    @Override
    public Set<String> getActiveShiftElderIds(String staffId) {
        if (staffId == null || staffId.isBlank()) {
            return Collections.emptySet();
        }
        return findActiveShiftInWindow(staffId, LocalDateTime.now())
                .map(sh -> (Set<String>) new LinkedHashSet<>(extractShiftElderIds(sh)))
                .orElse(Collections.emptySet());
    }

    private Optional<MonitoringShift> findActiveShiftInWindow(String staffId, LocalDateTime now) {
        List<MonitoringShift> openShifts = shifts.findByStaff_IdAndShiftStatusIn(staffId, OPEN_SHIFT_STATUSES);
        return openShifts.stream()
                .filter(sh -> isWithinShiftWindow(sh, now))
                .min(Comparator
                        .comparingInt((MonitoringShift sh) -> sh.getShiftStatus() == ShiftStatus.ACTIVE ? 0 : 1)
                        .thenComparing(MonitoringShift::getShiftStart));
    }

    static LocalDateTime resolveShiftEnd(MonitoringShift sh) {
        if (sh == null || sh.getShiftDate() == null || sh.getShiftStart() == null || sh.getShiftEnd() == null) {
            return null;
        }
        LocalDateTime end = sh.getShiftDate().atTime(sh.getShiftEnd());
        if (!sh.getShiftEnd().isAfter(sh.getShiftStart())) {
            end = end.plusDays(1);
        }
        return end;
    }

    static boolean isShiftEnded(MonitoringShift sh, LocalDateTime now) {
        LocalDateTime end = resolveShiftEnd(sh);
        return end != null && now != null && now.isAfter(end);
    }

    private void markForgotCheckOut(StaffAttendanceLog open) {
        open.setAttendanceStatus(AttendanceStatus.CHECKED_OUT);
        open.setCheckOutAt(null);
        open.setCheckOutSource("FORGOT_CHECKOUT");
        String endLabel = (open.getShift() != null && open.getShift().getShiftEnd() != null)
                ? open.getShift().getShiftEnd().toString().substring(0, 5)
                : "";
        String forgotNote = endLabel.isEmpty()
                ? "Quên Check-out"
                : "Quên Check-out (hết ca lúc " + endLabel + ")";
        if (open.getNote() == null || open.getNote().isBlank()) {
            open.setNote(forgotNote);
        } else if (!open.getNote().contains("Quên Check-out")) {
            open.setNote(open.getNote() + " · " + forgotNote);
        }
    }

    static boolean isWithinShiftWindow(MonitoringShift sh, LocalDateTime now) {
        if (sh == null || sh.getShiftDate() == null || sh.getShiftStart() == null || sh.getShiftEnd() == null || now == null) {
            return false;
        }
        LocalDateTime start = sh.getShiftDate().atTime(sh.getShiftStart());
        LocalDateTime end = resolveShiftEnd(sh);
        return !now.isBefore(start) && !now.isAfter(end);
    }

    private List<String> extractShiftElderIds(MonitoringShift sh) {
        if (sh == null || sh.getElderIdsJson() == null || sh.getElderIdsJson().isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(sh.getElderIdsJson(), new TypeReference<List<String>>() {});
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    @Override
    @Transactional
    public PageResponse<StaffAttendanceResponse> list(
            LocalDate date,
            LocalDate fromDate,
            LocalDate toDate,
            String staffId,
            AttendanceStatus status,
            int page,
            int size) {
        var pageRequest = ApiPage.of(page, size);
        Page<StaffAttendanceLog> result = logs.searchLogs(date, fromDate, toDate, staffId, status, pageRequest);
        LocalDateTime now = LocalDateTime.now();
        for (StaffAttendanceLog row : result.getContent()) {
            if (row.getAttendanceStatus() == AttendanceStatus.CHECKED_IN
                    && row.getShift() != null
                    && isShiftEnded(row.getShift(), now)) {
                markForgotCheckOut(row);
                logs.save(row);
            }
        }
        return PageResponse.from(result.map(this::toResponse));
    }

    private StaffAttendanceResponse createCheckInEntry(
            Staff staff,
            MonitoringShift explicitShift,
            String source,
            String note,
            LocalDateTime now) {
        MonitoringShift matchedShift = explicitShift != null
                ? explicitShift
                : findMatchingShiftForStaff(staff.getId(), now).orElse(null);

        StaffAttendanceLog entry = new StaffAttendanceLog();
        entry.setStaff(staff);
        entry.setShift(matchedShift);
        entry.setWorkDate(matchedShift != null ? matchedShift.getShiftDate() : now.toLocalDate());
        entry.setWorkShift(matchedShift != null
                ? matchedShift.getWorkShift()
                : detectWorkShift(now.toLocalTime(), staff.getWorkShift()));
        entry.setCheckInAt(now);
        entry.setAttendanceStatus(AttendanceStatus.CHECKED_IN);
        entry.setCheckInSource(source);
        entry.setNote(note);

        if (matchedShift != null) {
            if (matchedShift.getCheckInAt() == null) {
                matchedShift.setCheckInAt(now);
            }
            if (matchedShift.getShiftStatus() == ShiftStatus.SCHEDULED) {
                matchedShift.setShiftStatus(ShiftStatus.ACTIVE);
            }
            shifts.save(matchedShift);
        }

        staff.setIsOnlineOnDuty(true);
        staffs.save(staff);

        StaffAttendanceLog saved = logs.save(entry);
        return toResponse(saved);
    }

    private StaffAttendanceResponse closeEntry(
            StaffAttendanceLog open,
            String source,
            String note,
            LocalDateTime now) {
        open.setCheckOutAt(now);
        open.setAttendanceStatus(AttendanceStatus.CHECKED_OUT);
        open.setCheckOutSource(source);
        if (note != null) {
            open.setNote(note);
        }
        MonitoringShift linked = open.getShift();
        if (linked != null) {
            linked.setCheckOutAt(now);
            shifts.save(linked);
        }
        StaffAttendanceLog saved = logs.save(open);
        return toResponse(saved);
    }

    private Optional<MonitoringShift> findMatchingShiftForStaff(String staffId, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        LocalDate yesterday = today.minusDays(1);
        LocalTime clock = now.toLocalTime();
        WorkShift currentBucket = detectWorkShift(clock, null);

        List<MonitoringShift> openShifts = shifts.findByStaff_IdAndShiftStatusIn(staffId, OPEN_SHIFT_STATUSES);
        return openShifts.stream()
                .filter(sh -> today.equals(sh.getShiftDate())
                        || (yesterday.equals(sh.getShiftDate())
                                && sh.getWorkShift() == WorkShift.NIGHT
                                && clock.isBefore(LocalTime.of(8, 0))))
                .min(Comparator
                        .comparingInt((MonitoringShift sh) -> sh.getShiftStatus() == ShiftStatus.ACTIVE ? 0 : 1)
                        .thenComparingInt(sh -> sh.getWorkShift() == currentBucket ? 0 : 1)
                        .thenComparing(MonitoringShift::getShiftStart));
    }

    static WorkShift detectWorkShift(LocalTime clock, WorkShift fallback) {
        if (clock == null) {
            return fallback != null ? fallback : WorkShift.NIGHT;
        }
        int hour = clock.getHour();
        if (hour >= 7 && hour < 15) {
            return WorkShift.MORNING;
        }
        if (hour >= 15 && hour < 23) {
            return WorkShift.AFTERNOON;
        }
        return WorkShift.NIGHT;
    }

    private StaffAttendanceResponse toResponse(StaffAttendanceLog entity) {
        Staff st = entity.getStaff();
        MonitoringShift sh = entity.getShift();
        String code = st.getStaffCode();
        if (code == null || code.isBlank()) {
            String raw = st.getId() != null ? st.getId().replace("-", "") : "0000";
            code = "STF-" + raw.substring(0, Math.min(4, raw.length())).toUpperCase();
        }
        LocalDateTime endRef;
        if (entity.getCheckOutAt() != null) {
            endRef = entity.getCheckOutAt();
        } else if ("FORGOT_CHECKOUT".equals(entity.getCheckOutSource()) && sh != null) {
            endRef = resolveShiftEnd(sh);
        } else {
            endRef = LocalDateTime.now();
        }
        long mins = endRef == null ? 0L : Math.max(0L, Duration.between(entity.getCheckInAt(), endRef).toMinutes());
        return new StaffAttendanceResponse(
                entity.getId(),
                st.getId(),
                code,
                st.getFullName(),
                st.getPhone(),
                sh == null ? null : sh.getId(),
                entity.getWorkDate(),
                entity.getWorkShift(),
                sh == null ? null : sh.getShiftStart(),
                sh == null ? null : sh.getShiftEnd(),
                entity.getCheckInAt(),
                entity.getCheckOutAt(),
                mins,
                entity.getAttendanceStatus(),
                entity.getCheckInSource(),
                entity.getCheckOutSource(),
                entity.getNote());
    }

    private String trimOrNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
