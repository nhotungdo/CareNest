package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WebsiteSettingRequest(
        @NotBlank @Size(max = 160) String siteName,
        @NotBlank @Size(max = 60) String languageTz,
        boolean maintenanceMode,
        boolean autoRefresh,
        boolean fallAlertPush,
        boolean familyParallelAlert,
        boolean autoDispatchCaregiver,
        @NotBlank @Size(max = 40) String aiConfidenceThreshold,
        boolean twoFactorRequired,
        boolean cameraAccessAudit,
        @Size(max = 1000) String announcementBanner) {
}
