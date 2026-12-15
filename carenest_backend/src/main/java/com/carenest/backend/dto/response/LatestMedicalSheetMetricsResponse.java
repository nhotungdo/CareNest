package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record LatestMedicalSheetMetricsResponse(
        String recordId,
        String elderId,
        String originalFileName,
        String sheetObjectKey,
        LocalDateTime uploadedAt,
        Double spo2,
        Integer heartRate,
        Integer averageHeartRate,
        String patientName,
        String diagnosis,
        Boolean cardiovascularHistory,
        String cardiovascularNote,
        Integer suggestedMinHeartRate,
        Integer suggestedMaxHeartRate,
        Integer suggestedMinSpo2,
        boolean smartwatchSynced) {
}
