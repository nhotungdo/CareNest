package com.carenest.backend.dto.response;

import com.carenest.backend.enums.HandoverStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ShiftHandoverResponse(
        String id,
        String shiftId,
        LocalDate shiftDate,
        WorkShift workShift,
        String handedOverByStaffId,
        String handedOverByStaffName,
        String handedOverByStaffCode,
        String receivedByStaffId,
        String receivedByStaffName,
        HandoverStatus handoverStatus,
        Integer openAlertsSnapshot,
        Integer dispatched115Snapshot,
        String summaryNote,
        String urgentCasesNote,
        String deviceIssuesNote,
        List<ChecklistItemResponse> checklist,
        String receiverNote,
        LocalDateTime createdAt,
        LocalDateTime acknowledgedAt) {

    public record ChecklistItemResponse(String label, boolean checked) {}
}
