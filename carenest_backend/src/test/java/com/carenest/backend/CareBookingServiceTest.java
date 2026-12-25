package com.carenest.backend;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.entity.BookingPaymentAttempt;
import com.carenest.backend.entity.BookingPaymentAttempt.Status;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.service.CareBookingService.Paid;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.BookingPaymentAttemptRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CareBookingService.Confirmation;
import com.carenest.backend.service.CareBookingService.DemoOutcome;
import com.carenest.backend.service.impl.CareBookingServiceImpl;
import com.carenest.backend.service.impl.CareLocationStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CareBookingServiceTest {
    private final ServiceRequestRepository requests = mock(ServiceRequestRepository.class);
    private final CatalogServiceRepository catalog = mock(CatalogServiceRepository.class);
    private final BookingPaymentAttemptRepository payments = mock(BookingPaymentAttemptRepository.class);
    private final MockEnvironment environment = new MockEnvironment();
    private final ElderRepository elders = mock(ElderRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CareLocationStore careLocations = mock(CareLocationStore.class);
    private final LocationPoint point = new LocationPoint(21.0, 105.8);
    private final CareBookingServiceImpl service =
            new CareBookingServiceImpl(requests, catalog, payments, environment, elders, events, careLocations);
    private final CustomUserDetails actor = new CustomUserDetails("family", "000", UserRole.FAMILY_MEMBER, true, false, null);
    private final ServiceRequest request = new ServiceRequest();
    private final CatalogService option = new CatalogService();
    private final ArrayList<BookingPaymentAttempt> history = new ArrayList<>();
    private final LocalDateTime start = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1).withNano(0);

    @BeforeEach
    void setup() {
        environment.setActiveProfiles("dev");
        var family = new FamilyMember();
        family.setId("family");
        var elder = new Elder();
        elder.setId("elder");
        elder.setFamilyMember(family);
        elder.setManagedByManager(new Manager());
        request.setId("request");
        request.setElder(elder);
        request.setRequestedTime(start);
        request.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        option.setActive(true);
        option.setId("catalog");
        option.setName("Hỗ trợ ăn uống");
        option.setDurationMinutes(30);
        option.setPriceVnd(60000);
        request.setCatalogService(option);
        when(requests.findFamilyDraftForUpdate("request", "family")).thenReturn(Optional.of(request));
        when(catalog.findForUpdate("catalog")).thenReturn(Optional.of(option));
        when(payments.findFirstByRequest_IdOrderByCreatedAtDescIdDesc("request")).thenAnswer(invocation ->
                history.isEmpty() ? Optional.empty() : Optional.of(history.getLast()));
        when(payments.findByIdAndRequest_Id(anyString(), eq("request"))).thenAnswer(invocation ->
                history.stream().filter(attempt -> attempt.getId().equals(invocation.getArgument(0))).findFirst());
        when(payments.save(any(BookingPaymentAttempt.class))).thenAnswer(invocation -> {
            BookingPaymentAttempt attempt = invocation.getArgument(0);
            if (attempt.getId() == null) {
                attempt.setId("payment-" + history.size());
                history.add(attempt);
            }
            return attempt;
        });
    }

    @Test
    void familyReadsActualVisitTimesAndCanReviewOnlyAfterCheckout() {
        when(requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id("request", "family", "family"))
                .thenReturn(Optional.of(request));
        var checkIn = start.plusMinutes(2);
        var checkOut = start.plusMinutes(32);
        request.setPaidAt(start.minusDays(1));
        request.setCaregiver(new Caregiver());
        request.setStatus(ServiceRequestStatus.IN_PROGRESS);
        request.setCheckedInAt(checkIn);
        var report = new ObjectMapper().createObjectNode().put("summary", "Completed");
        request.setCareReport(report);

        request.setCareProgress("First note");
        var inProgress = service.read(actor, "request");
        assertThat(inProgress.careProgress()).isEqualTo("First note");
        assertThat(inProgress.checkedInAt()).isEqualTo(checkIn);
        assertThat(inProgress.checkedOutAt()).isNull();
        assertThat(inProgress.reviewable()).isFalse();
        assertThat(inProgress.careReport()).isNull();

        request.setStatus(ServiceRequestStatus.COMPLETED);
        request.setCheckedOutAt(checkOut);
        request.setCareProgress("Latest note");
        var completed = service.read(actor, "request");
        assertThat(completed.careProgress()).isEqualTo("Latest note");
        assertThat(completed.checkedOutAt()).isEqualTo(checkOut);
        assertThat(completed.reviewable()).isTrue();
        assertThat(completed.careReport()).isEqualTo(report);
    }

    @Test
    void failsRetriesAndPaysOnlyOnce() {
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu", point);
        when(careLocations.read(CareLocationStore.BOOKING, "request", "Địa chỉ mẫu")).thenReturn(point);
        var first = service.confirm(actor, "request", input);
        assertThat(first.payment().status()).isEqualTo(Status.PENDING);
        assertThat(first.endsAt()).isEqualTo(start.plusMinutes(30));
        assertThat(service.confirm(actor, "request", input).payment().id()).isEqualTo(first.payment().id());
        assertThat(request.getPaidAt()).isNull();

        assertThat(service.resolveDemo(actor, "request", first.payment().id(), DemoOutcome.FAILURE).payment().status())
                .isEqualTo(Status.FAILED);
        assertThat(request.getPaidAt()).isNull();
        var second = service.retry(actor, "request");
        assertThat(second.payment().id()).isNotEqualTo(first.payment().id());
        assertThat(service.retry(actor, "request").payment().id()).isEqualTo(second.payment().id());

        service.resolveDemo(actor, "request", first.payment().id(), DemoOutcome.SUCCESS);
        assertThat(request.getPaidAt()).isNull();
        var paid = service.resolveDemo(actor, "request", second.payment().id(), DemoOutcome.SUCCESS);
        assertThat(paid.paidAt()).isNotNull();
        assertThat(request.getStatus()).isEqualTo(ServiceRequestStatus.FAMILY_APPROVED);
        assertThat(service.resolveDemo(actor, "request", second.payment().id(), DemoOutcome.FAILURE).paidAt())
                .isEqualTo(paid.paidAt());
        assertThat(history).hasSize(2);
        verify(events).publishEvent(new Paid("request"));
    }

    @Test
    void createsAnotherBookingOnlyForALinkedElder() {
        request.getElder().setHomeAddress("Địa chỉ hồ sơ");
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu", point);
        assertThatThrownBy(() -> service.create(actor, "unlinked", input))
                .isInstanceOf(ResourceNotFoundException.class);
        when(elders.findByIdAndFamilyMember_Id("elder", "family")).thenReturn(Optional.of(request.getElder()));
        doAnswer(invocation -> {
            ServiceRequest created = invocation.getArgument(0);
            assertThat(created).isNotSameAs(request);
            assertThat(created.getElder()).isSameAs(request.getElder());
            assertThat(created.getFamilyMember().getId()).isEqualTo("family");
            assertThat(created.getStatus()).isEqualTo(ServiceRequestStatus.FAMILY_APPROVED);
            created.setId("new-booking");
            return created;
        }).when(requests).saveAndFlush(any(ServiceRequest.class));

        var booking = service.create(actor, "elder", input);
        verify(careLocations).save(CareLocationStore.BOOKING, "new-booking", "Địa chỉ mẫu", point);
        assertThat(booking.id()).isEqualTo("new-booking");
        assertThat(booking.address()).isEqualTo("Địa chỉ mẫu");
        assertThat(booking.payment().status()).isEqualTo(Status.PENDING);
        assertThat(booking.paidAt()).isNull();
    }

    @Test
    void confirmsOlderVoiceDraftUsingElderHomeAddress() {
        request.getElder().setHomeAddress("Địa chỉ hồ sơ");
        request.setElderVoiceTranscript("Đặt dịch vụ ăn uống");
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ khác", null);
        when(careLocations.read(CareLocationStore.HOME, "elder", "Địa chỉ hồ sơ")).thenReturn(point);

        var booking = service.confirm(actor, "request", input);
        assertThat(booking.address()).isEqualTo("Địa chỉ hồ sơ");
        assertThat(request.getServiceAddress()).isEqualTo("Địa chỉ hồ sơ");
        verify(careLocations).save(CareLocationStore.BOOKING, "request", "Địa chỉ hồ sơ", point);
        request.getElder().setHomeAddress("Địa chỉ hồ sơ mới");
        assertThat(service.confirm(actor, "request", input).address()).isEqualTo("Địa chỉ hồ sơ");
    }

    @Test
    void requiresAPointBeforeCreatingThePaymentAttempt() {
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu", null);
        assertThatThrownBy(() -> service.confirm(actor, "request", input))
                .isInstanceOf(BadRequestException.class);
        verify(requests, never()).saveAndFlush(any(ServiceRequest.class));
        verify(payments, never()).save(any(BookingPaymentAttempt.class));
    }

    @Test
    void rejectsChangesToTheApprovedServiceOrStart() {
        assertThatThrownBy(() -> service.confirm(actor, "request",
                new Confirmation("other", 0, 60000, 30, start, "Địa chỉ mẫu", null)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.confirm(actor, "request",
                new Confirmation("catalog", 0, 60000, 30, start.plusHours(1), "Địa chỉ mẫu", null)))
                .isInstanceOf(ConflictException.class);
        assertThat(history).isEmpty();
    }

    @Test
    void rejectsABookingLessThanTwoHoursAway() {
        var soon = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusMinutes(119);
        request.setRequestedTime(soon);
        var input = new Confirmation("catalog", 0, 60000, 30, soon, "Home address", null);
        assertThatThrownBy(() -> service.confirm(actor, "request", input)).isInstanceOf(BadRequestException.class);
        when(elders.findByIdAndFamilyMember_Id("elder", "family")).thenReturn(Optional.of(request.getElder()));
        assertThatThrownBy(() -> service.create(actor, "elder", input)).isInstanceOf(BadRequestException.class);
        assertThat(history).isEmpty();
    }

    @Test
    void blocksChangedQuoteAndOtherFamilyAndProduction() {
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu", null);
        option.setPriceVnd(80000);
        assertThatThrownBy(() -> service.confirm(actor, "request", input)).isInstanceOf(ConflictException.class);
        var other = new CustomUserDetails("other", "000", UserRole.FAMILY_MEMBER, true, false, null);
        assertThatThrownBy(() -> service.confirm(other, "request", input)).isInstanceOf(ResourceNotFoundException.class);
        environment.setActiveProfiles("dev", "prod");
        assertThatThrownBy(() -> service.confirm(actor, "request", input)).isInstanceOf(ForbiddenException.class);
        assertThat(history).isEmpty();
    }

    @Test
    void confirmsCustomHourVoiceDraftUsingCatalogHourlyRate() {
        option.setDurationMinutes(60);
        option.setPriceVnd(100_000);
        request.setScheduledEnd(start.plusMinutes(120));
        request.setBookedPriceVnd(200_000L);
        when(requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id("request", "family", "family"))
                .thenReturn(Optional.of(request));

        var loaded = service.read(actor, "request");
        assertThat(loaded.service().durationMinutes()).isEqualTo(120);
        assertThat(loaded.service().priceVnd()).isEqualTo(200_000L);

        // If catalog rate changes before confirmation, mismatched quote must fail
        option.setPriceVnd(120_000);
        assertThatThrownBy(() -> service.confirm(actor, "request",
                new Confirmation("catalog", 0, 200_000, 120, start, "Địa chỉ mẫu", point)))
                .isInstanceOf(ConflictException.class);

        option.setPriceVnd(100_000);
        var confirmed = service.confirm(actor, "request",
                new Confirmation("catalog", 0, 200_000, 120, start, "Địa chỉ mẫu", point));
        assertThat(confirmed.priceVnd()).isEqualTo(200_000L);
        assertThat(confirmed.endsAt()).isEqualTo(start.plusMinutes(120));
        assertThat(confirmed.payment().amountVnd()).isEqualTo(200_000L);
    }

    @Test
    void retryOrDemoPaymentAfterMatchingCutoffExpiresBookingForWatchAiNotice() {
        var soon = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusMinutes(45);
        request.setRequestedTime(soon);
        request.setScheduledEnd(soon.plusMinutes(30));
        request.setBookedPriceVnd(60_000L);
        request.setServiceAddress("Địa chỉ mẫu");
        var pendingAttempt = new BookingPaymentAttempt();
        pendingAttempt.setId("attempt-late");
        pendingAttempt.setRequest(request);
        pendingAttempt.setAmountVnd(60_000L);
        pendingAttempt.setStatus(Status.PENDING);
        pendingAttempt.setExpiresAt(soon);
        history.add(pendingAttempt);

        assertThatThrownBy(() -> service.retry(actor, "request"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("quá thời gian thanh toán");

        assertThat(request.getStatus()).isEqualTo(ServiceRequestStatus.NOT_PERFORMED);
        assertThat(request.getMatchingState()).isEqualTo(ServiceRequest.MatchingState.MATCHING_FAILED);
        assertThat(request.getMatchingReason()).isEqualTo("PAYMENT_TIMEOUT_FOR_MATCHING");
        assertThat(request.getWatchRejectionSeenAt()).isNull();
        assertThat(pendingAttempt.getStatus()).isEqualTo(Status.EXPIRED);
    }

    @Test
    void prefilledVoiceDraftRequiresConfirmationBeforePayment() {
        request.setScheduledEnd(start.plusMinutes(30));
        request.setBookedPriceVnd(60_000L);
        request.setServiceAddress("Địa chỉ hồ sơ");
        request.getElder().setHomeAddress("Địa chỉ hồ sơ");
        when(requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id("request", "family", "family"))
                .thenReturn(Optional.of(request));
        when(careLocations.read(CareLocationStore.HOME, "elder", "Địa chỉ hồ sơ")).thenReturn(point);

        var loaded = service.read(actor, "request");
        assertThat(loaded.confirmed()).isFalse();

        var confirmed = service.confirm(actor, "request",
                new Confirmation("catalog", 0, 60_000, 30, start, "Địa chỉ hồ sơ", point));
        assertThat(confirmed.confirmed()).isTrue();
        assertThat(request.getManager()).isNotNull();
        assertThat(request.getBookingConfirmedAt()).isNotNull();
    }

    @Test
    void createsCustomTimeRangeBookingWithProportionalHourlyPrice() {
        option.setDurationMinutes(60);
        option.setPriceVnd(90_000);
        when(elders.findByIdAndFamilyMember_Id("elder", "family")).thenReturn(Optional.of(request.getElder()));
        when(requests.saveAndFlush(any(ServiceRequest.class))).thenAnswer(invocation -> {
            ServiceRequest created = invocation.getArgument(0);
            created.setId("custom-range-booking");
            return created;
        });

        assertThatThrownBy(() -> service.create(actor, "elder",
                new Confirmation("catalog", 0, 90_000, 120, start, "Địa chỉ mẫu", point)))
                .isInstanceOf(ConflictException.class);

        var booking = service.create(actor, "elder",
                new Confirmation("catalog", 0, 180_000, 120, start, "Địa chỉ mẫu", point));
        assertThat(booking.id()).isEqualTo("custom-range-booking");
        assertThat(booking.startsAt()).isEqualTo(start);
        assertThat(booking.endsAt()).isEqualTo(start.plusMinutes(120));
        assertThat(booking.priceVnd()).isEqualTo(180_000L);
        assertThat(booking.payment().amountVnd()).isEqualTo(180_000L);
    }

    @Test
    void confirmsPayLaterBookingWithoutPaymentAttemptAndStartsMatching() {
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu", point,
                com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER);
        when(careLocations.read(CareLocationStore.BOOKING, "request", "Địa chỉ mẫu")).thenReturn(point);

        var booking = service.confirm(actor, "request", input);
        assertThat(booking.confirmed()).isTrue();
        assertThat(booking.paymentMethod()).isEqualTo(com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER);
        assertThat(booking.payment()).isNull();
        assertThat(booking.paidAt()).isNull();
        assertThat(history).isEmpty();
        verify(events).publishEvent(new com.carenest.backend.service.CareBookingService.ReadyForMatching("request"));
    }

    @Test
    void elderAndFamilyShareBookingAndConcurrentPaymentLockBlocksSecondDevice() {
        var elderActor = new CustomUserDetails("elder", "0901111111", UserRole.ELDER, true, false, null, "Bà Lan");
        var familyActor = new CustomUserDetails("family", "0902222222", UserRole.FAMILY_MEMBER, true, false, null, "Anh Minh");
        when(requests.findByIdAndElder_Id("request", "elder")).thenReturn(Optional.of(request));
        when(requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id("request", "family", "family"))
                .thenReturn(Optional.of(request));
        when(requests.findElderRequestForUpdate("request", "elder")).thenReturn(Optional.of(request));
        when(careLocations.read(CareLocationStore.BOOKING, "request", "Địa chỉ mẫu")).thenReturn(point);

        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu", point);

        // Device 1 (Family) confirms and acquires PENDING payment lock
        var familyLocked = service.confirm(familyActor, "request", input, "device-family");
        assertThat(familyLocked.paymentLocked()).isTrue();
        assertThat(familyLocked.paymentLockedByOther()).isFalse();
        assertThat(familyLocked.paymentLockedByName()).contains("Người nhà");

        // Device 2 (Elder) opens the same booking -> sees lock held by Family
        var elderRead = service.read(elderActor, "request", "device-elder");
        assertThat(elderRead.paymentLocked()).isTrue();
        assertThat(elderRead.paymentLockedByOther()).isTrue();
        assertThat(elderRead.paymentLockedByName()).contains("Người nhà");

        // Device 2 (Elder) AND another phone logged into same Family account are blocked from paying
        assertThatThrownBy(() -> service.confirm(elderActor, "request", input, "device-elder"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("thiết bị khác");
        assertThatThrownBy(() -> service.retry(elderActor, "request", "device-elder"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("thiết bị khác");
        assertThatThrownBy(() -> service.resolveDemo(
                elderActor, "request", familyLocked.payment().id(), DemoOutcome.SUCCESS, "device-elder"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("thiết bị khác");
        assertThatThrownBy(() -> service.resolveDemo(
                familyActor, "request", familyLocked.payment().id(), DemoOutcome.SUCCESS, "device-family-2"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("thiết bị khác");

        // Device 1 completes payment -> booking paid once; Device 2 cannot pay afterwards
        var paid = service.resolveDemo(
                familyActor, "request", familyLocked.payment().id(), DemoOutcome.SUCCESS, "device-family");
        assertThat(paid.paidAt()).isNotNull();
        assertThat(paid.paymentLocked()).isFalse();
        assertThatThrownBy(() -> service.resolveDemo(
                elderActor, "request", familyLocked.payment().id(), DemoOutcome.SUCCESS, "device-elder"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("đã được thanh toán");
        assertThatThrownBy(() -> service.retry(elderActor, "request", "device-elder"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("đã được thanh toán");
        verify(events, times(1)).publishEvent(new Paid("request"));
    }

    @Test
    void elderCanTakeOverPaymentAfterFamilyCancelsAttempt() {
        var elderActor = new CustomUserDetails("elder", "0901111111", UserRole.ELDER, true, false, null, "Bà Lan");
        var familyActor = new CustomUserDetails("family", "0902222222", UserRole.FAMILY_MEMBER, true, false, null, "Anh Minh");
        when(requests.findByIdAndElder_Id("request", "elder")).thenReturn(Optional.of(request));
        when(requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id("request", "family", "family"))
                .thenReturn(Optional.of(request));
        when(requests.findElderRequestForUpdate("request", "elder")).thenReturn(Optional.of(request));
        when(careLocations.read(CareLocationStore.BOOKING, "request", "Địa chỉ mẫu")).thenReturn(point);

        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu", point);
        var attempt1 = service.confirm(familyActor, "request", input, "device-family");

        // Family cancels/fails attempt -> releases lock
        service.resolveDemo(familyActor, "request", attempt1.payment().id(), DemoOutcome.FAILURE, "device-family");
        assertThat(service.read(elderActor, "request", "device-elder").paymentLockedByOther()).isFalse();

        // Elder now starts a fresh attempt -> locks out Family phone
        var attempt2 = service.retry(elderActor, "request", "device-elder");
        assertThat(attempt2.paymentLocked()).isTrue();
        assertThat(attempt2.paymentLockedByOther()).isFalse();
        assertThat(attempt2.paymentLockedByName()).contains("Người cao tuổi");
        assertThat(service.read(familyActor, "request", "device-family").paymentLockedByOther()).isTrue();

        var paidByElder = service.resolveDemo(
                elderActor, "request", attempt2.payment().id(), DemoOutcome.SUCCESS, "device-elder");
        assertThat(paidByElder.paidAt()).isNotNull();
        verify(events, times(1)).publishEvent(new Paid("request"));
    }
}
