package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AttendanceStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record StaffAttendanceResponse(
        String id,
        String staffId,
        String staffCode,
        String staffName,
        String staffPhone,
        String shiftId,
        LocalDate workDate,
        WorkShift workShift,
        LocalTime shiftStart,
        LocalTime shiftEnd,
        LocalDateTime checkInAt,
        LocalDateTime checkOutAt,
        Long durationMinutes,
        AttendanceStatus attendanceStatus,
        String checkInSource,
        String checkOutSource,
        String note) {}
