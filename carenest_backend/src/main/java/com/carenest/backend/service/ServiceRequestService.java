package com.carenest.backend.service;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServiceRequestResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ServiceRequestService {
    enum Decision { APPROVE, REJECT }

    record Draft(String id, String elderName, String serviceName, java.time.LocalDateTime requestedTime,
            com.carenest.backend.enums.ServiceRequestStatus status, long version, String rejectionReason,
            java.time.LocalDateTime decidedAt, Long priceVnd, Integer durationMinutes, boolean reviewable) {}

    record RejectionNotice(String id, String serviceName, String reason) {}

    Draft detail(CustomUserDetails actor, String id);
    Draft decide(CustomUserDetails actor, String id, long version, Decision decision, String reason);
    java.util.List<RejectionNotice> rejections(CustomUserDetails actor);
    void acknowledgeRejection(CustomUserDetails actor, String id);

    PageResponse<ServiceRequestResponse> list(CustomUserDetails actor, int page, int size);
}
