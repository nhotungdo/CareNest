package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.*;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CareJobService.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CareJobServiceTest {
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 15, 9, 0);
    private static final LocalDateTime END = START.plusHours(1);
    private static final CustomUserDetails ACTOR =
            new CustomUserDetails("caregiver", null, UserRole.CAREGIVER, true, false, null);
    private final ServiceRequest booking = new ServiceRequest();
    private final ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
    private final CaregiverRepository caregivers = mock(CaregiverRepository.class);
    private final CareJobServiceImpl service = spy(new CareJobServiceImpl(requests, caregivers, new ObjectMapper()));

    @BeforeEach
    void setUp() {
        var caregiver = new Caregiver();
        caregiver.setId(ACTOR.id());
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        caregiver.setRecruitmentStatus(RecruitmentStatus.APPROVED);
        booking.setCaregiver(caregiver);
        booking.setElder(new Elder());
        booking.setRequestedTime(START);
        booking.setScheduledEnd(END);
        booking.setPaidAt(START.minusDays(1));
        booking.setMatchingState(ServiceRequest.MatchingState.CONFIRMED);
        booking.setStatus(ServiceRequestStatus.ASSIGNED);
        when(requests.findForAssignment("booking")).thenReturn(Optional.of(booking));
        when(caregivers.findForUpdate(ACTOR.id())).thenReturn(Optional.of(caregiver));
    }

    @Test
    void checkInUsesServerTimeAndIncludesBothOnTimeBoundaries() {
        at(START.minusMinutes(15).minusNanos(1));
        assertThatThrownBy(() -> service.checkIn(ACTOR, "booking", new CheckIn(null)))
                .isInstanceOf(ConflictException.class);
        at(END);
        assertThatThrownBy(() -> service.checkIn(ACTOR, "booking", new CheckIn(null)))
                .isInstanceOf(ConflictException.class);
        at(START.minusMinutes(15));
        assertThat(service.checkIn(ACTOR, "booking", new CheckIn(null)).checkInCategory()).isEqualTo("ON_TIME");
        booking.setCheckedInAt(null);
        booking.setStatus(ServiceRequestStatus.ASSIGNED);
        at(START.plusMinutes(15));
        assertThat(service.checkIn(ACTOR, "booking", new CheckIn(null)).checkInCategory()).isEqualTo("ON_TIME");
    }

    @Test
    void lateCheckInRequiresReasonAndIsOwnerScoped() {
        at(START.plusMinutes(16));
        var other = new CustomUserDetails("other", null, UserRole.CAREGIVER, true, false, null);
        assertThatThrownBy(() -> service.checkIn(other, "booking", new CheckIn("Traffic")))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.checkIn(ACTOR, "booking", new CheckIn(" ")))
                .isInstanceOf(ConflictException.class);
        assertThat(service.checkIn(ACTOR, "booking", new CheckIn("Traffic")).checkInCategory()).isEqualTo("LATE");
        assertThat(booking.getLateCheckInReason()).isEqualTo("Traffic");
    }

    @Test
    void checksOutWithOneImmutableReportAndAllowsLateCheckout() {
        booking.setBookedPriceVnd(200_000L);
        at(START);
        service.checkIn(ACTOR, "booking", new CheckIn(null));
        assertThatThrownBy(() -> service.checkout(ACTOR, "booking", report("Original", null)))
                .isInstanceOf(ConflictException.class);
        service.progress(ACTOR, "booking", new Progress("Recorded progress"));
        assertThatThrownBy(() -> service.checkout(ACTOR, "booking", report("Original", null)))
                .isInstanceOf(ConflictException.class);
        assertThat(booking.getCareReport()).isNull();
        at(END.plusDays(2));
        var completed = service.checkout(ACTOR, "booking", report("Original", null));
        assertThat(completed.status()).isEqualTo(ServiceRequestStatus.COMPLETED);
        assertThat(completed.checkOutCategory()).isEqualTo("LATE");
        assertThat(booking.getBookedPriceVnd()).isEqualTo(200_000L);
        assertThat(service.checkout(ACTOR, "booking", report("Replacement", null)).careReport().get("summary").asText())
                .isEqualTo("Original");
    }

    private Checkout report(String summary, String earlyReason) {
        return new Checkout(Physical.STABLE, Mental.NORMAL, summary, false, null, null, earlyReason);
    }

    private void at(LocalDateTime time) {
        doReturn(time).when(service).now();
    }
}
