package com.carenest.backend.service.impl;

import com.carenest.backend.entity.AssignmentOffer;
import com.carenest.backend.entity.AssignmentOffer.State;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.entity.ServiceRequest.MatchingState;
import com.carenest.backend.enums.*;
import com.carenest.backend.exception.*;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AutomaticAssignmentService;
import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AutomaticAssignmentServiceImpl implements AutomaticAssignmentService {
    private static final int[] RADII_KM = {3, 5, 10, 15};
    private static final int[] NEAR_MINUTES = {5, 5, 10, 10};
    private static final int[] ADVANCE_MINUTES = {10, 15, 20, 30};
    private static final List<MatchingState> ACTIVE_STATES = List.of(MatchingState.NOT_STARTED,
            MatchingState.INVITING, MatchingState.RETRY_WAIT, MatchingState.NEEDS_MANAGER);
    private static final String NO_CANDIDATES = "NO_ELIGIBLE_CAREGIVERS";
    private static final String EXHAUSTED = "CANDIDATES_EXHAUSTED";
    private static final String CLOSED = "BOOKING_NO_LONGER_READY";

    private final ServiceRequestRepository requests;
    private final CaregiverRepository caregivers;
    private final AssignmentOfferRepository offers;
    private final CaregiverSchedule schedule;
    private final JdbcTemplate jdbc;
    private final CareLocationStore careLocations;

    @Autowired(required = false)
    private GeminiClient geminiClient;

    @Autowired(required = false)
    private com.carenest.backend.service.CaregiverWalletService walletService;

    public void setGeminiClient(GeminiClient geminiClient) {
        this.geminiClient = geminiClient;
    }

    public void setWalletService(com.carenest.backend.service.CaregiverWalletService walletService) {
        this.walletService = walletService;
    }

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
        if (request.getMatchingState() == MatchingState.MATCHING_FAILED) {
            return progress(request);
        }
        var time = now();
        if (!ready(request)) {
            throw new ConflictException("Booking chưa đủ điều kiện phân công.");
        }
        process(request, time);
        return progress(request);
    }

    @Override
    public List<String> due() {
        var time = now();
        return requests.dueForMatching(ServiceRequestStatus.FAMILY_APPROVED, ACTIVE_STATES,
                time, time.plusHours(1), PageRequest.of(0, 50));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    @Override
    public void process(String id) {
        process(lock(id), now());
    }

    private void process(ServiceRequest request, LocalDateTime time) {
        if (!ACTIVE_STATES.contains(request.getMatchingState()) || request.getCaregiver() != null
                || request.getStatus() != ServiceRequestStatus.FAMILY_APPROVED) {
            return;
        }
        if (!time.isBefore(deadline(request))) {
            fail(request, time);
            return;
        }
        if (!nearBooking(request)) {
            request.setMatchingWarningDueAt(request.getRequestedTime().minusHours(12));
            if (!time.isBefore(request.getMatchingWarningDueAt())) {
                warnFamily(request, time);
            }
        }
        if (request.getMatchingNextAt() != null && time.isBefore(request.getMatchingNextAt())) {
            return;
        }
        if (!ready(request)) {
            pauseForManager(request, time, CLOSED);
            return;
        }
        closePending(request, State.EXPIRED, time);
        if (request.getMatchingState() != MatchingState.INVITING) {
            request.setMatchingStage(0);
        }
        advance(request, time);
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
                .stream().filter(offer -> ready(offer.getRequest()))
                .map(offer -> caregiverJob(offer.getId(), offer.getRequest(), State.PENDING, offer.getExpiresAt(), false))
                .toList();
        var scheduled = requests.findByCaregiver_IdAndStatusIn(actor.id(),
                List.of(ServiceRequestStatus.ASSIGNED, ServiceRequestStatus.IN_PROGRESS,
                        ServiceRequestStatus.COMPLETED),
                Pageable.unpaged(org.springframework.data.domain.Sort.by("requestedTime", "id")))
                .stream()
                .filter(request -> (request.getStatus() != ServiceRequestStatus.COMPLETED
                        && request.isPaymentReady())
                        || (request.getStatus() == ServiceRequestStatus.COMPLETED
                                && request.getPaymentMethod() == BookingPaymentMethod.PAY_LATER
                                && request.getPayoutSettledAt() == null))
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
        } else if (state == State.PENDING && !ready(request)) {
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
        var family = request.getFamilyMember();
        String contact = family == null ? null : family.getPhone();
        if (contact == null || contact.isBlank()) contact = elder.getLocalEmergencyPhone();
        Long price = request.getBookedPriceVnd();
        Long fee = request.getPlatformFeeVnd();
        Long payout = request.getCaregiverPayoutVnd();
        Integer pct = null;
        if (price != null && price > 0) {
            if (fee == null || payout == null) {
                if (walletService != null) {
                    var split = walletService.calculateSplit(price);
                    fee = split.platformFeeVnd();
                    payout = split.caregiverNetVnd();
                    pct = split.commissionPercent();
                } else {
                    fee = Math.round(price * 0.10);
                    payout = Math.max(0L, price - fee);
                    pct = 10;
                }
            } else {
                pct = (int) Math.round((fee * 100.0) / price);
            }
        }
        return new CaregiverJob(id, request.getServiceName(), request.getRequestedTime(), request.getScheduledEnd(),
                expires, state, price, disclose ? elder.getFullName() : null,
                disclose ? (address == null || address.isBlank() ? elder.getHomeAddress() : address) : null,
                disclose ? contact : null, fee, payout, pct,
                request.getPaymentMethod() != null ? request.getPaymentMethod() : BookingPaymentMethod.PAY_NOW,
                request.getPaidAt(), request.getPayoutSettledAt(), request.getStatus());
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
        var offer = offers.findByIdAndCaregiver_Id(offerId, actor.id()).orElseThrow(ResourceNotFoundException::new);
        if (offer.getState() != State.PENDING) {
            return response(offer);
        }
        // Reading the time after taking the caregiver lock prevents acceptance after the deadline.
        var caregiver = accept ? caregivers.findForUpdate(actor.id()).orElseThrow(ForbiddenException::new) : null;
        var time = now();
        if (!time.isBefore(deadline(request))) {
            fail(request, time);
        } else if (!time.isBefore(offer.getExpiresAt())) {
            process(request, time);
        } else if (accept && ready(request) && request.isDirectPayment()
                && safeWalletBalance(caregiver) < estimatePlatformFee(request)) {
            long requiredFee = estimatePlatformFee(request);
            throw new ConflictException(String.format(
                    "Đơn thanh toán trực tiếp cần ví có tối thiểu %,dđ để khấu trừ hoa hồng sau khi hoàn thành ca.",
                    requiredFee).replace(',', '.'));
        } else if (accept && ready(request) && !hasRequiredWalletBalance(caregiver) && !withinRestrictedDailyCap(caregiver, request)) {
            long minWallet = requiredMinWalletVnd();
            int dailyLimit = restrictedDailyJobLimit();
            if (dailyLimit <= 0) {
                throw new ConflictException(String.format(
                        "Ví của bạn đang dưới mức tối thiểu %,dđ. Vui lòng nạp thêm để nhận đơn.",
                        minWallet).replace(',', '.'));
            }
            throw new ConflictException(String.format(
                    "Ví dưới mức tối thiểu %,dđ chỉ được nhận tối đa %d đơn/ngày. Hãy nạp thêm vào ví để nhận không giới hạn.",
                    minWallet, dailyLimit).replace(',', '.'));
        } else if (accept && ready(request) && eligible(caregiver, request)) {
            complete(offer, State.ACCEPTED, time);
            closePending(request, State.UNAVAILABLE, time);
            request.setCaregiver(caregiver);
            request.setStatus(ServiceRequestStatus.ASSIGNED);
            request.setAssignedAt(time);
            request.setMatchingState(MatchingState.CONFIRMED);
            request.setMatchingReason(null);
            request.setMatchingNextAt(null);
            request.setWatchRejectionSeenAt(null);
            recordCaregiverAssignedNotification(request, caregiver, time);
        } else {
            complete(offer, accept ? State.UNAVAILABLE : State.REJECTED, time);
            if (pending(request).isEmpty()) {
                request.setMatchingNextAt(time);
                process(request, time);
            }
        }
        return response(offer);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    @Override
    public void recordFailure(String id) {
        var request = lock(id);
        if (!ACTIVE_STATES.contains(request.getMatchingState())
                || request.getStatus() != ServiceRequestStatus.FAMILY_APPROVED || request.getCaregiver() != null) {
            return;
        }
        var time = now();
        if (!time.isBefore(deadline(request))) {
            fail(request, time);
            return;
        }
        request.setMatchingFailures(request.getMatchingFailures() + 1);
        request.setMatchingReason("TECHNICAL_ERROR");
        if (request.getMatchingFailures() >= 3) {
            pauseForManager(request, time, "TECHNICAL_ERROR");
        }
    }

    private void advance(ServiceRequest request, LocalDateTime time) {
        if (request.getServiceAddress() == null || request.getServiceAddress().isBlank()) {
            request.setServiceAddress(request.getElder().getHomeAddress());
        }
        var attempted = new HashSet<String>();
        int firstRound = request.getMatchingRound() - request.getMatchingStage() + 1;
        for (var offer : offers.findByRequest_IdOrderByOfferedAtAscIdAsc(request.getId())) {
            if (offer.getRound() >= firstRound) {
                attempted.add(offer.getCaregiver().getId());
            }
        }
        Map<String, Coordinates> coordinates = new HashMap<>();
        var destination = resolveDestination(request, coordinates);
        List<Ranked> candidates = destination == null ? List.of()
                : caregivers.findByRecruitmentStatus(RecruitmentStatus.APPROVED, Pageable.unpaged()).stream()
                    .filter(c -> !attempted.contains(c.getId()) && eligible(c, request))
                    .map(c -> rank(c, request, destination, coordinates))
                    .filter(c -> c.distanceKm() != null && c.distanceKm() <= RADII_KM[RADII_KM.length - 1])
                    .sorted(Comparator.comparingDouble(Ranked::score).reversed()
                            .thenComparing(Ranked::distanceKm).thenComparing(c -> c.caregiver().getId()))
                    .toList();
        for (int stage = request.getMatchingStage(); stage < RADII_KM.length; stage++) {
            int radius = RADII_KM[stage];
            var inRange = candidates.stream().filter(c -> c.distanceKm() <= radius).toList();
            request.setMatchingRound(request.getMatchingRound() + 1);
            request.setMatchingStage(stage + 1);
            if (!inRange.isEmpty()) {
                int minutes = (nearBooking(request) ? NEAR_MINUTES : ADVANCE_MINUTES)[stage];
                var expiration = capAtDeadline(request, time.plusMinutes(minutes));
                for (var candidate : inRange) {
                    invite(request, candidate, time, expiration);
                }
                request.setMatchingState(MatchingState.INVITING);
                request.setMatchingNextAt(expiration);
                request.setMatchingFailures(0);
                request.setMatchingReason(null);
                return;
            }
        }
        boolean near = nearBooking(request);
        if (near) {
            request.setMatchingWarnedAt(time);
        }
        request.setMatchingState(MatchingState.RETRY_WAIT);
        request.setMatchingReason(attempted.isEmpty() ? NO_CANDIDATES : EXHAUSTED);
        request.setMatchingNextAt(capAtDeadline(request, time.plusMinutes(near ? 30 : 120)));
        request.setMatchingFailures(0);
    }

    private void invite(ServiceRequest request, Ranked candidate, LocalDateTime time, LocalDateTime expiration) {
        var offer = new AssignmentOffer();
        offer.setRequest(request);
        offer.setCaregiver(candidate.caregiver());
        offer.setRound(request.getMatchingRound());
        offer.setState(State.PENDING);
        offer.setOfferedAt(time);
        offer.setExpiresAt(expiration);
        offer.setPreferencePoints(candidate.preference());
        offer.setSpecialtyPoints(candidate.specialty());
        offer.setExperiencePoints(candidate.experience());
        offer.setDistancePoints(candidate.distancePoints());
        offer.setDistanceKm(candidate.distanceKm());
        offer.setEstimatedDistance(candidate.approximate());
        offers.save(offer);
    }

    private boolean nearBooking(ServiceRequest request) {
        var confirmedAt = request.getBookingConfirmedAt() != null ? request.getBookingConfirmedAt() : request.getPaidAt();
        if (confirmedAt == null) {
            confirmedAt = request.getCreatedAt() != null ? request.getCreatedAt() : now();
        }
        return request.getRequestedTime().isBefore(confirmedAt.plusHours(12));
    }

    private LocalDateTime deadline(ServiceRequest request) {
        return request.getRequestedTime().minusHours(1);
    }

    private LocalDateTime capAtDeadline(ServiceRequest request, LocalDateTime time) {
        var deadline = deadline(request);
        return time.isBefore(deadline) ? time : deadline;
    }

    private List<AssignmentOffer> pending(ServiceRequest request) {
        return offers.findAllByRequest_IdAndState(request.getId(), State.PENDING);
    }

    private void closePending(ServiceRequest request, State state, LocalDateTime time) {
        pending(request).forEach(offer -> complete(offer, state, time));
    }

    private void warnFamily(ServiceRequest request, LocalDateTime time) {
        if (request.getMatchingWarnedAt() == null) {
            request.setMatchingWarnedAt(time);
        }
    }

    private void fail(ServiceRequest request, LocalDateTime time) {
        closePending(request, State.EXPIRED, time);
        request.setMatchingState(MatchingState.MATCHING_FAILED);
        request.setMatchingReason("MATCHING_DEADLINE_REACHED");
        request.setMatchingFailedAt(time);
        request.setMatchingNextAt(null);
        request.setWatchRejectionSeenAt(null);
        if (walletService != null && request.getPaidAt() != null && !request.isDirectPayment()) {
            walletService.recordBookingRefund(request, time, "Hoàn 100% do quá hạn tìm Caregiver");
        }
    }

    private void pauseForManager(ServiceRequest request, LocalDateTime time, String reason) {
        closePending(request, State.UNAVAILABLE, time);
        request.setMatchingState(MatchingState.NEEDS_MANAGER);
        request.setMatchingNextAt(deadline(request));
        request.setMatchingReason(reason);
    }

    private Ranked rank(Caregiver caregiver, ServiceRequest request, Coordinates destination,
            Map<String, Coordinates> locations) {
        var service = request.getCatalogService();
        var originAddress = caregiver.getRegistrationWorkAddress();
        var point = careLocations.read(CareLocationStore.CAREGIVER_WORK, caregiver.getId(), originAddress);
        var origin = point == null ? locate(originAddress, locations)
                : new Coordinates(point.latitude(), point.longitude(), false);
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

    private Coordinates resolveDestination(ServiceRequest request, Map<String, Coordinates> coordinates) {
        var point = careLocations.read(CareLocationStore.BOOKING, request.getId(), request.getServiceAddress());
        if (point != null) {
            return new Coordinates(point.latitude(), point.longitude(), false);
        }
        var located = locate(request.getServiceAddress(), coordinates);
        if (located != null) {
            return located;
        }
        if (request.getElder() != null) {
            var homePoint = careLocations.read(CareLocationStore.HOME, request.getElder().getId(),
                    request.getElder().getHomeAddress());
            if (homePoint != null) {
                return new Coordinates(homePoint.latitude(), homePoint.longitude(), false);
            }
        }
        return null;
    }

    private Coordinates locate(String address, Map<String, Coordinates> cache) {
        String full = address == null ? "" : address.strip();
        for (String key = full; !key.isBlank();) {
            if (!cache.containsKey(key)) {
                var found = jdbc.query("""
                        select CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.latitude')) AS DOUBLE),
                               CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.longitude')) AS DOUBLE),
                               COALESCE(JSON_EXTRACT(payload_json, '$.approximate') = true, false)
                        from system_configs
                        where config_group = 'MATCHING_LOCATION' and config_key = ?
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
                && walletEligibleForOffer(caregiver, request)
                && schedule.available(caregiver.getId(), request.getRequestedTime(), request.getScheduledEnd());
    }

    private long requiredMinWalletVnd() {
        return walletService != null ? walletService.getPolicy().minWalletVnd() : 0L;
    }

    private int restrictedDailyJobLimit() {
        return walletService != null ? walletService.getPolicy().restrictedDailyJobLimit() : 1;
    }

    private long safeWalletBalance(Caregiver caregiver) {
        return caregiver == null || caregiver.getWalletBalanceVnd() == null
                ? 0L
                : Math.max(0L, caregiver.getWalletBalanceVnd());
    }

    private long estimatePlatformFee(ServiceRequest request) {
        if (request == null) {
            return 0L;
        }
        if (request.getPlatformFeeVnd() != null && request.getPlatformFeeVnd() >= 0) {
            return request.getPlatformFeeVnd();
        }
        long price = request.getBookedPriceVnd() == null ? 0L : Math.max(0L, request.getBookedPriceVnd());
        if (price <= 0) {
            return 0L;
        }
        if (walletService != null) {
            return walletService.calculateSplit(price).platformFeeVnd();
        }
        return Math.round(price * 0.10);
    }

    private boolean hasRequiredWalletBalance(Caregiver caregiver) {
        long minWallet = requiredMinWalletVnd();
        if (minWallet <= 0) {
            return true;
        }
        return safeWalletBalance(caregiver) >= minWallet;
    }

    private boolean withinRestrictedDailyCap(Caregiver caregiver, ServiceRequest request) {
        int limit = restrictedDailyJobLimit();
        if (limit <= 0) {
            return false;
        }
        if (request == null || request.getRequestedTime() == null) {
            return true;
        }
        var day = request.getRequestedTime().toLocalDate();
        long count = requests.countCaregiverDailyJobs(
                caregiver.getId(),
                List.of(ServiceRequestStatus.ASSIGNED, ServiceRequestStatus.IN_PROGRESS, ServiceRequestStatus.COMPLETED),
                day.atStartOfDay(),
                day.plusDays(1).atStartOfDay());
        return count < limit;
    }

    private boolean walletEligibleForOffer(Caregiver caregiver, ServiceRequest request) {
        if (request != null && request.isDirectPayment()
                && safeWalletBalance(caregiver) < estimatePlatformFee(request)) {
            return false;
        }
        return hasRequiredWalletBalance(caregiver) || withinRestrictedDailyCap(caregiver, request);
    }
    }

    private boolean ready(ServiceRequest request) {
        return request.getStatus() == ServiceRequestStatus.FAMILY_APPROVED && request.getCaregiver() == null
                && request.getManager() != null && request.getElder().getManagedByManager() != null
                && request.getManager().getId().equals(request.getElder().getManagedByManager().getId())
                && request.isPaymentReady() && request.getCatalogService() != null
                && request.getBookedPriceVnd() != null && request.getBookedPriceVnd() >= 0
                && request.getScheduledEnd() != null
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

    private void recordCaregiverAssignedNotification(ServiceRequest request, Caregiver caregiver, LocalDateTime time) {
        if (request.getFamilyMember() == null && request.getElder() == null) {
            return;
        }
        String title = CareAssignmentAiCopy.buildFamilyNotificationTitle(caregiver);
        String body = CareAssignmentAiCopy.buildFamilyNotificationBody(geminiClient, request, caregiver);
        String familyMemberId = request.getFamilyMember() != null ? request.getFamilyMember().getId() : null;
        String elderId = request.getElder() != null ? request.getElder().getId() : null;
        try {
            jdbc.update("""
                    INSERT INTO user_notifications (
                        id, family_member_id, elder_id, category, title, body,
                        reference_code, amount_vnd, is_read, created_at
                    ) VALUES (?, ?, ?, 'CAREGIVER_ASSIGNED', ?, ?, ?, 0, FALSE, ?)
                    """,
                    UUID.randomUUID().toString(),
                    familyMemberId,
                    elderId,
                    title,
                    body,
                    request.getId(),
                    Timestamp.valueOf(time));
        } catch (DataAccessException ex) {
            log.warn("Could not record AI caregiver notification for booking {}", request.getId(), ex);
        }
    }
}
