package com.carenest.backend.dto.response;

import java.time.LocalDateTime;

public record WebsiteSettingResponse(
        String id,
        String siteName,
        String languageTz,
        boolean maintenanceMode,
        boolean autoRefresh,
        boolean fallAlertPush,
        boolean familyParallelAlert,
        boolean autoDispatchCaregiver,
        String aiConfidenceThreshold,
        boolean twoFactorRequired,
        boolean cameraAccessAudit,
        String announcementBanner,
        String updatedByAdminName,
        LocalDateTime updatedAt) {
}
