package com.carenest.backend.dto.request;

import com.carenest.backend.enums.WorkShift;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;

public record CreateStaffRequest(
        @NotBlank @Size(max = 8) @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_-]*$") String staffCode,
        @NotBlank @Size(max = 20) @Pattern(regexp = "^[\\p{L}][\\p{L}\\p{M} .'-]*$") String fullName,
        @NotBlank @Pattern(regexp = "^0[0-9]{9}$") String phone,
        @NotBlank @Pattern(regexp = "^0[0-9]{9}$") String backupPhone,
        @Pattern(regexp = "^$|^.{8}$") String password,
        @NotNull WorkShift workShift,
        @NotBlank @Size(max = 120) String monitoringZone,
        @NotBlank @Size(max = 255) String emergencySkills,
        @Min(1) @Max(10) Integer maxConcurrentElders,
        @Size(max = 1000) String dispatchNotes) {}
