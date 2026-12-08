package com.carenest.backend.dto.response;

import com.carenest.backend.enums.MaintenanceStatus;
import com.carenest.backend.enums.ServerModule;
import java.time.LocalDateTime;

public record ServerMaintenanceResponse(
        String id,
        ServerModule serverModule,
        String actionTitle,
        MaintenanceStatus status,
        LocalDateTime performedAt,
        String technicalLog) {}
