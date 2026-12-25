package com.carenest.backend.service.impl;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.enums.*;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.repository.SystemConfigRepository;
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
    private final SystemConfigRepository configs = mock(SystemConfigRepository.class);
    private final CareJobServiceImpl service =
            spy(new CareJobServiceImpl(requests, caregivers, new ObjectMapper(), configs));

    @BeforeEach
    void setUp() {
        var caregiver = new Caregiver();
        caregiver.setId(ACTOR.id());
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        caregiver.setRecruitmentStatus(RecruitmentStatus.APPROVED);
        booking.setCaregiver(caregiver);
        booking.setId("booking");
        booking.setServiceAddress("Demo address");
        booking.setElder(new Elder());
        booking.setRequestedTime(START);
        booking.setScheduledEnd(END);
        booking.setPaidAt(START.minusDays(1));
        booking.setMatchingState(ServiceRequest.MatchingState.CONFIRMED);
        booking.setStatus(ServiceRequestStatus.ASSIGNED);
        when(requests.findForAssignment("booking")).thenReturn(Optional.of(booking));
        when(caregivers.findForUpdate(ACTOR.id())).thenReturn(Optional.of(caregiver));
        var point = new SystemConfig();
        point.setPayloadJson("""
                {"serviceAddress":"Demo address","latitude":0,"longitude":0}
                """);
        when(configs.findByConfigGroupAndConfigKey("CARE_CHECK_IN_POINT", "booking"))
                .thenReturn(Optional.of(point));
    }

    @Test
    void checkInAllowsTimeBeforeAndAfterTheFormerWindow() {
        at(START.minusDays(1));
        assertThat(service.checkIn(ACTOR, "booking", checkIn(null)).checkInCategory()).isEqualTo("EARLY");
        booking.setCheckedInAt(null);
        booking.setStatus(ServiceRequestStatus.ASSIGNED);
        at(END.plusDays(1));
        assertThat(service.checkIn(ACTOR, "booking", checkIn("Rescheduled")).checkInCategory()).isEqualTo("LATE");
    }

    @Test
    void lateCheckInRequiresReasonAndIsOwnerScoped() {
        at(START.plusSeconds(1));
        var other = new CustomUserDetails("other", null, UserRole.CAREGIVER, true, false, null);
        assertThatThrownBy(() -> service.checkIn(other, "booking", checkIn("Traffic")))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.checkIn(ACTOR, "booking", checkIn(" ")))
                .isInstanceOf(ConflictException.class);
        assertThat(service.checkIn(ACTOR, "booking", checkIn("Traffic")).checkInCategory()).isEqualTo("ON_TIME");
        assertThat(booking.getLateCheckInReason()).isEqualTo("Traffic");
    }

    @Test
    void checksOutWithOneImmutableReportAndAllowsLateCheckout() {
        booking.setBookedPriceVnd(200_000L);
        at(START);
        service.checkIn(ACTOR, "booking", checkIn(null));
        assertThatThrownBy(() -> service.checkout(ACTOR, "booking", report("Original", null)))
                .isInstanceOf(ConflictException.class);
        service.progress(ACTOR, "booking", new Progress("Recorded progress"));
        at(START.plusSeconds(1));
        assertThatThrownBy(() -> service.checkout(ACTOR, "booking", report("Original", null)))
                .isInstanceOf(ConflictException.class);
        assertThat(booking.getCareReport()).isNull();
        at(END.plusDays(2));
        var completed = service.checkout(ACTOR, "booking", report("Original", "Schedule changed"));
        assertThat(completed.status()).isEqualTo(ServiceRequestStatus.COMPLETED);
        assertThat(completed.checkOutCategory()).isEqualTo("LATE");
        assertThat(completed.careReport().get("checkoutReason").asText()).isEqualTo("Schedule changed");
        assertThat(booking.getBookedPriceVnd()).isEqualTo(200_000L);
        assertThat(service.checkout(ACTOR, "booking", report("Replacement", null)).careReport().get("summary").asText())
                .isEqualTo("Original");
    }

    @Test
    void checkoutAtTheScheduledStartDoesNotRequireReason() {
        at(START.minusHours(2));
        service.checkIn(ACTOR, "booking", checkIn(null));
        service.progress(ACTOR, "booking", new Progress("Recorded progress"));
        at(START);
        var completed = service.checkout(ACTOR, "booking", report("Completed early", null));
        assertThat(completed.status()).isEqualTo(ServiceRequestStatus.COMPLETED);
        assertThat(completed.checkOutCategory()).isEqualTo("EARLY");
    }

    private Checkout report(String summary, String reason) {
        return new Checkout(Physical.STABLE, Mental.NORMAL, summary, false, null, null, reason);
    }

    @Test
    void checkInEnforcesRadiusAndKeepsSuccessfulRetriesIdempotent() {
        at(START);
        var capturedAt = START.atZone(CaregiverSchedule.WORK_ZONE).toInstant();
        double edge = Math.toDegrees(0.1 / 6371);
        var outside = new CheckIn(null, new CheckInLocation(0d, edge * 1.001, 35d, capturedAt));
        assertThatThrownBy(() -> service.checkIn(ACTOR, "booking", outside))
                .isInstanceOf(ConflictException.class).hasMessageContaining("100 m");
        assertThat(booking.getStatus()).isEqualTo(ServiceRequestStatus.ASSIGNED);
        assertThat(booking.getCheckedInAt()).isNull();

        var inside = new CheckIn(null, new CheckInLocation(0d, edge * 0.999, 35d, capturedAt));
        assertThat(service.checkIn(ACTOR, "booking", inside).status()).isEqualTo(ServiceRequestStatus.IN_PROGRESS);
        at(START.plusMinutes(2));
        assertThat(service.checkIn(ACTOR, "booking", new CheckIn(null, null)).checkedInAt()).isEqualTo(START);
    }

    @Test
    void checkInRejectsMissingStaleAndMismatchedLocations() {
        at(START);
        var capturedAt = START.atZone(CaregiverSchedule.WORK_ZONE).toInstant();
        assertThatThrownBy(() -> service.checkIn(ACTOR, "booking", new CheckIn(null, null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("vị trí hiện tại");
        var stale = new CheckIn(null, new CheckInLocation(0d, 0d, 10d, capturedAt.minusSeconds(31)));
        assertThatThrownBy(() -> service.checkIn(ACTOR, "booking", stale))
                .isInstanceOf(ConflictException.class).hasMessageContaining("Thời điểm");
        booking.setServiceAddress("Changed address");
        assertThatThrownBy(() -> service.checkIn(ACTOR, "booking", checkIn(null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("đã xác nhận");
        assertThat(booking.getStatus()).isEqualTo(ServiceRequestStatus.ASSIGNED);
    }

    @Test
    void payLaterJobSkipsWalletPayoutAtCheckoutAndDeducts10PercentOnConfirmPayment() {
        var wallet = mock(com.carenest.backend.service.CaregiverWalletService.class);
        when(wallet.calculateSplit(50_000L))
                .thenReturn(new com.carenest.backend.service.CaregiverWalletService.CommissionSplit(
                        50_000L, 10, 5_000L, 45_000L));
        service.setWalletService(wallet);
        booking.setPaidAt(null);
        booking.setPaymentMethod(BookingPaymentMethod.PAY_LATER);
        booking.setBookedPriceVnd(50_000L);

        at(START);
        service.checkIn(ACTOR, "booking", checkIn(null));
        service.progress(ACTOR, "booking", new Progress("Hoàn thành công việc"));
        at(END);
        var checkedOut = service.checkout(ACTOR, "booking", report("Đã xong ca", "Đúng giờ"));
        assertThat(checkedOut.status()).isEqualTo(ServiceRequestStatus.COMPLETED);
        assertThat(checkedOut.paymentMethod()).isEqualTo(BookingPaymentMethod.PAY_LATER);
        verify(wallet, never()).settleCompletedJob(any(), any(), any());

        service.confirmPayment(ACTOR, "booking");
        verify(wallet).settlePayLaterPayment(eq(booking.getCaregiver()), eq(booking), any());
    }

    private CheckIn checkIn(String reason) {
        return new CheckIn(reason,
                new CheckInLocation(0d, 0d, 10d, service.now().atZone(CaregiverSchedule.WORK_ZONE).toInstant()));
    }

    private void at(LocalDateTime time) {
        doReturn(time).when(service).now();
    }
}
