package com.carenest.backend.dto.response;

import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDateTime;
import java.util.List;

public record AdminAccountResponse(
        String id,
        UserRole role,
        UserRole accountType,
        String identifier,
        String phone,
        String fullName,
        String status,
        boolean locked,
        WorkShift workShift,
        RecruitmentStatus recruitmentStatus,
        LocalDateTime createdAt,
        String staffCode,
        String backupPhone,
        String monitoringZone,
        String emergencySkills,
        Integer maxConcurrentElders,
        List<String> permissions) {

    public AdminAccountResponse(
            String id,
            UserRole role,
            UserRole accountType,
            String identifier,
            String phone,
            String fullName,
            String status,
            boolean locked,
            WorkShift workShift,
            RecruitmentStatus recruitmentStatus,
            LocalDateTime createdAt) {
        this(id, role, accountType, identifier, phone, fullName, status, locked, workShift, recruitmentStatus,
                createdAt, null, null, null, null, null, null);
    }
}
