package com.carenest.backend.service.impl;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.entity.BookingPaymentAttempt;
import com.carenest.backend.entity.BookingPaymentAttempt.Status;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.BookingPaymentAttemptRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CareBookingService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.data.domain.PageRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CareBookingServiceImpl implements CareBookingService {
    private final ServiceRequestRepository requests;
    private final CatalogServiceRepository catalog;
    private final BookingPaymentAttemptRepository payments;
    private final Environment environment;
    private final ElderRepository elders;
    private final ApplicationEventPublisher events;
    private final CareLocationStore careLocations;

    @Autowired(required = false)
    private ManagerRepository managers;

    @Autowired(required = false)
    private com.carenest.backend.service.CaregiverWalletService walletService;

    @Override
    public List<MatchingNotice> matchingNotices(CustomUserDetails actor) {
        requireFamily(actor);
        return requests.findMatchingNotices(actor.id(), PageRequest.of(0, 50)).stream()
                .map(r -> new MatchingNotice(r.getId(), r.getServiceName(), r.getRequestedTime(),
                        r.getMatchingWarnedAt(), r.getMatchingFailedAt()))
                .toList();
    }

    @Override
    public List<ServiceOption> catalog(CustomUserDetails actor) {
        requireFamily(actor);
        return catalog.findAllByActiveTrueOrderByNameAscCodeAsc().stream()
                .filter(s -> s.getPriceVnd() > 0)
                .map(s -> new ServiceOption(s.getId(), s.getName(), s.getDurationMinutes(), s.getPriceVnd()))
                .toList();
    }

    @Override
    public Booking read(CustomUserDetails actor, String id) {
        requireFamily(actor);
        var request = requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id(id, actor.id(), actor.id())
                .orElseThrow(ResourceNotFoundException::new);
        if (request.getStatus() != ServiceRequestStatus.IN_PROGRESS
                && request.getStatus() != ServiceRequestStatus.NOT_PERFORMED) {
            requireApproved(request);
        } else if (request.getStatus() == ServiceRequestStatus.IN_PROGRESS && !request.isPaymentReady()) {
            requireApproved(request);
        } else if (request.getStatus() == ServiceRequestStatus.NOT_PERFORMED && request.getMatchingFailedAt() == null) {
            requireApproved(request);
        }
        return view(request, latest(id), now());
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking confirm(CustomUserDetails actor, String id, Confirmation input) {
        requireDemo();
        var request = lock(actor, id);
        var time = now();
        var latest = latest(id);
        if (confirmed(request)) {
            if (sameConfirmation(request, input)) {
                return view(request, latest, time);
            }
            throw new ConflictException("Booking đã được xác nhận. Vui lòng tải lại thông tin.");
        }
        if (request.getDraftVersion() != input.version()) {
            throw new ConflictException("Yêu cầu đã thay đổi. Vui lòng tải lại.");
        }
        var requestedService = requestService(request);
        if (requestedService == null || !requestedService.getId().equals(input.catalogServiceId())
                || !request.getRequestedTime().equals(input.startsAt())) {
            throw new ConflictException("Dịch vụ và giờ thực hiện phải khớp yêu cầu đã duyệt.");
        }
        var service = validateConfirmation(input, time, request);
        return confirmBooking(request, input, service, time);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking create(CustomUserDetails actor, String elderId, Confirmation input) {
        requireFamily(actor);
        requireDemo();
        var elder = elders.findByIdAndFamilyMember_Id(elderId, actor.id())
                .orElseThrow(ResourceNotFoundException::new);
        var time = now();
        var service = validateConfirmation(input, time, null);
        var request = new ServiceRequest();
        request.setElder(elder);
        request.setFamilyMember(elder.getFamilyMember());
        request.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        request.setFamilyDecidedAt(time.withNano(0));
        return confirmBooking(request, input, service, time);
    }

    private CatalogService requestService(ServiceRequest request) {
        return request.getCatalogService() != null ? request.getCatalogService()
                : catalog.resolveRequestService(request.getServiceName()).orElse(null);
    }

    private CatalogService validateConfirmation(Confirmation input, LocalDateTime time, ServiceRequest existing) {
        var service = catalog.findForUpdate(input.catalogServiceId()).orElseThrow(ResourceNotFoundException::new);
        Integer agreedMinutes = customDurationMinutes(existing);
        if (agreedMinutes != null) {
            long expectedPrice = calculatePriceForDuration(service, agreedMinutes);
            if (!service.isActive() || agreedMinutes.intValue() != input.durationMinutes()
                    || expectedPrice != input.priceVnd()) {
                throw new ConflictException("Dịch vụ, giá hoặc thời lượng đã thay đổi. Vui lòng tải lại.");
            }
        } else if (existing == null) {
            long expectedPrice = calculatePriceForDuration(service, input.durationMinutes());
            if (!service.isActive() || input.durationMinutes() < 1 || input.durationMinutes() > 1440
                    || expectedPrice != input.priceVnd()) {
                throw new ConflictException("Dịch vụ, giá hoặc thời lượng đã thay đổi. Vui lòng tải lại.");
            }
        } else if (!service.isActive() || service.getPriceVnd() != input.priceVnd()
                || service.getDurationMinutes() != input.durationMinutes()) {
            throw new ConflictException("Dịch vụ, giá hoặc thời lượng đã thay đổi. Vui lòng tải lại.");
        }
        if (input.startsAt().isBefore(time.withNano(0).plus(MINIMUM_BOOKING_NOTICE))) {
            throw new BadRequestException("Vui lòng đặt lịch trước giờ chăm sóc ít nhất 2 giờ.");
        }
        return service;
    }

    public static long calculatePriceForDuration(CatalogService service, int durationMinutes) {
        int baseMinutes = Math.max(1, service.getDurationMinutes());
        if (durationMinutes == baseMinutes) {
            return service.getPriceVnd();
        }
        double raw = service.getPriceVnd() * (durationMinutes / (double) baseMinutes);
        return Math.max(1000L, Math.round(raw / 1000.0) * 1000L);
    }

    private Integer customDurationMinutes(ServiceRequest request) {
        if (request == null || request.getScheduledEnd() == null || request.getRequestedTime() == null
                || request.getBookedPriceVnd() == null) {
            return null;
        }
        long mins = Duration.between(request.getRequestedTime(), request.getScheduledEnd()).toMinutes();
        if (mins < 1 || mins > 1440) {
            return null;
        }
        return (int) mins;
    }

    private Booking confirmBooking(ServiceRequest request, Confirmation input, CatalogService service,
            LocalDateTime time) {
        var manager = resolveManager(request.getElder());
        if (manager == null) {
            throw new ConflictException("Hồ sơ người cao tuổi chưa có Manager điều phối.");
        }
        request.setBookingConfirmedAt(time.withNano(0));
        request.setManager(manager);
        request.setCatalogService(service);
        request.setServiceName(service.getName());
        request.setRequestedTime(input.startsAt());
        int duration = input.durationMinutes() > 0 ? input.durationMinutes() : service.getDurationMinutes();
        long price = input.priceVnd() > 0 ? input.priceVnd() : service.getPriceVnd();
        request.setScheduledEnd(input.startsAt().plusMinutes(duration));
        request.setBookedPriceVnd(price);
        var resolvedMode = input.paymentMode() != null
                ? input.paymentMode()
                : (request.getPaymentMode() != null ? request.getPaymentMode() : ServiceRequest.PaymentMode.ONLINE);
        request.setPaymentMode(resolvedMode);
        if (walletService != null && price > 0) {
            var split = walletService.calculateSplit(price);
            request.setPlatformFeeVnd(split.platformFeeVnd());
            request.setCaregiverPayoutVnd(split.caregiverNetVnd());
        }
        var address = confirmationAddress(request, input);
        if (input.servicePoint() != null && !Objects.equals(address, input.address().strip())) {
            throw new ConflictException("Địa chỉ thực hiện đã thay đổi. Vui lòng tải lại và xác nhận vị trí.");
        }
        request.setServiceAddress(address);
        var point = input.servicePoint() == null ? homePoint(request, address) : input.servicePoint();
        if (point == null) {
            throw new BadRequestException("Vui lòng xác nhận vị trí thực hiện ca trên bản đồ.");
        }
        if (!point.valid()) {
            throw new BadRequestException("Tọa độ địa điểm chăm sóc không hợp lệ.");
        }
        request.setWatchRejectionSeenAt(null);
        requests.saveAndFlush(request);
        careLocations.save(CareLocationStore.BOOKING, request.getId(), request.getServiceAddress(), point);
        if (resolvedMode == ServiceRequest.PaymentMode.DIRECT_CAREGIVER) {
            events.publishEvent(new Paid(request.getId()));
            return view(request, null, time);
        }
        var attempt = createAttempt(request, time);
        return view(request, attempt, time);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = ConflictException.class)
    public Booking retry(CustomUserDetails actor, String id) {
        requireDemo();
        var request = lock(actor, id);
        var time = now();
        var attempt = latest(id);
        if (request.isDirectPayment()) {
            throw new ConflictException("Đơn thanh toán trực tiếp cho Caregiver không cần quét QR online.");
        }
        if (request.getPaidAt() != null) {
            return view(request, attempt, time);
        }
        if (!confirmed(request)) {
            throw new ConflictException("Booking chưa xác nhận hoặc đã đến giờ thực hiện.");
        }
        if (!request.getRequestedTime().minusHours(1).isAfter(time)) {
            expireOverdueUnpaid(request, attempt, time);
            throw new ConflictException("Đã quá thời gian thanh toán để hệ thống kịp tìm người chăm sóc.");
        }
        expire(attempt, time);
        if (attempt == null || attempt.getStatus() != Status.PENDING) {
            attempt = createAttempt(request, time);
        }
        return view(request, attempt, time);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = ConflictException.class)
    public Booking resolveDemo(CustomUserDetails actor, String id, String attemptId, DemoOutcome outcome) {
        requireDemo();
        var request = lock(actor, id);
        if (request.isDirectPayment()) {
            throw new ConflictException("Đơn thanh toán trực tiếp cho Caregiver không cần quét QR online.");
        }
        var attempt = payments.findByIdAndRequest_Id(attemptId, id).orElseThrow(ResourceNotFoundException::new);
        var time = now();
        var latest = latest(id);
        if (request.getPaidAt() == null && !request.getRequestedTime().minusHours(1).isAfter(time)) {
            expireOverdueUnpaid(request, attempt, time);
            throw new ConflictException("Đã quá thời gian thanh toán để hệ thống kịp tìm người chăm sóc.");
        }
        expire(attempt, time);
        if (attempt.getStatus() != Status.PENDING || request.getPaidAt() != null) {
            return view(request, latest, time);
        }
        if (latest == null || !attemptId.equals(latest.getId())
                || !confirmed(request) || attempt.getAmountVnd() != request.getBookedPriceVnd()) {
            throw new ConflictException("Phiên thanh toán không còn hợp lệ.");
        }
        attempt.setResolvedAt(time);
        if (outcome == DemoOutcome.SUCCESS) {
            attempt.setStatus(Status.SUCCEEDED);
            request.setPaidAt(time.withNano(0));
            if (request.getManager() == null) {
                request.setManager(resolveManager(request.getElder()));
            }
            if (request.getBookingConfirmedAt() == null) {
                request.setBookingConfirmedAt(time.withNano(0));
            }
            String address = draftAddress(request);
            if (address != null && !address.isBlank()
                    && careLocations.read(CareLocationStore.BOOKING, request.getId(), address) == null) {
                var fallbackPoint = homePoint(request, address);
                if (fallbackPoint != null) {
                    careLocations.save(CareLocationStore.BOOKING, request.getId(), address, fallbackPoint);
                }
            }
            request.setWatchRejectionSeenAt(null);
            if (walletService != null) {
                walletService.recordBookingPayment(request, time);
            }
            events.publishEvent(new Paid(request.getId()));
        } else {
            attempt.setStatus(Status.FAILED);
        }
        return view(request, attempt, time);
    }

    private void expireOverdueUnpaid(ServiceRequest request, BookingPaymentAttempt attempt, LocalDateTime time) {
        if (attempt != null && attempt.getStatus() == Status.PENDING) {
            attempt.setStatus(Status.EXPIRED);
            attempt.setResolvedAt(time);
            payments.save(attempt);
        }
        request.setStatus(ServiceRequestStatus.NOT_PERFORMED);
        request.setMatchingState(ServiceRequest.MatchingState.MATCHING_FAILED);
        request.setMatchingReason(ServiceRequestServiceImpl.PAYMENT_TIMEOUT_REASON);
        request.setMatchingFailedAt(time);
        request.setMatchingNextAt(null);
        request.setWatchRejectionSeenAt(null);
    }

    private ServiceRequest lock(CustomUserDetails actor, String id) {
        requireFamily(actor);
        var request = requests.findFamilyDraftForUpdate(id, actor.id()).orElseThrow(ResourceNotFoundException::new);
        var family = request.getElder().getFamilyMember();
        if (family == null || !actor.id().equals(family.getId())) {
            throw new ResourceNotFoundException();
        }
        requireApproved(request);
        return request;
    }

    private void requireApproved(ServiceRequest request) {
        var status = request.getStatus();
        if (status != ServiceRequestStatus.FAMILY_APPROVED && status != ServiceRequestStatus.ASSIGNED
                && status != ServiceRequestStatus.COMPLETED) {
            throw new ConflictException("Yêu cầu chưa được gia đình duyệt.");
        }
    }

    private void requireFamily(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.FAMILY_MEMBER) {
            throw new ForbiddenException();
        }
    }

    private boolean demoEnabled() {
        return environment.matchesProfiles("(dev | test) & !prod & !production");
    }

    private void requireDemo() {
        if (!demoEnabled()) {
            throw new ForbiddenException();
        }
    }

    private BookingPaymentAttempt latest(String id) {
        return payments.findFirstByRequest_IdOrderByCreatedAtDescIdDesc(id).orElse(null);
    }

    private boolean confirmed(ServiceRequest request) {
        return request.getPaidAt() != null || ((request.getBookingConfirmedAt() != null
                || (request.getId() != null
                        && payments.findFirstByRequest_IdOrderByCreatedAtDescIdDesc(request.getId()).isPresent()))
                && request.getCatalogService() != null && request.getBookedPriceVnd() != null
                && request.getScheduledEnd() != null && request.getServiceAddress() != null
                && !request.getServiceAddress().isBlank());
    }

    private Manager resolveManager(Elder elder) {
        if (elder == null) {
            return null;
        }
        if (elder.getManagedByManager() != null) {
            return elder.getManagedByManager();
        }
        if (managers == null) {
            return null;
        }
        var manager = managers.findFirstByAccountStatusOrderByCreatedAtAscIdAsc(AccountStatus.ACTIVE).orElse(null);
        if (manager != null) {
            elder.setManagedByManager(manager);
        }
        return manager;
    }

    private boolean sameConfirmation(ServiceRequest request, Confirmation input) {
        return request.getCatalogService() != null
                && request.getCatalogService().getId().equals(input.catalogServiceId())
                && request.getRequestedTime().equals(input.startsAt())
                && Objects.equals(request.getBookedPriceVnd(), input.priceVnd())
                && Objects.equals(request.getServiceAddress(), confirmationAddress(request, input))
                && (input.paymentMode() == null || input.paymentMode() == request.getPaymentMode())
                && (input.servicePoint() == null || input.servicePoint().equals(
                        careLocations.read(CareLocationStore.BOOKING, request.getId(), request.getServiceAddress())))
                && request.getScheduledEnd() != null
                && request.getScheduledEnd().equals(input.startsAt().plusMinutes(input.durationMinutes()));
    }

    private String confirmationAddress(ServiceRequest request, Confirmation input) {
        if (request.getSmartwatch() != null || request.getElderVoiceTranscript() != null) {
            return draftAddress(request);
        }
        return input.address().strip();
    }

    private LocationPoint homePoint(ServiceRequest request, String address) {
        var elder = request.getElder();
        return Objects.equals(address, elder.getHomeAddress())
                ? careLocations.read(CareLocationStore.HOME, elder.getId(), address) : null;
    }

    private String draftAddress(ServiceRequest request) {
        var address = request.getServiceAddress();
        return address == null || address.isBlank() ? request.getElder().getHomeAddress() : address;
    }

    private BookingPaymentAttempt createAttempt(ServiceRequest request, LocalDateTime time) {
        var attempt = new BookingPaymentAttempt();
        attempt.setRequest(request);
        attempt.setAmountVnd(request.getBookedPriceVnd());
        attempt.setStatus(Status.PENDING);
        attempt.setCreatedAt(time);
        var limit = time.plusMinutes(15);
        attempt.setExpiresAt(limit.isBefore(request.getRequestedTime()) ? limit : request.getRequestedTime());
        return payments.save(attempt);
    }

    private void expire(BookingPaymentAttempt attempt, LocalDateTime time) {
        if (attempt != null && status(attempt, time) == Status.EXPIRED && attempt.getStatus() == Status.PENDING) {
            attempt.setStatus(Status.EXPIRED);
            attempt.setResolvedAt(time);
        }
    }

    private Status status(BookingPaymentAttempt attempt, LocalDateTime time) {
        return attempt.getStatus() == Status.PENDING && !attempt.getExpiresAt().isAfter(time)
                ? Status.EXPIRED : attempt.getStatus();
    }

    private Booking view(ServiceRequest request, BookingPaymentAttempt attempt, LocalDateTime time) {
        String address = draftAddress(request);
        var service = requestService(request);
        Integer customMinutes = customDurationMinutes(request);
        int optionMinutes = customMinutes != null ? customMinutes
                : (service != null ? service.getDurationMinutes() : 0);
        long optionPrice = customMinutes != null && service != null
                ? calculatePriceForDuration(service, customMinutes)
                : (service != null ? service.getPriceVnd() : 0);
        var option = service != null && service.isActive() && service.getPriceVnd() > 0
                ? new ServiceOption(service.getId(), service.getName(), optionMinutes, optionPrice)
                : null;
        return new Booking(request.getId(), request.getDraftVersion(), request.getServiceName(),
                request.getElder().getFullName(), service == null ? null : service.getId(),
                request.getRequestedTime(), request.getScheduledEnd(), address, request.getBookedPriceVnd(),
                request.getPaidAt(), confirmed(request), demoEnabled(),
                attempt == null ? null : new Payment(attempt.getId(), status(attempt, time), attempt.getAmountVnd(), attempt.getExpiresAt()), option,
                request.getMatchingState().name(), request.getMatchingWarnedAt(),
                request.getCheckedInAt(), request.getCheckedOutAt(), request.isReviewable(),
                request.getCheckedOutAt() == null ? null : request.getCareReport(),
                request.familyCareProgress(),
                confirmed(request) ? careLocations.read(CareLocationStore.BOOKING, request.getId(), address)
                        : homePoint(request, address),
                request.getPaymentMode() != null ? request.getPaymentMode() : ServiceRequest.PaymentMode.ONLINE);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(CaregiverSchedule.WORK_ZONE).truncatedTo(ChronoUnit.MICROS);
    }
}
