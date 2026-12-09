package com.carenest.backend.dto.request;

import com.carenest.backend.enums.LoginMethod;
import com.carenest.backend.enums.UserRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LoginOtpVerifyRequest(
        @NotBlank @Size(max = 120) String identifier,
        @NotBlank @Pattern(regexp = "^\\d{6}$", message = "Mã OTP phải gồm đúng 6 chữ số") String otpCode,
        UserRole accountType,
        LoginMethod loginMethod,
        @Size(max = 20) String channel,
        Boolean rememberMe) {

    @Override
    public String toString() {
        return "LoginOtpVerifyRequest[otp redacted]";
    }
}
