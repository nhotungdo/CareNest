package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDateTime;

public record StaffResponse(
        String id,
        String email,
        String fullName,
        String phone,
        WorkShift workShift,
        Boolean isOnlineOnDuty,
        AccountStatus accountStatus,
        LocalDateTime createdAt) {}
