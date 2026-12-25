package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.AutoScheduleRequest;
import com.carenest.backend.dto.response.AutoScheduleResponse.CoverageGap;
import com.carenest.backend.dto.response.AutoScheduleResponse.ElderDayCoverage;
import com.carenest.backend.dto.response.AutoScheduleResponse.PlannedShiftItem;
import com.carenest.backend.dto.response.AutoScheduleResponse.StaffWorkloadItem;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Thuật toán tự động xếp ca trực Staff V2 (2 pha: Chốt cặp tối đa 2 Staff/hộ -> Xoay 3 ca Sáng/Chiều/Đêm):
 * - Bất biến 1: Mỗi hộ gia đình chỉ có tối đa 2 Staff được phân công và tối đa 2 Staff khác nhau trực trong 1 ngày.
 * - Bất biến 2: Phủ đủ 3 ca (Sáng 07:00-15:00, Chiều 15:00-23:00, Đêm 23:00-07:00) trong phạm vi cặp 2 Staff của hộ.
 * - Bất biến 3: Không trùng khung giờ, không xếp ca Đêm hôm trước nối liền ca Sáng hôm sau, không vượt maxConcurrentElders.
 */
@Component
public class ShiftAutoScheduler {
    public static final int MAX_STAFF_PER_ELDER_PER_DAY = 2;

    public static LocalTime defaultStart(WorkShift shift) {
        return switch (shift) {
            case MORNING -> LocalTime.of(7, 0);
            case AFTERNOON -> LocalTime.of(15, 0);
            case NIGHT -> LocalTime.of(23, 0);
        };
    }

    public static LocalTime defaultEnd(WorkShift shift) {
        return switch (shift) {
            case MORNING -> LocalTime.of(15, 0);
            case AFTERNOON -> LocalTime.of(23, 0);
            case NIGHT -> LocalTime.of(7, 0);
        };
    }

    public record PlanResult(
            List<PlannedShiftItem> plannedShifts,
            List<String> shiftIdsToDelete,
            Map<String, Set<String>> newAssignmentsByStaffId,
            List<ElderDayCoverage> elderCoverage,
            List<StaffWorkloadItem> staffWorkloads,
            List<CoverageGap> gaps,
            int createdCount,
            int updatedCount) {}

    private static final class WorkingShift {
        final String existingId;
        final boolean locked;
        final String staffId;
        final LocalDate date;
        final WorkShift workShift;
        final LocalTime start;
        final LocalTime end;
        final LinkedHashSet<String> elderIds;
        boolean modified;

        WorkingShift(String existingId, boolean locked, String staffId, LocalDate date,
                WorkShift workShift, LocalTime start, LocalTime end, Collection<String> elders) {
            this.existingId = existingId;
            this.locked = locked;
            this.staffId = staffId;
            this.date = date;
            this.workShift = workShift;
            this.start = start;
            this.end = end;
            this.elderIds = new LinkedHashSet<>(elders);
        }

        LocalDateTime startDateTime() {
            return date.atTime(start);
        }

        LocalDateTime endDateTime() {
            LocalDateTime dt = date.atTime(end);
            return end.isAfter(start) ? dt : dt.plusDays(1);
        }
    }

