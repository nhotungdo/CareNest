package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import java.time.LocalDateTime;

public record EmergencyAlertResponse(
        String id,
        String elderId,
        AlertTriggerSource triggerSource,
        AlertStatus alertStatus,
        LocalDateTime createdAt) {}
