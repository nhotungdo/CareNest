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
        String homeAddress,
        String medicalHistoryNotes,
        String localEmergencyPhone,
        String relationshipWithFamily,
        String guardianName,
        String guardianPhone,
        String cameraSerialNumber,
        String cameraRoomName,
        Integer latestHeartRate,
        Integer latestSpo2,
        Integer watchBatteryPercent,
        Boolean watchConnected) {}
