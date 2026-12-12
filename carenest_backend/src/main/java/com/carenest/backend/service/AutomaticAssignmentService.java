package com.carenest.backend.service;

import com.carenest.backend.entity.AssignmentOffer.State;
import com.carenest.backend.entity.ServiceRequest.MatchingState;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDateTime;
import java.util.List;

public interface AutomaticAssignmentService {
    record Offer(String id, String bookingId, String serviceName, LocalDateTime startsAt, LocalDateTime endsAt,
            String caregiverName, State state, int round, LocalDateTime offeredAt, LocalDateTime expiresAt,
            LocalDateTime respondedAt, int preferencePoints, int specialtyPoints, int experiencePoints,
            double distancePoints, Double distanceKm, boolean estimatedDistance, double score) {}

    record Progress(MatchingState state, String reason, List<Offer> history) {}

    Progress progress(CustomUserDetails actor, String id);
    Progress start(CustomUserDetails actor, String id);
    List<String> due();
    List<String> readyIds();
    void startAutomatically(String id);
    void expire(String id);
    void recordFailure(String id);
    List<Offer> inbox(CustomUserDetails actor);
    Offer respond(CustomUserDetails actor, String offerId, boolean accept);
}
