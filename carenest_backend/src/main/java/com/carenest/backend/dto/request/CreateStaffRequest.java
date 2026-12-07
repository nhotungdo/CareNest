package com.carenest.backend.dto.request;

import com.carenest.backend.enums.WorkShift;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateStaffRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Size(min = 9, max = 20) String phone,
        @Size(min = 6, max = 72) String password,
        @NotNull WorkShift workShift) {}
