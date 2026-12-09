package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record ShiftBriefingResponse(
        LocalDate date,
        WorkShift workShift,
        KpiSummary kpi,
        List<OpenAlertItem> openAlerts,
        List<EmergencyDispatchLogResponse> recentDispatches,
        List<ElderHealthItem> elderHealthList,
        List<ShiftHandoverResponse> handovers) {

    public record KpiSummary(
            int openAlertsCount,
            int resolvedTodayCount,
            int dispatched115Count,
            int falseAlarmCount,
            int deviceAttentionCount,
            int remeasureRequestedCount,
            int pendingHandoversCount,
            int acknowledgedHandoversCount) {}

    public record OpenAlertItem(
            String id,
            String elderId,
            String elderFullName,
            AlertTriggerSource triggerSource,
            AlertSeverity severity,
            AlertStatus alertStatus,
            Integer occurrenceCount,
            String assignedStaffName,
            String acknowledgedByStaffName,
            String description,
            LocalDateTime lastTriggeredAt) {}

    public record ElderHealthItem(
            String elderId,
            String fullName,
            String homeAddress,
            String guardianName,
            String guardianPhone,
            String cameraSerialNumber,
            String cameraRoomName,
            String cameraStatus,
            Integer heartRate,
            Integer spo2,
            Boolean vitalViolated,
            Integer watchBatteryPercent,
            Boolean watchConnected,
            boolean remeasureRequested,
            boolean hasOpenAlert,
            boolean needsAttention) {}
}
