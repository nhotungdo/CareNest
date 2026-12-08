package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDateTime;

public record StaffResponse(
        String id,
        String staffCode,
        String fullName,
        String phone,
        String backupPhone,
        WorkShift workShift,
        String monitoringZone,
        String emergencySkills,
        Integer maxConcurrentElders,
        String dispatchNotes,
        Boolean isOnlineOnDuty,
        AccountStatus accountStatus,
        LocalDateTime createdAt) {}
