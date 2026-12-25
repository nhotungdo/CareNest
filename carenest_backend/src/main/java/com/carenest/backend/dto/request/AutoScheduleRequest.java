package com.carenest.backend.dto.request;

import com.carenest.backend.enums.WorkShift;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

public record AutoScheduleRequest(
        @NotNull LocalDate startDate,
        LocalDate endDate,
        List<WorkShift> workShifts,
        Boolean overwriteScheduled,
        Boolean autoAssignMissingElders) {

    public LocalDate resolvedEndDate() {
        return endDate == null ? startDate : endDate;
    }

    public List<WorkShift> resolvedWorkShifts() {
        if (workShifts == null || workShifts.isEmpty()) {
            return List.of(WorkShift.MORNING, WorkShift.AFTERNOON, WorkShift.NIGHT);
        }
        return workShifts.stream().distinct().toList();
    }

    public boolean resolvedOverwriteScheduled() {
        return Boolean.TRUE.equals(overwriteScheduled);
    }

    public boolean resolvedAutoAssignMissingElders() {
        return autoAssignMissingElders == null || Boolean.TRUE.equals(autoAssignMissingElders);
    }
}
