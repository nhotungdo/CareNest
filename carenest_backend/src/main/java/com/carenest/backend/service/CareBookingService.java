package com.carenest.backend.service;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.entity.BookingPaymentAttempt.Status;
import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.security.CustomUserDetails;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

public interface CareBookingService {
    Duration MINIMUM_BOOKING_NOTICE = Duration.ofHours(2);
    enum DemoOutcome { SUCCESS, FAILURE }

    record Paid(String bookingId) {}
    record ReadyForMatching(String bookingId) {}

    record ServiceOption(String id, String name, int durationMinutes, long priceVnd) {}
    record Confirmation(String catalogServiceId, long version, long priceVnd, int durationMinutes,
            LocalDateTime startsAt, String address, LocationPoint servicePoint,
            BookingPaymentMethod paymentMethod) {
        public Confirmation(String catalogServiceId, long version, long priceVnd, int durationMinutes,
                LocalDateTime startsAt, String address, LocationPoint servicePoint) {
            this(catalogServiceId, version, priceVnd, durationMinutes, startsAt, address, servicePoint, null);
        }
    }
    record Payment(String id, Status status, long amountVnd, LocalDateTime expiresAt) {}
    record Booking(String id, long version, String serviceName, String elderName, String catalogServiceId,
            LocalDateTime startsAt, LocalDateTime endsAt, String address, Long priceVnd, LocalDateTime paidAt,
            boolean confirmed, boolean demoEnabled, Payment payment, ServiceOption service,
            String matchingState, LocalDateTime matchingWarnedAt,
            LocalDateTime checkedInAt, LocalDateTime checkedOutAt, boolean reviewable, JsonNode careReport,
            String careProgress, LocationPoint servicePoint, BookingPaymentMethod paymentMethod,
            boolean paymentLocked, boolean paymentLockedByOther, String paymentLockedByName,
            LocalDateTime paymentLockExpiresAt) {
        public Booking(String id, long version, String serviceName, String elderName, String catalogServiceId,
                LocalDateTime startsAt, LocalDateTime endsAt, String address, Long priceVnd, LocalDateTime paidAt,
                boolean confirmed, boolean demoEnabled, Payment payment, ServiceOption service,
                String matchingState, LocalDateTime matchingWarnedAt,
                LocalDateTime checkedInAt, LocalDateTime checkedOutAt, boolean reviewable, JsonNode careReport,
                String careProgress, LocationPoint servicePoint, BookingPaymentMethod paymentMethod) {
            this(id, version, serviceName, elderName, catalogServiceId, startsAt, endsAt, address, priceVnd, paidAt,
                    confirmed, demoEnabled, payment, service, matchingState, matchingWarnedAt, checkedInAt,
                    checkedOutAt, reviewable, careReport, careProgress, servicePoint, paymentMethod,
                    false, false, null, null);
        }

        public Booking(String id, long version, String serviceName, String elderName, String catalogServiceId,
                LocalDateTime startsAt, LocalDateTime endsAt, String address, Long priceVnd, LocalDateTime paidAt,
                boolean confirmed, boolean demoEnabled, Payment payment, ServiceOption service,
                String matchingState, LocalDateTime matchingWarnedAt,
                LocalDateTime checkedInAt, LocalDateTime checkedOutAt, boolean reviewable, JsonNode careReport,
                String careProgress, LocationPoint servicePoint) {
            this(id, version, serviceName, elderName, catalogServiceId, startsAt, endsAt, address, priceVnd, paidAt,
                    confirmed, demoEnabled, payment, service, matchingState, matchingWarnedAt, checkedInAt,
                    checkedOutAt, reviewable, careReport, careProgress, servicePoint, BookingPaymentMethod.PAY_NOW,
                    false, false, null, null);
        }
    }

    record MatchingNotice(String bookingId, String serviceName, LocalDateTime startsAt,
            LocalDateTime warnedAt, LocalDateTime failedAt) {}

    List<MatchingNotice> matchingNotices(CustomUserDetails actor);
    List<ServiceOption> catalog(CustomUserDetails actor);
    Booking read(CustomUserDetails actor, String id);
    default Booking read(CustomUserDetails actor, String id, String paymentDeviceId) {
        return read(actor, id);
    }
    Booking confirm(CustomUserDetails actor, String id, Confirmation input);
    default Booking confirm(CustomUserDetails actor, String id, Confirmation input, String paymentDeviceId) {
        return confirm(actor, id, input);
    }
    Booking create(CustomUserDetails actor, String elderId, Confirmation input);
    default Booking create(CustomUserDetails actor, String elderId, Confirmation input, String paymentDeviceId) {
        return create(actor, elderId, input);
    }
    Booking retry(CustomUserDetails actor, String id);
    default Booking retry(CustomUserDetails actor, String id, String paymentDeviceId) {
        return retry(actor, id);
    }
    Booking resolveDemo(CustomUserDetails actor, String id, String attemptId, DemoOutcome outcome);
    default Booking resolveDemo(CustomUserDetails actor, String id, String attemptId, DemoOutcome outcome,
            String paymentDeviceId) {
        return resolveDemo(actor, id, attemptId, outcome);
    }
}
