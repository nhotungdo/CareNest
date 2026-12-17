package com.carenest.backend.dto.response;

import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public record ShiftResponse(
        String id,
        String staffId,
        String staffName,
        LocalDate shiftDate,
        WorkShift workShift,
        LocalTime shiftStart,
        LocalTime shiftEnd,
        ShiftStatus shiftStatus,
        String note,
        List<String> elderIds,
        LocalDateTime checkInAt,
        LocalDateTime checkOutAt) {}
