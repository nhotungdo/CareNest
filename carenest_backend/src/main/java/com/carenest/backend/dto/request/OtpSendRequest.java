package com.carenest.backend.dto.request;

import com.carenest.backend.enums.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record OtpSendRequest(
        @NotBlank
        @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải bắt đầu bằng số 0 và gồm 10 chữ số")
        String phone,
        @NotNull UserRole accountType) {}
