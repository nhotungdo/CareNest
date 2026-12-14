package com.carenest.backend.dto.response;

import com.carenest.backend.enums.CameraStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Full monitoring profile linked to a Camera ID/Serial for Staff Camera Wall.
 * Aggregates camera serial, linked smartwatch serial, elder medical & contact details,
 * family payer contact, and latest vitals.
 */
public record CameraMonitorInfoResponse(
        String cameraId,
        String cameraSerialNumber,
        String roomName,
        CameraStatus cameraStatus,
        LocalDateTime installedAt,
        String smartwatchId,
        String smartwatchSerialNumber,
        Integer watchBatteryPercent,
        Boolean watchConnected,
        String elderId,
        String elderFullName,
        LocalDate elderDateOfBirth,
        String elderGender,
        String elderPhone,
        String homeAddress,
        String medicalHistoryNotes,
        String localEmergencyPhone,
        String relationshipWithFamily,
        String familyMemberName,
        String familyMemberPhone,
        String assignedStaffName,
        Integer latestHeartRate,
        Integer latestSpo2,
        Boolean latestVitalViolated,
        LocalDateTime latestVitalMeasuredAt) {}
