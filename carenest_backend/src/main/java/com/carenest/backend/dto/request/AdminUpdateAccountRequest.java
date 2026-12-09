package com.carenest.backend.dto.request;

import com.carenest.backend.enums.WorkShift;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminUpdateAccountRequest(
        @NotBlank @Size(max = 120) String fullName,
        @Email @Size(max = 120) String email,
        @Pattern(regexp = "^(|0\\d{9})$", message = "Số điện thoại phải bắt đầu bằng số 0 và gồm 10 chữ số") String phone,
        WorkShift workShift) {}
