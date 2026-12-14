package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record DatabaseBackupResponse(
        String id,
        String backupName,
        String backupType,
        long fileSizeBytes,
        int tableCount,
        long totalRows,
        String checksum,
        String status,
        String createdByAdminName,
        LocalDateTime restoredAt,
        LocalDateTime createdAt) {
}
