package com.carenest.backend.dto.response;

import java.time.LocalDate;

public record MedicalRecordPreviewResponse(
        String patientName,
        String cleanPatientName,
        String gender,
        LocalDate dateOfBirth,
        Integer birthYear,
        String address,
        Double spo2,
        Integer averageHeartRate,
        boolean cardiovascularHistory,
        String cardiovascularNote,
        String diagnosis,
        String extractedSummary) {
}
