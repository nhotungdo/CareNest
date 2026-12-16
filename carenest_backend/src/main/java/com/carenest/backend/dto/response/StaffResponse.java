package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDateTime;
import java.util.List;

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
        LocalDateTime createdAt,
        LocalDateTime lastCheckInAt,
        LocalDateTime lastCheckOutAt,
        List<String> assignedElderIds) {

    public StaffResponse(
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
            LocalDateTime createdAt,
            LocalDateTime lastCheckInAt,
            LocalDateTime lastCheckOutAt) {
        this(id, staffCode, fullName, phone, backupPhone, workShift, monitoringZone,
                emergencySkills, maxConcurrentElders, dispatchNotes, isOnlineOnDuty,
                accountStatus, createdAt, lastCheckInAt, lastCheckOutAt, List.of());
    }
}
