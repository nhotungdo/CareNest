package com.carenest.backend.dto.request;

import com.carenest.backend.enums.Gender;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ElderUpsertRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotNull LocalDate dateOfBirth,
        @NotNull Gender gender,
        @Size(max = 50) String relationshipWithFamily,
        @NotBlank @Size(max = 1000) String homeAddress,
        @Size(max = 2000) String medicalHistoryNotes,
        @Size(max = 20) String localEmergencyPhone,
        @Pattern(regexp = "^(|0\\d{9})$", message = "Số điện thoại phải bắt đầu bằng số 0 và gồm 10 chữ số")
        String phone) {

    public ElderUpsertRequest(
            String fullName,
            LocalDate dateOfBirth,
            Gender gender,
            String relationshipWithFamily,
            String homeAddress,
            String medicalHistoryNotes,
            String localEmergencyPhone) {
        this(fullName, dateOfBirth, gender, relationshipWithFamily, homeAddress, medicalHistoryNotes, localEmergencyPhone, null);
    }
}
