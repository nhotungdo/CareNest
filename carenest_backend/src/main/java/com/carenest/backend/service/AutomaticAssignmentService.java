package com.carenest.backend.service;

import com.carenest.backend.entity.AssignmentOffer.State;
import com.carenest.backend.entity.ServiceRequest.MatchingState;
import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDateTime;
import java.util.List;

public interface AutomaticAssignmentService {
    record Offer(String id, String bookingId, String serviceName, LocalDateTime startsAt, LocalDateTime endsAt,
            String caregiverName, State state, int round, LocalDateTime offeredAt, LocalDateTime expiresAt,
            LocalDateTime respondedAt, int preferencePoints, int specialtyPoints, int experiencePoints,
            double distancePoints, Double distanceKm, boolean estimatedDistance, double score) {}

    record Progress(MatchingState state, String reason, List<Offer> history) {}
    record CaregiverJob(String id, String serviceName, LocalDateTime startsAt, LocalDateTime endsAt,
            LocalDateTime expiresAt, State state, Long priceVnd, String elderName,
            String address, String contactPhone, Long platformFeeVnd, Long caregiverPayoutVnd,
            Integer commissionPercent, BookingPaymentMethod paymentMethod,
            LocalDateTime paidAt, LocalDateTime payoutSettledAt, ServiceRequestStatus status) {
        public CaregiverJob(String id, String serviceName, LocalDateTime startsAt, LocalDateTime endsAt,
                LocalDateTime expiresAt, State state, Long priceVnd, String elderName,
                String address, String contactPhone) {
            this(id, serviceName, startsAt, endsAt, expiresAt, state, priceVnd, elderName, address, contactPhone,
                    null, null, null, BookingPaymentMethod.PAY_NOW, null, null, null);
        }

        public CaregiverJob(String id, String serviceName, LocalDateTime startsAt, LocalDateTime endsAt,
                LocalDateTime expiresAt, State state, Long priceVnd, String elderName,
                String address, String contactPhone, Long platformFeeVnd, Long caregiverPayoutVnd,
                Integer commissionPercent) {
            this(id, serviceName, startsAt, endsAt, expiresAt, state, priceVnd, elderName, address, contactPhone,
                    platformFeeVnd, caregiverPayoutVnd, commissionPercent, BookingPaymentMethod.PAY_NOW, null, null, null);
        }
    }
    record CaregiverJobs(List<CaregiverJob> offers, List<CaregiverJob> scheduled) {}

    Progress progress(CustomUserDetails actor, String id);
    Progress start(CustomUserDetails actor, String id);
    List<String> due();
    void process(String id);
    void recordFailure(String id);
    List<Offer> inbox(CustomUserDetails actor);
    Offer respond(CustomUserDetails actor, String offerId, boolean accept);
    CaregiverJobs jobs(CustomUserDetails actor);
    CaregiverJob jobOffer(CustomUserDetails actor, String offerId);
    CaregiverJob respondToJob(CustomUserDetails actor, String offerId, boolean accept);
}
