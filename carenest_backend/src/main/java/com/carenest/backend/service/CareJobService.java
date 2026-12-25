package com.carenest.backend.service;

import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.security.CustomUserDetails;
import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.time.Instant;

public interface CareJobService {
    enum Physical { STABLE, TIRED, ABNORMAL, NOT_ASSESSED }
    enum Mental { HAPPY, NORMAL, ANXIOUS, SAD, NOT_ASSESSED }
    enum Timing { EARLY, ON_TIME, LATE }

    record CheckIn(@Size(max = 500) String reason, CheckInLocation location) {}
    record CheckInLocation(Double latitude, Double longitude, Double accuracyMeters, Instant capturedAt) {}
    record Progress(@NotBlank @Size(max = 1000) String notes) {}
    record Checkout(@NotNull Physical physical, @NotNull Mental mental,
            @NotBlank @Size(max = 1000) String summary, @NotNull Boolean incident,
            @Size(max = 1000) String incidentDescription, @Size(max = 500) String familyNotes,
            @JsonAlias("earlyReason") @Size(max = 10000) String reason) {}

    record Job(String id, String elderName, String caregiverName, ServiceRequestStatus status,
            LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime serverTime,
            LocalDateTime checkedInAt, String checkInCategory, String progress,
            LocalDateTime checkedOutAt, String checkOutCategory, JsonNode careReport,
            Long bookedPriceVnd, Long platformFeeVnd, Long caregiverPayoutVnd, LocalDateTime payoutSettledAt,
            BookingPaymentMethod paymentMethod, LocalDateTime paidAt) {
        public Job(String id, String elderName, String caregiverName, ServiceRequestStatus status,
                LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime serverTime,
                LocalDateTime checkedInAt, String checkInCategory, String progress,
                LocalDateTime checkedOutAt, String checkOutCategory, JsonNode careReport) {
            this(id, elderName, caregiverName, status, startsAt, endsAt, serverTime, checkedInAt, checkInCategory,
                    progress, checkedOutAt, checkOutCategory, careReport, null, null, null, null,
                    BookingPaymentMethod.PAY_NOW, null);
        }

        public Job(String id, String elderName, String caregiverName, ServiceRequestStatus status,
                LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime serverTime,
                LocalDateTime checkedInAt, String checkInCategory, String progress,
                LocalDateTime checkedOutAt, String checkOutCategory, JsonNode careReport,
                Long bookedPriceVnd, Long platformFeeVnd, Long caregiverPayoutVnd, LocalDateTime payoutSettledAt) {
            this(id, elderName, caregiverName, status, startsAt, endsAt, serverTime, checkedInAt, checkInCategory,
                    progress, checkedOutAt, checkOutCategory, careReport, bookedPriceVnd, platformFeeVnd,
                    caregiverPayoutVnd, payoutSettledAt, BookingPaymentMethod.PAY_NOW, null);
        }
    }

    Job read(CustomUserDetails actor, String id);
    Job checkIn(CustomUserDetails actor, String id, CheckIn input);
    Job progress(CustomUserDetails actor, String id, Progress input);
    Job checkout(CustomUserDetails actor, String id, Checkout input);
    Job confirmPayment(CustomUserDetails actor, String id);
}
