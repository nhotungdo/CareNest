package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record ElderMedicalRecordResponse(
        String id,
        String elderId,
        String storageObjectKey,
        String originalFileName,
        String fileName,
        String contentType,
        long fileSize,
        String uploadedById,
        String uploadedByRole,
        String uploadedByName,
        LocalDateTime uploadedAt,
        String title,
        boolean hasFile,
        LocalDateTime createdAt,
        String sheetObjectKey,
        Double extractedSpo2,
        Integer extractedHeartRate,
        Integer extractedPulse,
        String extractedInfoSummary) {
}