    public PlanResult buildPlan(
            AutoScheduleRequest request,
            List<Staff> allStaffs,
            List<Elder> allElders,
            Map<String, Set<String>> assignedEldersByStaff,
            List<MonitoringShift> existingShifts,
            Map<String, List<String>> existingShiftElderIds) {

        LocalDate startDate = request.startDate();
        LocalDate endDate = request.resolvedEndDate();
        List<WorkShift> targetShifts = request.resolvedWorkShifts();
        boolean overwrite = request.resolvedOverwriteScheduled();
        boolean autoAssign = request.resolvedAutoAssignMissingElders();

        List<Staff> activeStaffs = allStaffs.stream()
                .filter(s -> s.getAccountStatus() == AccountStatus.ACTIVE)
                .sorted(Comparator.comparing(s -> s.getStaffCode() == null ? s.getId() : s.getStaffCode()))
                .toList();
        Map<String, Staff> staffById = new LinkedHashMap<>();
        for (Staff s : activeStaffs) {
            staffById.put(s.getId(), s);
        }

        List<Elder> activeElders = allElders.stream()
                .filter(e -> e.getProfileStatus() == null || e.getProfileStatus() == ElderProfileStatus.ACTIVE)
                .sorted(Comparator.comparing(e -> e.getFullName() == null ? e.getId() : e.getFullName()))
                .toList();
        Map<String, Elder> elderById = new LinkedHashMap<>();
        for (Elder e : activeElders) {
            elderById.put(e.getId(), e);
        }

        Map<String, Set<String>> initialAssignmentsByStaff = new HashMap<>();
        for (Staff s : activeStaffs) {
            initialAssignmentsByStaff.put(s.getId(),
                    new LinkedHashSet<>(assignedEldersByStaff.getOrDefault(s.getId(), Set.of())));
        }

        // Phân loại các ca đã có trong khoảng [startDate - 1 .. endDate + 1]
        List<WorkingShift> workingShifts = new ArrayList<>();
        List<String> shiftIdsToDelete = new ArrayList<>();
        for (MonitoringShift existing : existingShifts) {
            if (existing.getShiftStatus() == ShiftStatus.CANCELLED || existing.getStaff() == null) {
                continue;
            }
            boolean insideRange = !existing.getShiftDate().isBefore(startDate)
                    && !existing.getShiftDate().isAfter(endDate);
            boolean targetWorkShift = targetShifts.contains(existing.getWorkShift());
            if (overwrite && insideRange && targetWorkShift && existing.getShiftStatus() == ShiftStatus.SCHEDULED) {
                shiftIdsToDelete.add(existing.getId());
                continue;
            }
            boolean locked = !insideRange || existing.getShiftStatus() != ShiftStatus.SCHEDULED;
            List<String> eIds = existingShiftElderIds.getOrDefault(existing.getId(), List.of());
            workingShifts.add(new WorkingShift(
                    existing.getId(),
                    locked,
                    existing.getStaff().getId(),
                    existing.getShiftDate(),
                    existing.getWorkShift(),
                    existing.getShiftStart(),
                    existing.getShiftEnd(),
                    eIds));
        }

        // =========================================================================
        // PHA 1: Chốt cặp tối đa 2 Staff cho mỗi hộ gia đình (Elder -> Pair(S1, S2))
        // =========================================================================
        Map<String, LinkedHashSet<String>> pairByElder = new LinkedHashMap<>();
        Map<String, Set<String>> newAssignmentsByStaff = new LinkedHashMap<>();
        Map<String, Integer> assignedElderCountByStaff = new HashMap<>();
        for (Staff s : activeStaffs) {
            assignedElderCountByStaff.put(s.getId(), initialAssignmentsByStaff.get(s.getId()).size());
        }

        for (Elder elder : activeElders) {
            LinkedHashSet<String> pair = new LinkedHashSet<>();

            // 1a. Ưu tiên Staff đang có sẵn ca trực với hộ trong khoảng [startDate..endDate]
            for (WorkingShift ws : workingShifts) {
                if (!ws.date.isBefore(startDate) && !ws.date.isAfter(endDate)
                        && ws.elderIds.contains(elder.getId())
                        && staffById.containsKey(ws.staffId)
                        && pair.size() < MAX_STAFF_PER_ELDER_PER_DAY) {
                    pair.add(ws.staffId);
                }
            }
            // 1b. Bổ sung từ danh sách Staff đã được phân công hộ này (staff_elder_assignments)
            for (Staff s : activeStaffs) {
                if (pair.size() >= MAX_STAFF_PER_ELDER_PER_DAY) {
                    break;
                }
                if (initialAssignmentsByStaff.get(s.getId()).contains(elder.getId())) {
                    pair.add(s.getId());
                }
            }
            // 1c. Nếu chưa đủ 2 Staff và bật autoAssignMissingElders -> chọn thêm cho đủ tối đa 2 Staff
            while (pair.size() < MAX_STAFF_PER_ELDER_PER_DAY && autoAssign) {
                Staff partner = pickPartnerStaffForElder(
                        elder, pair, activeStaffs, staffById, assignedElderCountByStaff);
                if (partner == null) {
                    break;
                }
                pair.add(partner.getId());
                if (!initialAssignmentsByStaff.get(partner.getId()).contains(elder.getId())) {
                    newAssignmentsByStaff
                            .computeIfAbsent(partner.getId(), k -> new LinkedHashSet<>())
                            .add(elder.getId());
                    assignedElderCountByStaff.merge(partner.getId(), 1, Integer::sum);
                }
            }
            pairByElder.put(elder.getId(), pair);
        }

        // =========================================================================
        // PHA 2: Xoay 3 ca Sáng / Chiều / Đêm CHỈ trong cặp tối đa 2 Staff của từng hộ
        // =========================================================================
        List<CoverageGap> gaps = new ArrayList<>();
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            final LocalDate day = date;
            for (WorkShift workShift : targetShifts) {
                LocalTime shiftStart = defaultStart(workShift);
                LocalTime shiftEnd = defaultEnd(workShift);

                // MRV: Hộ có ít Staff trong cặp hơn (ví dụ 1 Staff) xếp trước
                List<Elder> orderedElders = new ArrayList<>(activeElders);
                orderedElders.sort(Comparator
                        .comparingInt((Elder e) -> pairByElder.getOrDefault(e.getId(), new LinkedHashSet<>()).size())
                        .thenComparing(e -> e.getFullName() == null ? e.getId() : e.getFullName()));

                for (Elder elder : orderedElders) {
                    if (isAlreadyCoveredInShift(workingShifts, day, workShift, elder.getId())) {
                        continue;
                    }

                    // Tập Staff đã trực hộ này trong ngày `day` (bắt buộc giữ tổng <= 2 Staff/hộ/ngày)
                    Set<String> staffsUsedTodayForElder = collectStaffsForElderOnDay(workingShifts, day, elder.getId());
                    LinkedHashSet<String> allowedCandidates = new LinkedHashSet<>();
                    if (staffsUsedTodayForElder.size() >= MAX_STAFF_PER_ELDER_PER_DAY) {
                        // Đã chạm trần 2 Staff trong ngày -> chỉ được xoay giữa đúng 2 Staff này
                        for (String sid : staffsUsedTodayForElder) {
                            if (staffById.containsKey(sid)) {
                                allowedCandidates.add(sid);
                            }
                        }
                    } else {
                        for (String sid : pairByElder.getOrDefault(elder.getId(), new LinkedHashSet<>())) {
                            if (staffById.containsKey(sid)) {
                                allowedCandidates.add(sid);
                            }
                        }
                    }

                    Staff chosen = pickShiftStaffFromPair(
                            elder, day, workShift, shiftStart, shiftEnd,
                            allowedCandidates, staffsUsedTodayForElder, staffById,
                            workingShifts, startDate, endDate);

                    if (chosen == null) {
                        gaps.add(new CoverageGap(
                                day,
                                workShift,
                                elder.getId(),
                                elder.getFullName(),
                                diagnoseGapReason(allowedCandidates, autoAssign)));
                        continue;
                    }

                    WorkingShift existingSlot = findEditableSlot(workingShifts, chosen.getId(), day, workShift);
                    if (existingSlot != null) {
                        existingSlot.elderIds.add(elder.getId());
                        existingSlot.modified = true;
                    } else {
                        WorkingShift created = new WorkingShift(
                                null, false, chosen.getId(), day, workShift, shiftStart, shiftEnd,
                                List.of(elder.getId()));
                        created.modified = true;
                        workingShifts.add(created);
                    }
                    if (!initialAssignmentsByStaff.getOrDefault(chosen.getId(), Set.of()).contains(elder.getId())) {
                        newAssignmentsByStaff
                                .computeIfAbsent(chosen.getId(), k -> new LinkedHashSet<>())
                                .add(elder.getId());
                    }
                }
            }
        }

