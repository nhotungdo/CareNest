package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ElderGuardianLinkRequest(
        @NotBlank
        @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại người giám hộ phải bắt đầu bằng số 0 và gồm 10 chữ số")
        String phone,
        @Size(max = 50) String relationship) {
}
