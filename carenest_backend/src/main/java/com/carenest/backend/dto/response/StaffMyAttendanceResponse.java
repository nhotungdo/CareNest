package com.carenest.backend.dto.response;

import java.util.List;

public record StaffMyAttendanceResponse(
        String staffId,
        String staffName,
        Boolean isOnlineOnDuty,
        StaffAttendanceResponse activeSession,
        List<StaffAttendanceResponse> todayLogs,
        Boolean hasActiveShiftNow,
        String activeShiftId,
        String activeShiftDate,
        String activeShiftStart,
        String activeShiftEnd,
        List<String> activeShiftElderIds,
        String nextShiftDate,
        String nextShiftStart,
        String nextShiftEnd,
        String nextWorkShift) {

    public StaffMyAttendanceResponse(
            String staffId,
            String staffName,
            Boolean isOnlineOnDuty,
            StaffAttendanceResponse activeSession,
            List<StaffAttendanceResponse> todayLogs,
            Boolean hasActiveShiftNow,
            String activeShiftId,
            String activeShiftDate,
            String activeShiftStart,
            String activeShiftEnd,
            List<String> activeShiftElderIds) {
        this(staffId, staffName, isOnlineOnDuty, activeSession, todayLogs, hasActiveShiftNow,
                activeShiftId, activeShiftDate, activeShiftStart, activeShiftEnd, activeShiftElderIds,
                null, null, null, null);
    }
}
