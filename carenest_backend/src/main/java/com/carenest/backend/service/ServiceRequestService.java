package com.carenest.backend.service;

import java.time.LocalDateTime;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServiceRequestResponse;
import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.security.CustomUserDetails;

public interface ServiceRequestService {
    enum Decision { APPROVE, REJECT }

    record Draft(String id, String elderName, String serviceName, java.time.LocalDateTime requestedTime,
            com.carenest.backend.enums.ServiceRequestStatus status, long version, String rejectionReason,
            java.time.LocalDateTime decidedAt, Long priceVnd, Integer durationMinutes,
            BookingPaymentMethod paymentMethod) {
        public Draft(String id, String elderName, String serviceName, java.time.LocalDateTime requestedTime,
                com.carenest.backend.enums.ServiceRequestStatus status, long version, String rejectionReason,
                java.time.LocalDateTime decidedAt, Long priceVnd, Integer durationMinutes) {
            this(id, elderName, serviceName, requestedTime, status, version, rejectionReason, decidedAt,
                    priceVnd, durationMinutes, BookingPaymentMethod.PAY_NOW);
        }
    }

    record RejectionNotice(
            String id,
            String serviceName,
            String reason,
            String noticeType,
            String title,
            String voicePromptText,
            String audioBase64) {
        public RejectionNotice(String id, String serviceName, String reason) {
            this(id, serviceName, reason, "FAMILY_REJECTED", "Gia đình đã từ chối", null, "");
        }
    }

    Draft detail(CustomUserDetails actor, String id);
    default Draft decide(CustomUserDetails actor, String id, long version, Decision decision, String reason) {
        return decide(actor, id, version, decision, reason, null);
    }

    Draft decide(CustomUserDetails actor, String id, long version, Decision decision, String reason,
            LocalDateTime startsAt);
    java.util.List<RejectionNotice> rejections(CustomUserDetails actor);
    void acknowledgeRejection(CustomUserDetails actor, String id);
    default void acknowledgeRejection(CustomUserDetails actor, String id, String noticeType) {
        acknowledgeRejection(actor, id);
    }

    PageResponse<ServiceRequestResponse> list(CustomUserDetails actor, int page, int size, boolean pendingFirst);
}
