package com.carenest.backend.dto.request;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.UserRole;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record RegisterRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank
        @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải bắt đầu bằng số 0 và gồm 10 chữ số")
        String phone,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(min = 8, max = 72) String password,
        @NotNull UserRole accountType,
        @NotBlank
        @Pattern(regexp = "^\\d{6}$", message = "Mã OTP phải gồm đúng 6 chữ số")
        String otpCode,
        @Size(max = 120) String elderFullName,
        @Min(1) @Max(130) Integer elderAge,
        LocalDate elderDateOfBirth,
        Gender elderGender,
        Boolean hasFamilyMember,
        @Size(max = 120) String familyMemberName,
        @Pattern(regexp = "^(|0\\d{9})$", message = "Số điện thoại người thân phải bắt đầu bằng số 0 và gồm 10 chữ số")
        String familyMemberPhone,
        @Size(max = 50) String relationshipWithFamily,
        @Size(max = 1000) String elderHomeAddress,
        @Size(max = 2000) String elderMedicalHistoryNotes,
        @Size(max = 20) String localEmergencyPhone,
        @Size(max = 1000) String personalBio,
        List<@Size(max = 100) String> skills,
        List<@Size(max = 100) String> desiredJobs,
        @Size(max = 120) String secondaryGuardianName,
        @Pattern(regexp = "^(|0\\d{9})$", message = "Số điện thoại người giám hộ thứ 2 phải bắt đầu bằng số 0 và gồm 10 chữ số")
        String secondaryGuardianPhone,
        @Size(max = 72) String secondaryGuardianPassword,
        @Size(max = 50) String secondaryGuardianRelationship,
        @Pattern(regexp = "^(|0\\d{9})$", message = "Số điện thoại người cao tuổi phải bắt đầu bằng số 0 và gồm 10 chữ số")
        String elderPhone, LocationPoint elderHomePoint) {

    public RegisterRequest(String fullName, String phone, String password, UserRole accountType, String otpCode) {
        this(fullName, phone, password, accountType, otpCode,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null);
    }

    @Override
    public String toString() {
        return "RegisterRequest[credentials redacted]";
    }
}
