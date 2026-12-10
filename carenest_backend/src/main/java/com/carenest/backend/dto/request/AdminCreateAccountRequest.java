package com.carenest.backend.dto.request;

import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AdminCreateAccountRequest(
        @NotNull UserRole role,
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank
        @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải bắt đầu bằng số 0 và gồm 10 chữ số")
        String phone,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(min = 8, max = 72) String password,
        WorkShift workShift,
        @Size(max = 30) String staffCode,
        @Pattern(regexp = "^(|0\\d{9})$", message = "Số điện thoại dự phòng phải gồm 10 chữ số bắt đầu bằng số 0")
        String backupPhone,
        @Size(max = 120) String monitoringZone,
        @Size(max = 255) String emergencySkills,
        @Min(1) @Max(50) Integer maxConcurrentElders,
        @Size(max = 30) List<@NotBlank @Size(max = 255) String> permissions) {

    public AdminCreateAccountRequest(
            UserRole role,
            String fullName,
            String phone,
            String password,
            WorkShift workShift) {
        this(role, fullName, phone, password, workShift, null, null, null, null, null, null);
    }

    @Override
    public String toString() {
        return "AdminCreateAccountRequest[credentials redacted]";
    }
}
