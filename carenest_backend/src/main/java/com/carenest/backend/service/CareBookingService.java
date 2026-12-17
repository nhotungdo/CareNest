package com.carenest.backend.service;

import com.carenest.backend.entity.BookingPaymentAttempt.Status;
import com.carenest.backend.security.CustomUserDetails;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.List;

public interface CareBookingService {
    enum DemoOutcome { SUCCESS, FAILURE }

    record Paid(String bookingId) {}

    record ServiceOption(String id, String name, int durationMinutes, long priceVnd) {}
    record Confirmation(String catalogServiceId, long version, long priceVnd, int durationMinutes,
            LocalDateTime startsAt, String address) {}
    record Payment(String id, Status status, long amountVnd, LocalDateTime expiresAt) {}
    record Booking(String id, long version, String serviceName, String elderName, String catalogServiceId,
            LocalDateTime startsAt, LocalDateTime endsAt, String address, Long priceVnd, LocalDateTime paidAt,
            boolean confirmed, boolean demoEnabled, Payment payment, ServiceOption service,
            String matchingState, LocalDateTime matchingWarnedAt,
            LocalDateTime checkedInAt, LocalDateTime checkedOutAt, boolean reviewable, JsonNode careReport) {}

    record MatchingNotice(String bookingId, String serviceName, LocalDateTime startsAt,
            LocalDateTime warnedAt, LocalDateTime failedAt) {}

    List<MatchingNotice> matchingNotices(CustomUserDetails actor);
    List<ServiceOption> catalog(CustomUserDetails actor);
    Booking read(CustomUserDetails actor, String id);
    Booking confirm(CustomUserDetails actor, String id, Confirmation input);
    Booking create(CustomUserDetails actor, String elderId, Confirmation input);
    Booking retry(CustomUserDetails actor, String id);
    Booking resolveDemo(CustomUserDetails actor, String id, String attemptId, DemoOutcome outcome);
}
