package com.carenest.backend.dto.response;

import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ElderResponse(
        String id,
        String fullName,
        String phone,
        LocalDate dateOfBirth,
        Gender gender,
        String relationshipWithFamily,
        String homeAddress,
        String medicalHistoryNotes,
        String localEmergencyPhone,
        ElderProfileStatus profileStatus,
        boolean selfRegistered,
        String familyMemberId,
        String familyMemberName,
        String familyMemberPhone,
        String managedByManagerId,
        String assignedStaffId,
        String assignedStaffName,
        LocalDateTime createdAt) {

    public ElderResponse(String id, String fullName, Gender gender, ElderProfileStatus profileStatus) {
        this(id, fullName, null, null, gender, null, null, null, null, profileStatus, false, null, null, null, null, null, null, null);
    }
}
