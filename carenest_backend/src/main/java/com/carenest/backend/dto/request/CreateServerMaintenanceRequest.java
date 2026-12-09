package com.carenest.backend.dto.request;

import com.carenest.backend.enums.MaintenanceStatus;
import com.carenest.backend.enums.ServerModule;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateServerMaintenanceRequest(
        @NotNull ServerModule serverModule,
        @NotBlank @Size(max = 200) String actionTitle,
        MaintenanceStatus status,
        @Size(max = 2000) String technicalLog) {}
