package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.ProblemSolvingAction;
import java.time.LocalDateTime;

public record EmergencyAlertResponse(
        String id,
        String elderId,
        AlertTriggerSource triggerSource,
        AlertStatus alertStatus,
        LocalDateTime createdAt,
        AlertSeverity severity,
        String assignedStaffId,
        String assignedStaffName,
        String acknowledgedByStaffId,
        String acknowledgedByStaffName,
        Integer occurrenceCount,
        LocalDateTime lastTriggeredAt,
        Boolean isSimulated,
        String description,
        String elderFullName,
        Boolean deduplicated,
        ProblemSolvingAction latestActionTaken) {}
