package com.carenest.backend.dto.response;

import com.carenest.backend.enums.ServiceRequestStatus;
import java.time.LocalDateTime;

public record ServiceRequestResponse(
        String id,
        String serviceName,
        LocalDateTime requestedTime,
        ServiceRequestStatus status,
        String elderName,
        String caregiverName,
        String familyMemberName,
        Long priceVnd,
        Integer durationMinutes,
        String elderId,
        boolean awaitingPayment) {}