        // =========================================================================
        // PHA 3: Hậu kiểm bất biến (Self-Check)
        // =========================================================================
        verifyInvariants(startDate, endDate, activeElders, staffById, workingShifts);

        // Tổng hợp danh sách ca tạo mới / cập nhật
        List<PlannedShiftItem> plannedItems = new ArrayList<>();
        int createdCount = 0;
        int updatedCount = 0;
        for (WorkingShift ws : workingShifts) {
            if (ws.date.isBefore(startDate) || ws.date.isAfter(endDate)) {
                continue;
            }
            if (!ws.modified && ws.existingId != null) {
                continue;
            }
            Staff staff = staffById.get(ws.staffId);
            String action = ws.existingId == null ? "CREATE" : "UPDATE";
            if (ws.existingId == null) {
                createdCount++;
            } else {
                updatedCount++;
            }
            List<String> eIds = List.copyOf(ws.elderIds);
            List<String> eNames = eIds.stream()
                    .map(id -> elderById.containsKey(id) ? elderById.get(id).getFullName() : id)
                    .toList();
            plannedItems.add(new PlannedShiftItem(
                    ws.existingId,
                    action,
                    ws.staffId,
                    staff != null ? staff.getFullName() : ws.staffId,
                    staff != null ? staff.getStaffCode() : null,
                    ws.date,
                    ws.workShift,
                    ws.start,
                    ws.end,
                    eIds,
                    eNames));
        }
        plannedItems.sort(Comparator
                .comparing(PlannedShiftItem::shiftDate)
                .thenComparing(PlannedShiftItem::workShift)
                .thenComparing(PlannedShiftItem::staffName));

