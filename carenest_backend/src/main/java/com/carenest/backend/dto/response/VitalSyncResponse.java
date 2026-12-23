package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record VitalSyncResponse(
        VitalRecordResponse vitalRecord,
        Boolean isViolated,
        Boolean alertTriggered,
        String emergencyAlertId,
        Integer batteryPercent,
        LocalDateTime syncedAt,
        String triageLevel,
        Boolean deduplicated) {

    public VitalSyncResponse(
            VitalRecordResponse vitalRecord,
            Boolean isViolated,
            Boolean alertTriggered,
            String emergencyAlertId,
            Integer batteryPercent,
            LocalDateTime syncedAt) {
        this(vitalRecord, isViolated, alertTriggered, emergencyAlertId, batteryPercent, syncedAt, null, false);
    }
}
