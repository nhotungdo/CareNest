package com.carenest.backend;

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
    private final CareBookingServiceImpl service =
            new CareBookingServiceImpl(requests, catalog, payments, environment, elders, events);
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
            attempt.setId("payment-" + history.size());
            history.add(attempt);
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

        var inProgress = service.read(actor, "request");
        assertThat(inProgress.checkedInAt()).isEqualTo(checkIn);
        assertThat(inProgress.checkedOutAt()).isNull();
        assertThat(inProgress.reviewable()).isFalse();
        assertThat(inProgress.careReport()).isNull();

        request.setStatus(ServiceRequestStatus.COMPLETED);
        request.setCheckedOutAt(checkOut);
        var completed = service.read(actor, "request");
        assertThat(completed.checkedOutAt()).isEqualTo(checkOut);
        assertThat(completed.reviewable()).isTrue();
        assertThat(completed.careReport()).isEqualTo(report);
    }

    @Test
    void failsRetriesAndPaysOnlyOnce() {
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu");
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
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu");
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
        assertThat(booking.id()).isEqualTo("new-booking");
        assertThat(booking.address()).isEqualTo("Địa chỉ mẫu");
        assertThat(booking.payment().status()).isEqualTo(Status.PENDING);
        assertThat(booking.paidAt()).isNull();
    }

    @Test
    void confirmsOlderVoiceDraftUsingElderHomeAddress() {
        request.getElder().setHomeAddress("Địa chỉ hồ sơ");
        request.setElderVoiceTranscript("Đặt dịch vụ ăn uống");
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ khác");

        var booking = service.confirm(actor, "request", input);
        assertThat(booking.address()).isEqualTo("Địa chỉ hồ sơ");
        assertThat(request.getServiceAddress()).isEqualTo("Địa chỉ hồ sơ");
        request.getElder().setHomeAddress("Địa chỉ hồ sơ mới");
        assertThat(service.confirm(actor, "request", input).address()).isEqualTo("Địa chỉ hồ sơ");
    }

    @Test
    void rejectsChangesToTheApprovedServiceOrStart() {
        assertThatThrownBy(() -> service.confirm(actor, "request",
                new Confirmation("other", 0, 60000, 30, start, "Địa chỉ mẫu")))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.confirm(actor, "request",
                new Confirmation("catalog", 0, 60000, 30, start.plusHours(1), "Địa chỉ mẫu")))
                .isInstanceOf(ConflictException.class);
        assertThat(history).isEmpty();
    }

    @Test
    void rejectsABookingLessThanTwoHoursAway() {
        var soon = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusMinutes(119);
        request.setRequestedTime(soon);
        var input = new Confirmation("catalog", 0, 60000, 30, soon, "Home address");
        assertThatThrownBy(() -> service.confirm(actor, "request", input)).isInstanceOf(BadRequestException.class);
        when(elders.findByIdAndFamilyMember_Id("elder", "family")).thenReturn(Optional.of(request.getElder()));
        assertThatThrownBy(() -> service.create(actor, "elder", input)).isInstanceOf(BadRequestException.class);
        assertThat(history).isEmpty();
    }

    @Test
    void blocksChangedQuoteAndOtherFamilyAndProduction() {
        var input = new Confirmation("catalog", 0, 60000, 30, start, "Địa chỉ mẫu");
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
                new Confirmation("catalog", 0, 200_000, 120, start, "Địa chỉ mẫu")))
                .isInstanceOf(ConflictException.class);

        option.setPriceVnd(100_000);
        var confirmed = service.confirm(actor, "request",
                new Confirmation("catalog", 0, 200_000, 120, start, "Địa chỉ mẫu"));
        assertThat(confirmed.priceVnd()).isEqualTo(200_000L);
        assertThat(confirmed.endsAt()).isEqualTo(start.plusMinutes(120));
        assertThat(confirmed.payment().amountVnd()).isEqualTo(200_000L);
    }
}