        List<ElderDayCoverage> coverageList = buildElderCoverage(
                startDate, endDate, targetShifts, activeElders, pairByElder, staffById, workingShifts);
        List<StaffWorkloadItem> workloadList = buildStaffWorkloads(
                startDate, endDate, activeStaffs, workingShifts, newAssignmentsByStaff);

        return new PlanResult(
                plannedItems,
                shiftIdsToDelete,
                newAssignmentsByStaff,
                coverageList,
                workloadList,
                gaps,
                createdCount,
                updatedCount);
    }

    private Staff pickPartnerStaffForElder(
            Elder elder,
            Set<String> currentPair,
            List<Staff> activeStaffs,
            Map<String, Staff> staffById,
            Map<String, Integer> assignedElderCountByStaff) {
        WorkShift firstPreferredShift = currentPair.stream()
                .map(staffById::get)
                .filter(s -> s != null && s.getWorkShift() != null)
                .map(Staff::getWorkShift)
                .findFirst()
                .orElse(null);

        Staff best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Staff candidate : activeStaffs) {
            if (currentPair.contains(candidate.getId())) {
                continue;
            }
            int currentLoad = assignedElderCountByStaff.getOrDefault(candidate.getId(), 0);
            if (currentLoad >= maxEldersOf(candidate)) {
                continue;
            }
            int score = 0;
            if (firstPreferredShift != null && candidate.getWorkShift() != firstPreferredShift) {
                score += 30;
            }
            if (matchesZone(candidate.getMonitoringZone(), elder.getHomeAddress())) {
                score += 15;
            }
            score -= 10 * currentLoad;
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private Staff pickShiftStaffFromPair(
            Elder elder,
            LocalDate day,
            WorkShift workShift,
            LocalTime shiftStart,
            LocalTime shiftEnd,
            Set<String> allowedCandidates,
            Set<String> staffsUsedTodayForElder,
            Map<String, Staff> staffById,
            List<WorkingShift> workingShifts,
            LocalDate startDate,
            LocalDate endDate) {
        Staff best = null;
        int bestScore = Integer.MIN_VALUE;

        for (String staffId : allowedCandidates) {
            Staff staff = staffById.get(staffId);
            if (staff == null) {
                continue;
            }
            // Không vượt quá 2 Staff khác nhau cho cùng 1 hộ trong 1 ngày
            if (!staffsUsedTodayForElder.contains(staffId)
                    && staffsUsedTodayForElder.size() >= MAX_STAFF_PER_ELDER_PER_DAY) {
                continue;
            }

            WorkingShift existingSlot = findEditableSlot(workingShifts, staffId, day, workShift);
            int capacity = maxEldersOf(staff);
            if (existingSlot != null) {
                if (existingSlot.elderIds.size() >= capacity) {
                    continue;
                }
            } else {
                if (hasTimeOverlap(staffId, day, shiftStart, shiftEnd, workingShifts)) {
                    continue;
                }
            }

            int score = 0;
            if (staff.getWorkShift() == workShift) {
                score += 30;
            }
            if (existingSlot != null) {
                score += 20;
            }
            // Ưu tiên Staff còn lại trong cặp nếu chưa trực hộ này hôm nay -> xoay đều cả 2 Staff trong ngày
            if (!staffsUsedTodayForElder.contains(staffId)) {
                score += 25;
            }
            // Phạt nặng ca Đêm nối liền ca Sáng để luôn ưu tiên người được nghỉ, nhưng không bỏ trống hộ nếu cả cặp đều kẹt
            if (existingSlot == null && isNightToMorningAdjacent(staffId, day, workShift, workingShifts)) {
                score -= 60;
            }
            int shiftsToday = countShiftsOnDate(staffId, workingShifts, day);
            int totalShifts = countShiftsInRange(staffId, workingShifts, startDate, endDate);
            if (existingSlot == null) {
                score -= 25 * shiftsToday;
                score -= 10 * totalShifts;
            } else {
                score -= existingSlot.elderIds.size();
            }

            if (score > bestScore) {
                bestScore = score;
                best = staff;
            }
        }
        return best;
    }

    private void verifyInvariants(
            LocalDate startDate,
            LocalDate endDate,
            List<Elder> activeElders,
            Map<String, Staff> staffById,
            List<WorkingShift> workingShifts) {
        for (LocalDate day = startDate; !day.isAfter(endDate); day = day.plusDays(1)) {
            for (Elder elder : activeElders) {
                int distinct = collectStaffsForElderOnDay(workingShifts, day, elder.getId()).size();
                if (distinct > MAX_STAFF_PER_ELDER_PER_DAY) {
                    throw new IllegalStateException(
                            "Vi phạm ràng buộc tối đa 2 Staff/hộ/ngày cho " + elder.getFullName() + " ngày " + day);
                }
            }
        }
        for (WorkingShift ws : workingShifts) {
            if (ws.date.isBefore(startDate) || ws.date.isAfter(endDate) || ws.locked) {
                continue;
            }
            Staff staff = staffById.get(ws.staffId);
            if (staff != null && ws.elderIds.size() > maxEldersOf(staff)) {
                throw new IllegalStateException(
                        "Vi phạm hạn mức maxConcurrentElders cho Staff " + staff.getFullName());
            }
        }
    }

    private boolean isAlreadyCoveredInShift(
            List<WorkingShift> workingShifts, LocalDate day, WorkShift workShift, String elderId) {
        for (WorkingShift ws : workingShifts) {
            if (ws.date.equals(day) && ws.workShift == workShift && ws.elderIds.contains(elderId)) {
                return true;
            }
        }
        return false;
    }

    private Set<String> collectStaffsForElderOnDay(
            List<WorkingShift> workingShifts, LocalDate day, String elderId) {
        Set<String> staffIds = new LinkedHashSet<>();
        for (WorkingShift ws : workingShifts) {
            if (ws.date.equals(day) && ws.elderIds.contains(elderId)) {
                staffIds.add(ws.staffId);
            }
        }
        return staffIds;
    }

    private WorkingShift findEditableSlot(
            List<WorkingShift> workingShifts, String staffId, LocalDate day, WorkShift workShift) {
        for (WorkingShift ws : workingShifts) {
            if (!ws.locked && ws.staffId.equals(staffId) && ws.date.equals(day) && ws.workShift == workShift) {
                return ws;
            }
        }
        return null;
    }

    private boolean hasTimeOverlap(
            String staffId,
            LocalDate day,
            LocalTime start,
            LocalTime end,
            List<WorkingShift> workingShifts) {
        LocalDateTime reqStart = day.atTime(start);
        LocalDateTime reqEnd = end.isAfter(start) ? day.atTime(end) : day.plusDays(1).atTime(end);
        for (WorkingShift ws : workingShifts) {
            if (!ws.staffId.equals(staffId)) {
                continue;
            }
            if (reqStart.isBefore(ws.endDateTime()) && ws.startDateTime().isBefore(reqEnd)) {
                return true;
            }
        }
        return false;
    }

    private boolean isNightToMorningAdjacent(
            String staffId, LocalDate day, WorkShift workShift, List<WorkingShift> workingShifts) {
        for (WorkingShift ws : workingShifts) {
            if (!ws.staffId.equals(staffId)) {
                continue;
            }
            if (workShift == WorkShift.MORNING
                    && ws.workShift == WorkShift.NIGHT
                    && ws.date.equals(day.minusDays(1))) {
                return true;
            }
            if (workShift == WorkShift.NIGHT
                    && ws.workShift == WorkShift.MORNING
                    && ws.date.equals(day.plusDays(1))) {
                return true;
            }
        }
        return false;
    }

    private int countShiftsInRange(
            String staffId, List<WorkingShift> workingShifts, LocalDate startDate, LocalDate endDate) {
        int count = 0;
        for (WorkingShift ws : workingShifts) {
            if (ws.staffId.equals(staffId) && !ws.date.isBefore(startDate) && !ws.date.isAfter(endDate)) {
                count++;
            }
        }
        return count;
    }

    private int countShiftsOnDate(String staffId, List<WorkingShift> workingShifts, LocalDate day) {
        int count = 0;
        for (WorkingShift ws : workingShifts) {
            if (ws.staffId.equals(staffId) && ws.date.equals(day)) {
                count++;
            }
        }
        return count;
    }

    private int maxEldersOf(Staff staff) {
        return staff.getMaxConcurrentElders() != null && staff.getMaxConcurrentElders() > 0
                ? staff.getMaxConcurrentElders()
                : 10;
    }

    private boolean matchesZone(String zone, String address) {
        if (zone == null || zone.isBlank() || address == null || address.isBlank()) {
            return false;
        }
        return address.toLowerCase(Locale.ROOT).contains(zone.trim().toLowerCase(Locale.ROOT));
    }

    private String diagnoseGapReason(Set<String> allowedCandidates, boolean autoAssign) {
        if (allowedCandidates.isEmpty()) {
            return autoAssign
                    ? "Không có Staff ACTIVE còn hạn mức giám sát để ghép cặp cho hộ này."
                    : "Hộ chưa được phân công Staff (đang tắt tự động bổ sung phân công).";
        }
        return "Cặp Staff phụ trách hộ này đều bận, vượt hạn mức hộ/ca hoặc dính quy tắc nghỉ sau ca đêm.";
    }

    private List<ElderDayCoverage> buildElderCoverage(
            LocalDate startDate,
            LocalDate endDate,
            List<WorkShift> targetShifts,
            List<Elder> activeElders,
            Map<String, LinkedHashSet<String>> pairByElder,
            Map<String, Staff> staffById,
            List<WorkingShift> workingShifts) {
        List<ElderDayCoverage> out = new ArrayList<>();
        for (LocalDate day = startDate; !day.isAfter(endDate); day = day.plusDays(1)) {
            for (Elder elder : activeElders) {
                Map<WorkShift, LinkedHashSet<String>> namesByShift = new EnumMap<>(WorkShift.class);
                for (WorkShift wsType : WorkShift.values()) {
                    namesByShift.put(wsType, new LinkedHashSet<>());
                }
                Set<String> distinctDayStaffIds = new LinkedHashSet<>();
                for (WorkingShift ws : workingShifts) {
                    if (ws.date.equals(day) && ws.elderIds.contains(elder.getId())) {
                        Staff st = staffById.get(ws.staffId);
                        namesByShift.get(ws.workShift).add(st != null ? st.getFullName() : ws.staffId);
                        distinctDayStaffIds.add(ws.staffId);
                    }
                }
                List<String> assignedNames = pairByElder.getOrDefault(elder.getId(), new LinkedHashSet<>())
                        .stream()
                        .map(id -> staffById.containsKey(id) ? staffById.get(id).getFullName() : id)
                        .toList();
                boolean allTargetShiftsCovered = targetShifts.stream()
                        .allMatch(reqShift -> !namesByShift.get(reqShift).isEmpty());
                boolean full = allTargetShiftsCovered && distinctDayStaffIds.size() <= MAX_STAFF_PER_ELDER_PER_DAY;
                out.add(new ElderDayCoverage(
                        day,
                        elder.getId(),
                        elder.getFullName(),
                        assignedNames,
                        List.copyOf(namesByShift.get(WorkShift.MORNING)),
                        List.copyOf(namesByShift.get(WorkShift.AFTERNOON)),
                        List.copyOf(namesByShift.get(WorkShift.NIGHT)),
                        distinctDayStaffIds.size(),
                        full));
            }
        }
        return out;
    }

    private List<StaffWorkloadItem> buildStaffWorkloads(
            LocalDate startDate,
            LocalDate endDate,
            List<Staff> activeStaffs,
            List<WorkingShift> workingShifts,
            Map<String, Set<String>> newAssignmentsByStaff) {
        List<StaffWorkloadItem> out = new ArrayList<>();
        for (Staff staff : activeStaffs) {
            int morning = 0;
            int afternoon = 0;
            int night = 0;
            int maxElders = 0;
            for (WorkingShift ws : workingShifts) {
                if (!ws.staffId.equals(staff.getId()) || ws.date.isBefore(startDate) || ws.date.isAfter(endDate)) {
                    continue;
                }
                if (ws.workShift == WorkShift.MORNING) morning++;
                else if (ws.workShift == WorkShift.AFTERNOON) afternoon++;
                else if (ws.workShift == WorkShift.NIGHT) night++;
                maxElders = Math.max(maxElders, ws.elderIds.size());
            }
            int newAssign = newAssignmentsByStaff.getOrDefault(staff.getId(), Set.of()).size();
            out.add(new StaffWorkloadItem(
                    staff.getId(),
                    staff.getFullName(),
                    staff.getStaffCode(),
                    staff.getWorkShift(),
                    morning + afternoon + night,
                    morning,
                    afternoon,
                    night,
                    maxElders,
                    newAssign));
        }
        return out;
    }
}
