package com.carenest.backend.service.impl;

import com.carenest.backend.entity.*;
import com.carenest.backend.entity.AssignmentOffer.State;
import com.carenest.backend.entity.ServiceRequest.MatchingState;
import com.carenest.backend.enums.*;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.CustomUserDetails;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageImpl;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

    @Test
    void expiresHighestRankAndConfirmsNextCaregiverWithoutMatchingSkills() {
        var bookings = mock(ServiceRequestRepository.class);
        var caregivers = mock(CaregiverRepository.class);
        var offers = mock(AssignmentOfferRepository.class);
        var schedule = mock(CaregiverSchedule.class);
        var service = new AutomaticAssignmentServiceImpl(bookings, caregivers, offers, schedule, mock(JdbcTemplate.class));
        var manager = new Manager();
        manager.setId("manager");
        var elder = new Elder();
        elder.setManagedByManager(manager);
        elder.setFullName("Người cao tuổi mẫu");
        elder.setLocalEmergencyPhone("0900000030");
        var booking = new ServiceRequest();
        booking.setId("booking");
        booking.setManager(manager);
        booking.setElder(elder);
        var catalog = new CatalogService();
        catalog.setCode("BATHING");
        catalog.setServiceGroup(CaregiverSpecialtyGroup.PERSONAL_CARE);
        booking.setCatalogService(catalog);
        booking.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        var start = LocalDateTime.now(CaregiverSchedule.WORK_ZONE).plusHours(1);
        booking.setRequestedTime(start);
        booking.setScheduledEnd(start.plusHours(1));
        booking.setPaidAt(start.minusHours(2));
        booking.setBookedPriceVnd(100000L);
        booking.setServiceAddress("Địa chỉ ca mẫu");
        var first = caregiver("first");
        var second = caregiver("second");
        var mapper = new ObjectMapper();
        first.setDesiredJobs(mapper.valueToTree(List.of("BATHING")));
        first.setSpecialtyGroups(mapper.valueToTree(List.of("PERSONAL_CARE")));
        first.setExperienceYears(3);
        var history = new ArrayList<AssignmentOffer>();
        when(bookings.findForAssignment("booking")).thenReturn(Optional.of(booking));
        when(caregivers.findByRecruitmentStatus(RecruitmentStatus.APPROVED, Pageable.unpaged())).thenReturn(new PageImpl<>(List.of(second, first)));
        when(schedule.available(any(), any(), any())).thenReturn(true);
        when(offers.findByRequest_IdOrderByOfferedAtAscIdAsc("booking")).thenReturn(history);
        when(offers.findByRequest_IdAndState("booking", State.PENDING)).thenAnswer(i ->
                history.stream().filter(o -> o.getState() == State.PENDING).findFirst());
        when(offers.save(any(AssignmentOffer.class))).thenAnswer(i -> {
            AssignmentOffer offer = i.getArgument(0);
            offer.setId("offer-" + history.size());
            history.add(offer);
            return offer;
        });

        var managerActor = actor("manager", UserRole.MANAGER);
        var progress = service.start(managerActor, "booking");
        assertThat(progress.state()).isEqualTo(MatchingState.INVITING);
        assertThat(progress.history().getFirst().caregiverName()).isEqualTo("first");
        assertThat(progress.history().getFirst().score()).isEqualTo(71);
        service.start(managerActor, "booking");
        assertThat(history).hasSize(1);

        history.getFirst().setExpiresAt(start.minusHours(2));
        service.expire("booking");
        assertThat(history).extracting(AssignmentOffer::getState).containsExactly(State.EXPIRED, State.PENDING);
        assertThat(history.getLast().getCaregiver()).isSameAs(second);

        when(offers.ownedBookingId("offer-1", "second")).thenReturn(Optional.of("booking"));
        when(caregivers.findForUpdate("second")).thenReturn(Optional.of(second));
        when(caregivers.findByIdAndAccountStatus("first", AccountStatus.ACTIVE)).thenReturn(Optional.of(first));
        when(caregivers.findByIdAndAccountStatus("second", AccountStatus.ACTIVE)).thenReturn(Optional.of(second));
        when(offers.findByIdAndCaregiver_Id("offer-0", "first")).thenReturn(Optional.of(history.getFirst()));
        when(offers.findByIdAndCaregiver_Id("offer-1", "second")).thenReturn(Optional.of(history.getLast()));
        var firstActor = actor("first", UserRole.CAREGIVER);
        var secondActor = actor("second", UserRole.CAREGIVER);
        assertThatThrownBy(() -> service.jobOffer(firstActor, "offer-1"))
                .isInstanceOf(com.carenest.backend.exception.ResourceNotFoundException.class);
        var expired = service.jobOffer(firstActor, "offer-0");
        assertThat(expired.state()).isEqualTo(State.EXPIRED);
        assertThat(expired.contactPhone()).isNull();
        assertThat(expired.address()).isNull();
        var pending = service.jobOffer(secondActor, "offer-1");
        assertThat(pending.contactPhone()).isEqualTo("0900000030");
        assertThat(pending.elderName()).isEqualTo("Người cao tuổi mẫu");
        assertThat(pending.address()).isEqualTo("Địa chỉ ca mẫu");
        assertThat(pending.priceVnd()).isEqualTo(100000L);
        assertThat(service.respondToJob(secondActor, "offer-1", true).state())
                .isEqualTo(State.ACCEPTED);
        assertThat(service.respondToJob(secondActor, "offer-1", true).state())
                .isEqualTo(State.ACCEPTED);
        assertThat(booking.getCaregiver()).isSameAs(second);
        assertThat(booking.getMatchingState()).isEqualTo(MatchingState.CONFIRMED);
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
