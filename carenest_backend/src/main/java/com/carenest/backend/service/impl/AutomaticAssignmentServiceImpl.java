package com.carenest.backend.service.impl;

import com.carenest.backend.entity.AssignmentOffer;
import com.carenest.backend.entity.AssignmentOffer.State;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.entity.ServiceRequest.MatchingState;
import com.carenest.backend.enums.*;
import com.carenest.backend.exception.*;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AutomaticAssignmentService;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AutomaticAssignmentServiceImpl implements AutomaticAssignmentService {
    private static final int OFFER_MINUTES = 5;
    private static final String NO_CANDIDATES = "NO_ELIGIBLE_CAREGIVERS";
    private static final String EXHAUSTED = "CANDIDATES_EXHAUSTED";
    private static final String CLOSED = "BOOKING_NO_LONGER_READY";

    private final ServiceRequestRepository requests;
    private final CaregiverRepository caregivers;
    private final AssignmentOfferRepository offers;
    private final CaregiverSchedule schedule;
    private final JdbcTemplate jdbc;

    private record Coordinates(double latitude, double longitude, boolean approximate) {}

    private record Ranked(Caregiver caregiver, int preference, int specialty, int experience,
            double distancePoints, Double distanceKm, boolean approximate) {
        double score() {
            return preference + specialty + experience + distancePoints;
        }
    }

    @Override
    public Progress progress(CustomUserDetails actor, String id) {
        var request = requests.findById(id).orElseThrow(ResourceNotFoundException::new);
        requireManager(actor, request);
        return progress(request);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public Progress start(CustomUserDetails actor, String id) {
        var request = lock(id);
        requireManager(actor, request);
        if (request.getMatchingState() == MatchingState.INVITING) {
            return progress(request);
        }
        var time = now();
        if (!ready(request, time)) {
            throw new ConflictException("Booking chưa đủ điều kiện phân công.");
        }
        begin(request, time);
        return progress(request);
    }

    @Override
    public List<String> due() {
        return offers.due(State.PENDING, now(), PageRequest.of(0, 50));
    }

    @Override
    public List<String> readyIds() {
        return requests.readyForMatching(ServiceRequestStatus.FAMILY_APPROVED, MatchingState.NOT_STARTED,
                now(), PageRequest.of(0, 50));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public void startAutomatically(String id) {
        var request = lock(id);
        var time = now();
        if (request.getMatchingState() == MatchingState.NOT_STARTED && ready(request, time)) {
            begin(request, time);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public void expire(String id) {
        var request = lock(id);
        var pending = offers.findByRequest_IdAndState(id, State.PENDING);
        var time = now();
        if (pending.isPresent() && !pending.get().getExpiresAt().isAfter(time)) {
            complete(pending.get(), State.EXPIRED, time);
            advance(request, time);
        }
    }

    @Override
    public List<Offer> inbox(CustomUserDetails actor) {
        requireCaregiver(actor);
        return offers.findByCaregiver_IdAndStateAndExpiresAtAfterOrderByExpiresAt(actor.id(), State.PENDING, now())
                .stream().map(this::response).toList();
    }

    @Override
    public CaregiverJobs jobs(CustomUserDetails actor) {
        requireApprovedCaregiver(actor);
        var time = now();
        var pending = offers.findByCaregiver_IdAndStateAndExpiresAtAfterOrderByExpiresAt(actor.id(), State.PENDING, time)
                .stream().filter(offer -> ready(offer.getRequest(), time))
                .map(offer -> caregiverJob(offer.getId(), offer.getRequest(), State.PENDING, offer.getExpiresAt(), false))
                .toList();
        var scheduled = requests.findByCaregiver_IdAndStatusIn(actor.id(), List.of(ServiceRequestStatus.ASSIGNED, ServiceRequestStatus.IN_PROGRESS),
                Pageable.unpaged(org.springframework.data.domain.Sort.by("requestedTime", "id")))
                .stream().filter(request -> request.getPaidAt() != null)
                .filter(request -> request.getStatus() == ServiceRequestStatus.IN_PROGRESS
                        || request.getScheduledEnd() == null || request.getScheduledEnd().isAfter(time))
                .map(request -> caregiverJob(request.getId(), request, State.ACCEPTED, null, true))
                .toList();
        return new CaregiverJobs(pending, scheduled);
    }

    @Override
    public CaregiverJob jobOffer(CustomUserDetails actor, String offerId) {
        requireApprovedCaregiver(actor);
        return ownedJobOffer(actor, offerId);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CaregiverJob respondToJob(CustomUserDetails actor, String offerId, boolean accept) {
        requireApprovedCaregiver(actor);
        respond(actor, offerId, accept);
        return ownedJobOffer(actor, offerId);
    }

    private CaregiverJob ownedJobOffer(CustomUserDetails actor, String offerId) {
        var offer = offers.findByIdAndCaregiver_Id(offerId, actor.id()).orElseThrow(ResourceNotFoundException::new);
        var request = offer.getRequest();
        var time = now();
        var state = offer.getState();
        if (state == State.PENDING && !offer.getExpiresAt().isAfter(time)) {
            state = State.EXPIRED;
        } else if (state == State.PENDING && !ready(request, time)) {
            state = State.UNAVAILABLE;
        }
        boolean disclose = state == State.PENDING || (state == State.ACCEPTED
                && request.getStatus() == ServiceRequestStatus.ASSIGNED
                && request.getCaregiver() != null && actor.id().equals(request.getCaregiver().getId()));
        return caregiverJob(offer.getId(), request, state, offer.getExpiresAt(), disclose);
    }

    private CaregiverJob caregiverJob(String id, ServiceRequest request, State state, LocalDateTime expires,
            boolean disclose) {
        var elder = request.getElder();
        var address = request.getServiceAddress();
        var family = elder.getFamilyMember();
        String contact = family == null ? null : family.getPhone();
        if (contact == null || contact.isBlank()) contact = elder.getLocalEmergencyPhone();
        return new CaregiverJob(id, request.getServiceName(), request.getRequestedTime(), request.getScheduledEnd(),
                expires, state, request.getBookedPriceVnd(), disclose ? elder.getFullName() : null,
                disclose ? (address == null || address.isBlank() ? elder.getHomeAddress() : address) : null,
                disclose ? contact : null);
    }

    private void requireApprovedCaregiver(CustomUserDetails actor) {
        requireCaregiver(actor);
        caregivers.findByIdAndAccountStatus(actor.id(), AccountStatus.ACTIVE)
                .filter(caregiver -> caregiver.getRecruitmentStatus() == RecruitmentStatus.APPROVED)
                .orElseThrow(ForbiddenException::new);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public Offer respond(CustomUserDetails actor, String offerId, boolean accept) {
        requireCaregiver(actor);
        var request = lock(offers.ownedBookingId(offerId, actor.id())
                .orElseThrow(ResourceNotFoundException::new));
        // Recheck the offer after locking the booking. A scheduler or another response can have finished it.
        var pending = offers.findByRequest_IdAndState(request.getId(), State.PENDING);
        if (pending.isEmpty() || !pending.get().getId().equals(offerId)) {
            return response(offers.findByIdAndCaregiver_Id(offerId, actor.id())
                    .orElseThrow(ResourceNotFoundException::new));
        }
        var offer = pending.get();
        var caregiver = caregivers.findForUpdate(actor.id()).orElseThrow(ForbiddenException::new);
        var time = now();
        if (!offer.getExpiresAt().isAfter(time)) {
            complete(offer, State.EXPIRED, time);
        } else if (!accept) {
            complete(offer, State.REJECTED, time);
        } else if (ready(request, time) && eligible(caregiver, request)) {
            complete(offer, State.ACCEPTED, time);
            request.setCaregiver(caregiver);
            request.setStatus(ServiceRequestStatus.ASSIGNED);
            request.setAssignedAt(time);
            request.setMatchingState(MatchingState.CONFIRMED);
            request.setMatchingReason(null);
            return response(offer);
        } else {
            complete(offer, State.UNAVAILABLE, time);
        }
        advance(request, time);
        return response(offer);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public void recordFailure(String id) {
        var request = lock(id);
        if (request.getMatchingState() != MatchingState.NOT_STARTED
                && request.getMatchingState() != MatchingState.INVITING) {
            return;
        }
        request.setMatchingFailures(request.getMatchingFailures() + 1);
        request.setMatchingReason("TECHNICAL_ERROR");
        if (request.getMatchingFailures() >= 3) {
            offers.findByRequest_IdAndState(id, State.PENDING)
                    .ifPresent(offer -> complete(offer, State.UNAVAILABLE, now()));
            needsManager(request, "TECHNICAL_ERROR");
        }
    }

    private void begin(ServiceRequest request, LocalDateTime time) {
        request.setMatchingFailures(0);
        if (request.getServiceAddress() == null || request.getServiceAddress().isBlank()) {
            request.setServiceAddress(request.getElder().getHomeAddress());
        }
        request.setMatchingRound(request.getMatchingRound() + 1);
        advance(request, time);
    }

    private void advance(ServiceRequest request, LocalDateTime time) {
        if (!ready(request, time)) {
            needsManager(request, CLOSED);
            return;
        }
        var attempted = new HashSet<String>();
        for (var offer : offers.findByRequest_IdOrderByOfferedAtAscIdAsc(request.getId())) {
            if (offer.getRound() == request.getMatchingRound()) {
                attempted.add(offer.getCaregiver().getId());
            }
        }
        Map<String, Coordinates> coordinates = new HashMap<>();
        var destination = locate(request.getServiceAddress(), coordinates);
        var best = caregivers.findByRecruitmentStatus(RecruitmentStatus.APPROVED, Pageable.unpaged()).stream()
                .filter(c -> !attempted.contains(c.getId()) && eligible(c, request))
                .map(c -> rank(c, request, destination, coordinates))
                .min(Comparator.comparingDouble(Ranked::score).reversed()
                        .thenComparing(Ranked::distanceKm, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(r -> r.caregiver().getId()));
        if (best.isEmpty()) {
            needsManager(request, attempted.isEmpty() ? NO_CANDIDATES : EXHAUSTED);
            return;
        }
        var winner = best.get();
        var offer = new AssignmentOffer();
        offer.setRequest(request);
        offer.setCaregiver(winner.caregiver());
        offer.setRound(request.getMatchingRound());
        offer.setState(State.PENDING);
        offer.setOfferedAt(time);
        var expiration = time.plusMinutes(OFFER_MINUTES);
        offer.setExpiresAt(expiration.isBefore(request.getRequestedTime()) ? expiration : request.getRequestedTime());
        offer.setPreferencePoints(winner.preference());
        offer.setSpecialtyPoints(winner.specialty());
        offer.setExperiencePoints(winner.experience());
        offer.setDistancePoints(winner.distancePoints());
        offer.setDistanceKm(winner.distanceKm());
        offer.setEstimatedDistance(winner.approximate());
        offers.save(offer);
        request.setMatchingState(MatchingState.INVITING);
        request.setMatchingFailures(0);
        request.setMatchingReason(null);
    }

    private Ranked rank(Caregiver caregiver, ServiceRequest request, Coordinates destination,
            Map<String, Coordinates> locations) {
        var service = request.getCatalogService();
        var origin = locate(caregiver.getRegistrationWorkAddress(), locations);
        Double km = origin == null || destination == null ? null
                : distanceKm(origin.latitude(), origin.longitude(), destination.latitude(), destination.longitude());
        boolean preference = contains(caregiver.getDesiredJobs(), service.getCode())
                || (service.getPreferredJob() != null && contains(caregiver.getDesiredJobs(), service.getPreferredJob().name()));
        int specialty = service.getServiceGroup() != null
                && contains(caregiver.getSpecialtyGroups(), service.getServiceGroup().name()) ? 25 : 0;
        int years = caregiver.getExperienceYears() == null ? 0 : caregiver.getExperienceYears();
        return new Ranked(caregiver, preference ? 40 : 0, specialty, Math.clamp(years, 0, 5) * 2,
                distancePoints(km), km, km != null && (origin.approximate() || destination.approximate()));
    }

    private Coordinates locate(String address, Map<String, Coordinates> cache) {
        String full = address == null ? "" : address.strip();
        for (String key = full; !key.isBlank();) {
            if (!cache.containsKey(key)) {
                var found = jdbc.query("""
                        select latitude, longitude, approximate
                        from matching_locations where address_key = ?
                        """, (row, index) -> new Coordinates(row.getDouble(1), row.getDouble(2), row.getBoolean(3)), key);
                cache.put(key, found.isEmpty() ? null : found.getFirst());
            }
            var point = cache.get(key);
            if (point != null) {
                return key.equals(full) ? point : new Coordinates(point.latitude(), point.longitude(), true);
            }
            int comma = key.indexOf(',');
            key = comma < 0 ? "" : key.substring(comma + 1).strip();
        }
        return null;
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double lat = Math.toRadians(lat2 - lat1);
        double lon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(lat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(lon / 2), 2);
        return 6371 * 2 * Math.asin(Math.sqrt(Math.clamp(a, 0, 1)));
    }

    static double distancePoints(Double distanceKm) {
        return distanceKm == null ? 0 : 25 * Math.max(0, 1 - distanceKm / 10);
    }

    private boolean eligible(Caregiver caregiver, ServiceRequest request) {
        return caregiver.getAccountStatus() == AccountStatus.ACTIVE
                && caregiver.getRecruitmentStatus() == RecruitmentStatus.APPROVED
                && schedule.available(caregiver.getId(), request.getRequestedTime(), request.getScheduledEnd());
    }

    private boolean ready(ServiceRequest request, LocalDateTime time) {
        return request.getStatus() == ServiceRequestStatus.FAMILY_APPROVED && request.getCaregiver() == null
                && request.getManager() != null && request.getElder().getManagedByManager() != null
                && request.getManager().getId().equals(request.getElder().getManagedByManager().getId())
                && request.getPaidAt() != null && request.getCatalogService() != null
                && request.getBookedPriceVnd() != null && request.getBookedPriceVnd() >= 0
                && request.getRequestedTime().isAfter(time) && request.getScheduledEnd() != null
                && request.getScheduledEnd().isAfter(request.getRequestedTime());
    }

    private boolean contains(JsonNode values, String expected) {
        if (values == null || !values.isArray()) {
            return false;
        }
        for (JsonNode entry : values) {
            if (entry.isTextual() && expected.equalsIgnoreCase(entry.asText().strip())) {
                return true;
            }
        }
        return false;
    }

    private void complete(AssignmentOffer offer, State state, LocalDateTime time) {
        offer.setState(state);
        offer.setRespondedAt(time);
    }

    private void needsManager(ServiceRequest request, String reason) {
        request.setMatchingState(MatchingState.NEEDS_MANAGER);
        request.setMatchingReason(reason);
    }

    private Progress progress(ServiceRequest request) {
        return new Progress(request.getMatchingState(), request.getMatchingReason(),
                offers.findByRequest_IdOrderByOfferedAtAscIdAsc(request.getId()).stream().map(this::response).toList());
    }

    private Offer response(AssignmentOffer offer) {
        var request = offer.getRequest();
        return new Offer(offer.getId(), request.getId(), request.getServiceName(), request.getRequestedTime(),
                request.getScheduledEnd(), offer.getCaregiver().getFullName(), offer.getState(), offer.getRound(),
                offer.getOfferedAt(), offer.getExpiresAt(), offer.getRespondedAt(), offer.getPreferencePoints(),
                offer.getSpecialtyPoints(), offer.getExperiencePoints(), offer.getDistancePoints(), offer.getDistanceKm(),
                offer.isEstimatedDistance(), offer.getPreferencePoints() + offer.getSpecialtyPoints()
                        + offer.getExperiencePoints() + offer.getDistancePoints());
    }

    private ServiceRequest lock(String id) {
        return requests.findForAssignment(id).orElseThrow(ResourceNotFoundException::new);
    }

    private void requireManager(CustomUserDetails actor, ServiceRequest request) {
        if (actor == null || actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        if (request.getManager() == null || request.getElder().getManagedByManager() == null
                || !actor.id().equals(request.getManager().getId())
                || !actor.id().equals(request.getElder().getManagedByManager().getId())) {
            throw new ResourceNotFoundException();
        }
    }

    private void requireCaregiver(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.CAREGIVER) {
            throw new ForbiddenException();
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(CaregiverSchedule.WORK_ZONE).withNano(0);
    }
}
