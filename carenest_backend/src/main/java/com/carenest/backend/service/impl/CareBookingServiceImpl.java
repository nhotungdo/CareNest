package com.carenest.backend.service.impl;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.entity.BookingPaymentAttempt;
import com.carenest.backend.entity.BookingPaymentAttempt.Status;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.BookingPaymentMethod;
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
        var role = requireCustomer(actor);
        var list = role == UserRole.ELDER
                ? requests.findMatchingNoticesForElder(actor.id(), PageRequest.of(0, 50))
                : requests.findMatchingNotices(actor.id(), PageRequest.of(0, 50));
        return list.stream()
                .map(r -> new MatchingNotice(r.getId(), r.getServiceName(), r.getRequestedTime(),
                        r.getMatchingWarnedAt(), r.getMatchingFailedAt()))
                .toList();
    }

    @Override
    public List<ServiceOption> catalog(CustomUserDetails actor) {
        requireCustomer(actor);
        return catalog.findAllByActiveTrueOrderByNameAscCodeAsc().stream()
                .filter(s -> s.getPriceVnd() > 0)
                .map(s -> new ServiceOption(s.getId(), s.getName(), s.getDurationMinutes(), s.getPriceVnd()))
                .toList();
    }

    @Override
    public Booking read(CustomUserDetails actor, String id) {
        return read(actor, id, null);
    }

    @Override
    public Booking read(CustomUserDetails actor, String id, String paymentDeviceId) {
        var role = requireCustomer(actor);
        var request = (role == UserRole.ELDER
                ? requests.findByIdAndElder_Id(id, actor.id())
                : requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id(id, actor.id(), actor.id()))
                .orElseThrow(ResourceNotFoundException::new);
        if (request.getStatus() != ServiceRequestStatus.IN_PROGRESS
                && request.getStatus() != ServiceRequestStatus.NOT_PERFORMED) {
            requireApproved(request);
        } else if (request.getStatus() == ServiceRequestStatus.IN_PROGRESS && !request.isPaymentReady()) {
            requireApproved(request);
        } else if (request.getStatus() == ServiceRequestStatus.NOT_PERFORMED && request.getMatchingFailedAt() == null) {
            requireApproved(request);
        }
        return view(request, latest(id), now(), actor, paymentDeviceId);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking confirm(CustomUserDetails actor, String id, Confirmation input) {
        return confirm(actor, id, input, null);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking confirm(CustomUserDetails actor, String id, Confirmation input, String paymentDeviceId) {
        requireDemo();
        var request = lock(actor, id);
        var time = now();
        var latest = latest(id);
        expireAndSave(latest, time);
        if (confirmed(request)) {
            if (request.getPaidAt() != null) {
                throw new ConflictException("Đơn dịch vụ đã được thanh toán. Vui lòng tải lại thông tin.");
            }
            if (latest != null && status(latest, time) == Status.PENDING
                    && !isSamePayer(latest, actor, paymentDeviceId)) {
                throw new ConflictException(lockedByOtherMessage(latest));
            }
            if (sameConfirmation(request, input)) {
                return view(request, latest, time, actor, paymentDeviceId);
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
        return confirmBooking(request, input, service, time, actor, paymentDeviceId);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking create(CustomUserDetails actor, String elderId, Confirmation input) {
        return create(actor, elderId, input, null);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Booking create(CustomUserDetails actor, String elderId, Confirmation input, String paymentDeviceId) {
        var role = requireCustomer(actor);
        requireDemo();
        Elder elder;
        if (role == UserRole.ELDER) {
            if (!actor.id().equals(elderId)) {
                throw new ResourceNotFoundException();
            }
            elder = elders.findById(elderId).orElseThrow(ResourceNotFoundException::new);
        } else {
            elder = elders.findByIdAndFamilyMember_Id(elderId, actor.id())
                    .orElseThrow(ResourceNotFoundException::new);
        }
        var time = now();
        var service = validateConfirmation(input, time, null);
        var request = new ServiceRequest();
        request.setElder(elder);
        request.setFamilyMember(elder.primaryGuardian());
        request.setStatus(ServiceRequestStatus.FAMILY_APPROVED);
        request.setFamilyDecidedAt(time.withNano(0));
        return confirmBooking(request, input, service, time, actor, paymentDeviceId);
    }

    private com.carenest.backend.entity.Elder throwNotFoundElder() {
        throw new ResourceNotFoundException();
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
            LocalDateTime time, CustomUserDetails actor, String paymentDeviceId) {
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
        BookingPaymentMethod method = input.paymentMethod() != null
                ? input.paymentMethod()
                : (request.getPaymentMethod() != null ? request.getPaymentMethod() : BookingPaymentMethod.PAY_NOW);
        request.setPaymentMethod(method);
        if (method == BookingPaymentMethod.PAY_LATER) {
            request.setWatchRejectionSeenAt(null);
        }
        requests.saveAndFlush(request);
        careLocations.save(CareLocationStore.BOOKING, request.getId(), request.getServiceAddress(), point);
        if (method == BookingPaymentMethod.PAY_LATER) {
            events.publishEvent(new ReadyForMatching(request.getId()));
            return view(request, null, time, actor, paymentDeviceId);
        }
        var attempt = createAttempt(request, time, actor, paymentDeviceId);
        return view(request, attempt, time, actor, paymentDeviceId);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = ConflictException.class)
    public Booking retry(CustomUserDetails actor, String id) {
        return retry(actor, id, null);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = ConflictException.class)
    public Booking retry(CustomUserDetails actor, String id, String paymentDeviceId) {
        requireDemo();
        var request = lock(actor, id);
        var time = now();
        var attempt = latest(id);
        expireAndSave(attempt, time);
        if (request.getPaidAt() != null) {
            throw new ConflictException("Đơn dịch vụ đã được thanh toán. Vui lòng tải lại trạng thái.");
        }
        if (request.getPaymentMethod() == BookingPaymentMethod.PAY_LATER) {
            return view(request, attempt, time, actor, paymentDeviceId);
        }
        if (!confirmed(request)) {
            throw new ConflictException("Booking chưa xác nhận hoặc đã đến giờ thực hiện.");
        }
        if (!request.getRequestedTime().minusHours(1).isAfter(time)) {
            expireOverdueUnpaid(request, attempt, time);
            throw new ConflictException("Đã quá thời gian thanh toán để hệ thống kịp tìm người chăm sóc.");
        }
        if (attempt != null && status(attempt, time) == Status.PENDING) {
            if (!isSamePayer(attempt, actor, paymentDeviceId)) {
                throw new ConflictException(lockedByOtherMessage(attempt));
            }
            return view(request, attempt, time, actor, paymentDeviceId);
        }
        attempt = createAttempt(request, time, actor, paymentDeviceId);
        return view(request, attempt, time, actor, paymentDeviceId);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = ConflictException.class)
    public Booking resolveDemo(CustomUserDetails actor, String id, String attemptId, DemoOutcome outcome) {
        return resolveDemo(actor, id, attemptId, outcome, null);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = ConflictException.class)
    public Booking resolveDemo(CustomUserDetails actor, String id, String attemptId, DemoOutcome outcome,
            String paymentDeviceId) {
        requireDemo();
        var request = lock(actor, id);
        if (request.isDirectPayment()) {
            throw new ConflictException("Đơn thanh toán trực tiếp cho Caregiver không cần quét QR online.");
        }
        var attempt = payments.findByIdAndRequest_Id(attemptId, id).orElseThrow(ResourceNotFoundException::new);
        var time = now();
        var latest = latest(id);
        expireAndSave(attempt, time);
        if (request.getPaidAt() == null && !request.getRequestedTime().minusHours(1).isAfter(time)) {
            expireOverdueUnpaid(request, attempt, time);
            throw new ConflictException("Đã quá thời gian thanh toán để hệ thống kịp tìm người chăm sóc.");
        }
        if (request.getPaidAt() != null) {
            if (outcome == DemoOutcome.FAILURE
                    && attempt.getStatus() == Status.SUCCEEDED
                    && isSamePayer(attempt, actor, paymentDeviceId)) {
                return view(request, latest, time, actor, paymentDeviceId);
            }
            throw new ConflictException("Đơn dịch vụ đã được thanh toán. Chỉ một thiết bị được thanh toán.");
        }
        if (attempt.getStatus() == Status.PENDING && !isSamePayer(attempt, actor, paymentDeviceId)) {
            throw new ConflictException(lockedByOtherMessage(attempt));
        }
        if (attempt.getStatus() != Status.PENDING) {
            if (!isSamePayer(attempt, actor, paymentDeviceId)) {
                throw new ConflictException("Phiên thanh toán không thuộc thiết bị này hoặc đã kết thúc.");
            }
            return view(request, latest, time, actor, paymentDeviceId);
        }
        if (latest == null || !attemptId.equals(latest.getId())
                || !confirmed(request) || attempt.getAmountVnd() != request.getBookedPriceVnd()) {
            throw new ConflictException("Phiên thanh toán không còn hợp lệ.");
        }
        stampPayerIfMissing(attempt, request, actor, paymentDeviceId);
        attempt.setResolvedAt(time);
        if (outcome == DemoOutcome.SUCCESS) {
            attempt.setStatus(Status.SUCCEEDED);
            payments.save(attempt);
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
            payments.save(attempt);
        }
        return view(request, attempt, time, actor, paymentDeviceId);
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
        var role = requireCustomer(actor);
        if (role == UserRole.ELDER) {
            var request = requests.findElderRequestForUpdate(id, actor.id()).orElseThrow(ResourceNotFoundException::new);
            requireApproved(request);
            return request;
        }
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

    private UserRole requireCustomer(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.ELDER)) {
            throw new ForbiddenException();
        }
        return actor.role();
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
        BookingPaymentMethod requestedMethod = input.paymentMethod() != null
                ? input.paymentMethod() : BookingPaymentMethod.PAY_NOW;
        BookingPaymentMethod currentMethod = request.getPaymentMethod() != null
                ? request.getPaymentMethod() : BookingPaymentMethod.PAY_NOW;
        return request.getCatalogService() != null
                && request.getCatalogService().getId().equals(input.catalogServiceId())
                && request.getRequestedTime().equals(input.startsAt())
                && Objects.equals(request.getBookedPriceVnd(), input.priceVnd())
                && Objects.equals(request.getServiceAddress(), confirmationAddress(request, input))
                && currentMethod == requestedMethod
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

    private BookingPaymentAttempt createAttempt(ServiceRequest request, LocalDateTime time,
            CustomUserDetails actor, String paymentDeviceId) {
        var attempt = new BookingPaymentAttempt();
        attempt.setRequest(request);
        attempt.setAmountVnd(request.getBookedPriceVnd());
        attempt.setStatus(Status.PENDING);
        attempt.setCreatedAt(time);
        var limit = time.plusMinutes(15);
        attempt.setExpiresAt(limit.isBefore(request.getRequestedTime()) ? limit : request.getRequestedTime());
        stampPayerIfMissing(attempt, request, actor, paymentDeviceId);
        return payments.save(attempt);
    }

    private void expireAndSave(BookingPaymentAttempt attempt, LocalDateTime time) {
        if (attempt != null && status(attempt, time) == Status.EXPIRED && attempt.getStatus() == Status.PENDING) {
            attempt.setStatus(Status.EXPIRED);
            attempt.setResolvedAt(time);
            payments.save(attempt);
        }
    }

    private Status status(BookingPaymentAttempt attempt, LocalDateTime time) {
        return attempt.getStatus() == Status.PENDING && !attempt.getExpiresAt().isAfter(time)
                ? Status.EXPIRED : attempt.getStatus();
    }

    private static String normalizeDeviceId(String paymentDeviceId) {
        if (paymentDeviceId == null) {
            return null;
        }
        String trimmed = paymentDeviceId.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void stampPayerIfMissing(BookingPaymentAttempt attempt, ServiceRequest request,
            CustomUserDetails actor, String paymentDeviceId) {
        if (actor != null && attempt.getPayerActorId() == null) {
            attempt.setPayerActorId(actor.id());
            attempt.setPayerRole(actor.role());
            attempt.setPayerName(resolvePayerName(actor, request));
        }
        if (attempt.getPayerDeviceId() == null) {
            attempt.setPayerDeviceId(normalizeDeviceId(paymentDeviceId));
        }
    }

    private static String resolvePayerName(CustomUserDetails actor, ServiceRequest request) {
        if (actor.role() == UserRole.ELDER) {
            String name = actor.fullName();
            if ((name == null || name.isBlank()) && request.getElder() != null) {
                name = request.getElder().getFullName();
            }
            return (name != null && !name.isBlank())
                    ? "Người cao tuổi (" + name.strip() + ")"
                    : "Người cao tuổi";
        }
        String name = actor.fullName();
        if ((name == null || name.isBlank()) && request.getFamilyMember() != null) {
            name = request.getFamilyMember().getFullName();
        }
        return (name != null && !name.isBlank())
                ? "Người nhà (" + name.strip() + ")"
                : "Người nhà";
    }

    private static boolean isSamePayer(BookingPaymentAttempt attempt, CustomUserDetails actor, String paymentDeviceId) {
        if (attempt == null || attempt.getPayerActorId() == null) {
            return true;
        }
        if (actor == null || !Objects.equals(attempt.getPayerActorId(), actor.id())) {
            return false;
        }
        if (attempt.getPayerRole() != null && attempt.getPayerRole() != actor.role()) {
            return false;
        }
        String lockDevice = normalizeDeviceId(attempt.getPayerDeviceId());
        String reqDevice = normalizeDeviceId(paymentDeviceId);
        if (lockDevice != null) {
            return Objects.equals(lockDevice, reqDevice);
        }
        return true;
    }

    private static String lockOwnerLabel(BookingPaymentAttempt attempt) {
        if (attempt != null && attempt.getPayerName() != null && !attempt.getPayerName().isBlank()) {
            return attempt.getPayerName();
        }
        return attempt != null && attempt.getPayerRole() == UserRole.ELDER ? "Người cao tuổi" : "Người nhà";
    }

    private static String lockedByOtherMessage(BookingPaymentAttempt attempt) {
        return "Đang có thiết bị khác (" + lockOwnerLabel(attempt)
                + ") thực hiện thanh toán. Chỉ một thiết bị được thanh toán tại một thời điểm.";
    }

    private Booking view(ServiceRequest request, BookingPaymentAttempt attempt, LocalDateTime time,
            CustomUserDetails actor, String paymentDeviceId) {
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
        boolean activeLock = attempt != null
                && status(attempt, time) == Status.PENDING
                && request.getPaidAt() == null;
        boolean lockedByOther = activeLock && !isSamePayer(attempt, actor, paymentDeviceId);
        String lockedByName = activeLock ? lockOwnerLabel(attempt) : null;
        LocalDateTime lockExpiresAt = activeLock ? attempt.getExpiresAt() : null;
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
                request.getPaymentMethod() != null ? request.getPaymentMethod() : BookingPaymentMethod.PAY_NOW,
                activeLock, lockedByOther, lockedByName, lockExpiresAt);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(CaregiverSchedule.WORK_ZONE).truncatedTo(ChronoUnit.MICROS);
    }
}
