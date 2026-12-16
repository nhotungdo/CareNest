package com.carenest.backend.dto.response;

import java.util.List;

public record StaffMyAttendanceResponse(
        String staffId,
        String staffName,
        Boolean isOnlineOnDuty,
        StaffAttendanceResponse activeSession,
        List<StaffAttendanceResponse> todayLogs) {}
