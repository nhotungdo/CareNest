package com.carenest.backend.dto.request;

import com.carenest.backend.enums.WorkShift;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateStaffRequest(
        @Size(max = 30) String staffCode,
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Size(min = 9, max = 20) String phone,
        @Size(max = 20) String backupPhone,
        @Size(min = 6, max = 72) String password,
        @NotNull WorkShift workShift,
        @Size(max = 120) String monitoringZone,
        @Size(max = 255) String emergencySkills,
        @Min(1) @Max(50) Integer maxConcurrentElders,
        @Size(max = 1000) String dispatchNotes) {}
