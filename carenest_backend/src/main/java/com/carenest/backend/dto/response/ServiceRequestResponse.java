package com.carenest.backend.dto.response;

import com.carenest.backend.enums.BookingPaymentMethod;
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
        BookingPaymentMethod paymentMethod,
        boolean awaitingPayment) {
    public ServiceRequestResponse(
            String id,
            String serviceName,
            LocalDateTime requestedTime,
            ServiceRequestStatus status,
            String elderName,
            String caregiverName,
            String familyMemberName,
            Long priceVnd,
            Integer durationMinutes,
            String elderId) {
        this(id, serviceName, requestedTime, status, elderName, caregiverName, familyMemberName,
                priceVnd, durationMinutes, elderId, BookingPaymentMethod.PAY_NOW, false);
    }

    public ServiceRequestResponse(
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
            BookingPaymentMethod paymentMethod) {
        this(id, serviceName, requestedTime, status, elderName, caregiverName, familyMemberName,
                priceVnd, durationMinutes, elderId, paymentMethod, false);
    }
}
