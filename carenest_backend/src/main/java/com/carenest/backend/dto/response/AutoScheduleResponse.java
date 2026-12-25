package com.carenest.backend.dto.response;

import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record AutoScheduleResponse(
        LocalDate startDate,
        LocalDate endDate,
        boolean applied,
        int maxStaffPerElderPerDay,
        int createdCount,
        int updatedCount,
        int removedCount,
        int newAssignmentCount,
        List<PlannedShiftItem> plannedShifts,
        List<ElderDayCoverage> elderCoverage,
        List<StaffWorkloadItem> staffWorkloads,
        List<CoverageGap> gaps) {

    public record PlannedShiftItem(
            String existingShiftId,
            String action,
            String staffId,
            String staffName,
            String staffCode,
            LocalDate shiftDate,
            WorkShift workShift,
            LocalTime shiftStart,
            LocalTime shiftEnd,
            List<String> elderIds,
            List<String> elderNames) {}

    public record ElderDayCoverage(
            LocalDate shiftDate,
            String elderId,
            String elderName,
            List<String> assignedStaffNames,
            List<String> morningStaffNames,
            List<String> afternoonStaffNames,
            List<String> nightStaffNames,
            int distinctStaffInDay,
            boolean fullyCovered) {}

    public record StaffWorkloadItem(
            String staffId,
            String staffName,
            String staffCode,
            WorkShift preferredShift,
            int totalShifts,
            int morningShifts,
            int afternoonShifts,
            int nightShifts,
            int maxEldersInShift,
            int newElderAssignments) {}

    public record CoverageGap(
            LocalDate shiftDate,
            WorkShift workShift,
            String elderId,
            String elderName,
            String reason) {}
}
