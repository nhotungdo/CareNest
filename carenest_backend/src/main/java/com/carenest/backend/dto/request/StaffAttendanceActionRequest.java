package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Size;

public record StaffAttendanceActionRequest(
        String shiftId,
        @Size(max = 255) String note) {}
