package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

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
        String guardianName,
        String guardianPhone,
        String managedByManagerId,
        String assignedStaffId,
        String assignedStaffName,
        String cameraSerialNumber,
        String cameraRoomName,
        String cameraSerial,
        String cameraRoom,
        String smartwatchSerial,
        Integer latestHeartRate,
        Integer latestSpo2,
        Integer watchBatteryPercent,
        Boolean watchConnected,
        LocalDateTime createdAt,
        AccountStatus accountStatus,
        boolean hasLoginAccount,
        List<EmergencyContactResponse> emergencyContacts) {

    public ElderResponse(String id, String fullName, Gender gender, ElderProfileStatus profileStatus) {
        this(id, fullName, null, null, gender, null, null, null, null, profileStatus, false,
                null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null,
                AccountStatus.ACTIVE, false, List.of());
    }
}
