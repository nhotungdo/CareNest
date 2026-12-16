package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.ProblemSolvingAction;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record EmergencyAlertDetailResponse(
        String id,
        AlertTriggerSource triggerSource,
        AlertSeverity severity,
        AlertStatus alertStatus,
        Boolean watchVoiceAsked,
        Boolean elderRespondedOnWatch,
        Integer occurrenceCount,
        LocalDateTime createdAt,
        LocalDateTime lastTriggeredAt,
        Boolean isSimulated,
        String description,
        String assignedStaffId,
        String assignedStaffName,
        String acknowledgedByStaffId,
        String acknowledgedByStaffName,
        ElderSummary elder,
        CameraSummary camera,
        WatchVitalSummary latestVitals,
        List<ProblemSolvingResponse> solvingHistory,
        PendingVerificationResponse activeVerification,
        List<EmergencyDispatchLogResponse> dispatchLogs,
        ProblemSolvingAction latestActionTaken) {

    public record ElderSummary(
            String id,
            String fullName,
            LocalDate dateOfBirth,
            String homeAddress,
            String medicalHistoryNotes,
            String localEmergencyPhone,
            String familyMemberName,
            String familyMemberPhone) {}

    public record CameraSummary(
            String id,
            String serialNumber,
            String roomName,
            String status) {}

    public record WatchVitalSummary(
            String smartwatchId,
            Integer batteryPercent,
            Boolean isConnected,
            Integer heartRate,
            Integer spo2,
            Boolean isViolated,
            LocalDateTime measuredAt) {}
}
