package com.carenest.backend.dto.request;

import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdminCreateAccountRequest(
        @NotNull UserRole role,
        @NotBlank @Size(max = 120) String fullName,
        @Email @Size(max = 120) String email,
        @Pattern(regexp = "^(|0\\d{9})$", message = "Số điện thoại phải bắt đầu bằng số 0 và gồm 10 chữ số") String phone,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(min = 8, max = 72) String password,
        WorkShift workShift) {
    @Override
    public String toString() {
        return "AdminCreateAccountRequest[credentials redacted]";
    }
}
