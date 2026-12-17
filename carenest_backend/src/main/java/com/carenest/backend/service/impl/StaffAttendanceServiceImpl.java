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
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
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

    @Override
    @Transactional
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

        Optional<StaffAttendanceLog> existingOpen =
                logs.findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(staffId, AttendanceStatus.CHECKED_IN);
        if (existingOpen.isPresent()) {
            StaffAttendanceLog open = existingOpen.get();
            boolean sameActiveNightShift = open.getWorkShift() == WorkShift.NIGHT
                    && today.minusDays(1).equals(open.getWorkDate())
                    && now.toLocalTime().isBefore(LocalTime.of(8, 0));
            if (today.equals(open.getWorkDate()) || sameActiveNightShift) {
                if (!Boolean.TRUE.equals(staff.getIsOnlineOnDuty())) {
                    staff.setIsOnlineOnDuty(true);
                    staffs.save(staff);
                }
                return toResponse(open);
            }
            // Đóng tự động phiên trực cũ còn treo từ ngày trước
            open.setCheckOutAt(now);
            open.setAttendanceStatus(AttendanceStatus.CHECKED_OUT);
            open.setCheckOutSource("LOGOUT");
            if (open.getNote() == null || open.getNote().isBlank()) {
                open.setNote("Tự động chốt ca cũ khi đăng nhập ca mới");
            }
            logs.save(open);
        }

        return createCheckInEntry(staff, null, "LOGIN", null, now);
    }

    @Override
    @Transactional
    public StaffAttendanceResponse recordLogoutCheckOut(String staffId) {
        if (staffId == null || staffId.isBlank()) {
            return null;
        }
        Staff staff = staffs.findById(staffId).orElse(null);
        LocalDateTime now = LocalDateTime.now();

        Optional<StaffAttendanceLog> existingOpen =
                logs.findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(staffId, AttendanceStatus.CHECKED_IN);
        StaffAttendanceResponse result = null;
        if (existingOpen.isPresent()) {
            StaffAttendanceLog open = existingOpen.get();
            result = closeEntry(open, "LOGOUT", null, now);
        }
        if (staff != null && Boolean.TRUE.equals(staff.getIsOnlineOnDuty())) {
            staff.setIsOnlineOnDuty(false);
            staffs.save(staff);
        }
        return result;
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
        StaffAttendanceResponse active = logs
                .findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(actor.id(), AttendanceStatus.CHECKED_IN)
                .map(this::toResponse)
                .orElse(null);
        List<StaffAttendanceResponse> todayLogs = logs
                .findByStaff_IdAndWorkDateOrderByCheckInAtDesc(actor.id(), LocalDate.now())
                .stream()
                .map(this::toResponse)
                .toList();
        return new StaffMyAttendanceResponse(
                staff.getId(),
                staff.getFullName(),
                Boolean.TRUE.equals(staff.getIsOnlineOnDuty()),
                active,
                todayLogs);
    }

    @Override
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
        LocalDateTime endRef = entity.getCheckOutAt() != null ? entity.getCheckOutAt() : LocalDateTime.now();
        long mins = Math.max(0L, Duration.between(entity.getCheckInAt(), endRef).toMinutes());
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
