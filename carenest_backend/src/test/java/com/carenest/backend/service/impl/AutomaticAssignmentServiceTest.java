package com.carenest.backend.service.impl;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.entity.*;
import com.carenest.backend.entity.AssignmentOffer.State;
import com.carenest.backend.entity.ServiceRequest.MatchingState;
import com.carenest.backend.enums.*;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.CustomUserDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AutomaticAssignmentServiceTest {
    @Test
    void calculatesHaversineAndBoundsDistancePoints() {
        assertThat(AutomaticAssignmentServiceImpl.distanceKm(0, 0, 0, 1)).isCloseTo(111.195, within(0.001));
        assertThat(AutomaticAssignmentServiceImpl.distancePoints(4.0)).isEqualTo(15);
        assertThat(AutomaticAssignmentServiceImpl.distancePoints(20.0)).isZero();
        assertThat(AutomaticAssignmentServiceImpl.distancePoints(null)).isZero();
    }

    private final ServiceRequestRepository bookings = mock(ServiceRequestRepository.class);
    private final CaregiverRepository caregivers = mock(CaregiverRepository.class);
    private final AssignmentOfferRepository offers = mock(AssignmentOfferRepository.class);
    private final CaregiverSchedule schedule = mock(CaregiverSchedule.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CareLocationStore careLocations = mock(CareLocationStore.class);
    private final AutomaticAssignmentServiceImpl service =
            new AutomaticAssignmentServiceImpl(bookings, caregivers, offers, schedule, jdbc, careLocations);
    private final ServiceRequest booking = new ServiceRequest();
    private final List<AssignmentOffer> history = new ArrayList<>();
    private final LocalDateTime time = LocalDateTime.now(CaregiverSchedule.WORK_ZONE).withNano(0);
    private final Caregiver first = caregiver("first");
    private final Caregiver second = caregiver("second");
    private final Caregiver farther = caregiver("farther");

    @Test
    void jobsKeepsAssignedVisitVisibleAfterItsScheduledEnd() {
        var actor = new CustomUserDetails(first.getId(), null, UserRole.CAREGIVER, true, false, null);
        booking.setStatus(ServiceRequestStatus.ASSIGNED);
        booking.setRequestedTime(time.minusHours(2));
        booking.setScheduledEnd(time.minusHours(1));
        when(caregivers.findByIdAndAccountStatus(first.getId(), AccountStatus.ACTIVE)).thenReturn(Optional.of(first));
        when(bookings.findByCaregiver_IdAndStatusIn(eq(first.getId()), any(), any()))
                .thenReturn(new PageImpl<>(List.of(booking)));

        assertThat(service.jobs(actor).scheduled()).extracting(job -> job.id()).containsExactly(booking.getId());
    }

    @BeforeEach
    void setUp() {
        var manager = new Manager();
        manager.setId("manager");
        var elder = new Elder();
        elder.setManagedByManager(manager);
        booking.setId("booking");
        booking.setManager(manager);
        booking.setElder(elder);
        var catalog = new CatalogService();
        catalog.setCode("BATHING");
        catalog.setServiceGroup(CaregiverSpecialtyGroup.PERSONAL_CARE);
        booking.setCatalogService(catalog);
        booking.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        booking.setRequestedTime(time.plusHours(3));
        booking.setScheduledEnd(time.plusHours(4));
        booking.setPaidAt(time);
        booking.setBookedPriceVnd(100000L);
        booking.setServiceAddress("site");
        first.setRegistrationWorkAddress("site");
        second.setRegistrationWorkAddress("site");
        farther.setRegistrationWorkAddress("farther");
        var mapper = new ObjectMapper();
        first.setDesiredJobs(mapper.valueToTree(List.of("BATHING")));
        first.setSpecialtyGroups(mapper.valueToTree(List.of("PERSONAL_CARE")));
        first.setExperienceYears(3);
        coordinates("site", 0);
        coordinates("farther", 0.036);
        when(bookings.findForAssignment("booking")).thenReturn(Optional.of(booking));
        when(caregivers.findByRecruitmentStatus(RecruitmentStatus.APPROVED, Pageable.unpaged()))
                .thenReturn(new PageImpl<>(List.of(second, first, farther, caregiver("unknown"))));
        when(schedule.available(any(), any(), any())).thenReturn(true);
        when(offers.findByRequest_IdOrderByOfferedAtAscIdAsc("booking")).thenReturn(history);
        when(offers.findAllByRequest_IdAndState("booking", State.PENDING)).thenAnswer(i ->
                history.stream().filter(o -> o.getState() == State.PENDING).toList());
        when(offers.save(any(AssignmentOffer.class))).thenAnswer(i -> {
            AssignmentOffer offer = i.getArgument(0);
            offer.setId("offer-" + history.size());
            history.add(offer);
            when(offers.ownedBookingId(offer.getId(), offer.getCaregiver().getId())).thenReturn(Optional.of("booking"));
            when(offers.findByIdAndCaregiver_Id(offer.getId(), offer.getCaregiver().getId())).thenReturn(Optional.of(offer));
            return offer;
        });
    }

    @SuppressWarnings("unchecked")
    private void coordinates(String key, double longitude) {
        when(jdbc.query(anyString(), any(RowMapper.class), eq(key))).thenAnswer(invocation -> {
            var row = mock(ResultSet.class);
            when(row.getDouble(2)).thenReturn(longitude);
            RowMapper<?> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(row, 0));
        });
    }

    @Test
    void usesConfirmedBookingAndCaregiverPinsInsteadOfApproximateAddresses() {
        farther.setRegistrationWorkAddress("site");
        when(careLocations.read(CareLocationStore.CAREGIVER_WORK, farther.getId(), "site"))
                .thenReturn(new LocationPoint(0d, 0.036));
        when(careLocations.read(CareLocationStore.BOOKING, "booking", "site"))
                .thenReturn(new LocationPoint(0d, 0.036));

        var progress = service.start(actor("manager", UserRole.MANAGER), "booking");

        assertThat(progress.history()).extracting(offer -> offer.caregiverName()).containsExactly("farther");
        assertThat(history.getFirst().getDistanceKm()).isZero();
    }

    @Test
    void expandsOnlyAfterAllInvitesAreDeclinedAndRetriesAfterTheLastRadius() {
        var progress = service.start(actor("manager", UserRole.MANAGER), "booking");
        assertThat(progress.state()).isEqualTo(MatchingState.INVITING);
        assertThat(progress.history()).extracting(o -> o.caregiverName()).containsExactly("first", "second");
        assertThat(progress.history().getFirst().score()).isEqualTo(96);
        assertThat(history.getFirst().getExpiresAt()).isEqualTo(history.getFirst().getOfferedAt().plusMinutes(5));

        service.respond(actor("first", UserRole.CAREGIVER), "offer-0", false);
        assertThat(history).hasSize(2);
        service.respond(actor("second", UserRole.CAREGIVER), "offer-1", false);
        assertThat(history.getLast().getCaregiver()).isSameAs(farther);
        assertThat(history.getLast().getRound()).isEqualTo(2);

        service.respond(actor("farther", UserRole.CAREGIVER), "offer-2", false);
        assertThat(booking.getMatchingStage()).isEqualTo(4);
        assertThat(booking.getMatchingState()).isEqualTo(MatchingState.RETRY_WAIT);
        assertThat(booking.getMatchingNextAt()).isEqualTo(booking.getMatchingWarnedAt().plusMinutes(30));

        booking.setMatchingNextAt(time.minusSeconds(1));
        service.process("booking");
        assertThat(history).hasSize(5);
        assertThat(history.getLast().getRound()).isEqualTo(5);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void usesFourRadiusAndWaitPairs(boolean near) {
        booking.setRequestedTime(time.plusHours(near ? 3 : 13));
        booking.setScheduledEnd(booking.getRequestedTime().plusHours(1));
        second.setRegistrationWorkAddress("eight-km");
        var fourth = caregiver("fourth");
        fourth.setRegistrationWorkAddress("thirteen-km");
        coordinates("eight-km", 0.072);
        coordinates("thirteen-km", 0.117);
        when(caregivers.findByRecruitmentStatus(RecruitmentStatus.APPROVED, Pageable.unpaged()))
                .thenReturn(new PageImpl<>(List.of(first, second, farther, fourth)));
        int[] waits = near ? new int[]{5, 5, 10, 10} : new int[]{10, 15, 20, 30};
        var expectedOrder = List.of(first, farther, second, fourth);

        service.process("booking");
        for (int stage = 0; stage < waits.length; stage++) {
            assertThat(history).hasSize(stage + 1);
            var offer = history.getLast();
            assertThat(offer.getCaregiver()).isSameAs(expectedOrder.get(stage));
            assertThat(offer.getExpiresAt()).isEqualTo(offer.getOfferedAt().plusMinutes(waits[stage]));
            service.respond(actor(offer.getCaregiver().getId(), UserRole.CAREGIVER), offer.getId(), false);
        }
        assertThat(booking.getMatchingState()).isEqualTo(MatchingState.RETRY_WAIT);
        assertThat(booking.getMatchingWarnedAt() != null).isEqualTo(near);
    }

    @Test
    void confirmsFirstValidAcceptanceAndClosesOtherInvites() {
        service.process("booking");
        when(caregivers.findForUpdate("second")).thenReturn(Optional.of(second));
        var actor = actor("second", UserRole.CAREGIVER);
        assertThat(service.respond(actor, "offer-1", true).state()).isEqualTo(State.ACCEPTED);
        assertThat(service.respond(actor, "offer-1", true).state()).isEqualTo(State.ACCEPTED);
        assertThat(history.getFirst().getState()).isEqualTo(State.UNAVAILABLE);
        assertThat(booking.getCaregiver()).isSameAs(second);
        assertThat(booking.getMatchingState()).isEqualTo(MatchingState.CONFIRMED);
    }

    @Test
    void advanceBookingWarnsAtTwelveHoursAndCannotAcceptAtDeadline() {
        booking.setRequestedTime(time.plusHours(12));
        booking.setScheduledEnd(time.plusHours(13));
        service.process("booking");
        assertThat(booking.getMatchingWarnedAt()).isNotNull();
        assertThat(history.getFirst().getExpiresAt()).isEqualTo(history.getFirst().getOfferedAt().plusMinutes(10));

        booking.setRequestedTime(time.plusHours(1));
        when(caregivers.findForUpdate("first")).thenReturn(Optional.of(first));
        assertThat(service.respond(actor("first", UserRole.CAREGIVER), "offer-0", true).state())
                .isEqualTo(State.EXPIRED);
        assertThat(history).extracting(AssignmentOffer::getState).containsOnly(State.EXPIRED);
        assertThat(booking.getMatchingFailedAt()).isNotNull();
        assertThat(booking.getMatchingState()).isEqualTo(MatchingState.MATCHING_FAILED);
        assertThat(booking.getCaregiver()).isNull();
    }

    @Test
    void waitsTwoHoursForAnAdvanceBookingWithoutCandidates() {
        booking.setRequestedTime(time.plusHours(14));
        booking.setScheduledEnd(time.plusHours(15));
        when(schedule.available(any(), any(), any())).thenReturn(false);
        service.process("booking");
        assertThat(booking.getMatchingState()).isEqualTo(MatchingState.RETRY_WAIT);
        assertThat(booking.getMatchingNextAt()).isBetween(time.plusHours(2), time.plusHours(2).plusSeconds(5));
        assertThat(booking.getMatchingWarnedAt()).isNull();
        assertThat(booking.getMatchingWarningDueAt()).isEqualTo(time.plusHours(2));
    }

    @Test
    void capsRoundAtDeadlineAndClosesExpiredInvites() {
        booking.setRequestedTime(time.plusHours(1).plusMinutes(2));
        service.process("booking");
        assertThat(history).hasSize(2);
        assertThat(history.getFirst().getExpiresAt()).isEqualTo(time.plusMinutes(2));

        booking.setMatchingNextAt(time.minusSeconds(1));
        service.process("booking");
        assertThat(history).extracting(AssignmentOffer::getState)
                .containsExactly(State.EXPIRED, State.EXPIRED, State.PENDING);
        assertThat(history.getLast().getCaregiver()).isSameAs(farther);
    }

    private static CustomUserDetails actor(String id, UserRole role) {
        return new CustomUserDetails(id, "000", role, true, false, null);
    }

    private static Caregiver caregiver(String id) {
        var caregiver = new Caregiver();
        caregiver.setId(id);
        caregiver.setFullName(id);
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        caregiver.setRecruitmentStatus(RecruitmentStatus.APPROVED);
        return caregiver;
    }
}
