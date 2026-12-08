package com.carenest.backend.dto.response;

import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import java.time.LocalDate;

public record ElderResponse(
        String id,
        String fullName,
        Gender gender,
        ElderProfileStatus profileStatus,
        LocalDate dateOfBirth,
        String relationshipWithFamily,
        String homeAddress,
        String localEmergencyPhone,
        String familyMemberName,
        String familyMemberPhone,
        String cameraSerial,
        String cameraRoom,
        String smartwatchSerial) {}
