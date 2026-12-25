package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServiceRequestResponse;
import com.carenest.backend.entity.AiCompanionSetting;
import com.carenest.backend.entity.AiVoiceProfile;
import com.carenest.backend.entity.BookingPaymentAttempt;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.AiCompanionSettingRepository;
import com.carenest.backend.repository.AiVoiceProfileRepository;
import com.carenest.backend.repository.BookingPaymentAttemptRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServiceRequestService;
import static com.carenest.backend.service.CareBookingService.MINIMUM_BOOKING_NOTICE;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceRequestServiceImpl implements ServiceRequestService {
    public static final String PAYMENT_TIMEOUT_REASON = "PAYMENT_TIMEOUT_FOR_MATCHING";
    private static final Duration MATCHING_DEADLINE_BUFFER = Duration.ofHours(1);

    private final ServiceRequestRepository repository;
    private final CatalogServiceRepository catalog;

    @Autowired(required = false)
    private AiCompanionSettingRepository companionSettings;

    @Autowired(required = false)
    private AiVoiceProfileRepository voiceProfiles;

    @Autowired(required = false)
    private GoogleCloudSpeechClient speechClient;

    @Autowired(required = false)
    private BookingPaymentAttemptRepository paymentAttempts;

    @Autowired(required = false)
    private GeminiClient geminiClient;

    private final ConcurrentHashMap<String, String> assignedVoicePromptCache = new ConcurrentHashMap<>();

    public void setWatchNotificationDependencies(
            AiCompanionSettingRepository companionSettings,
            AiVoiceProfileRepository voiceProfiles,
            GoogleCloudSpeechClient speechClient,
            BookingPaymentAttemptRepository paymentAttempts) {
        this.companionSettings = companionSettings;
        this.voiceProfiles = voiceProfiles;
        this.speechClient = speechClient;
        this.paymentAttempts = paymentAttempts;
    }

    public void setGeminiClient(GeminiClient geminiClient) {
        this.geminiClient = geminiClient;
    }

    @Override
    public PageResponse<ServiceRequestResponse> list(CustomUserDetails actor, int page, int size, boolean pendingFirst) {
        var pageRequest = ApiPage.of(page, size);
        var requests = switch (actor.role()) {
            case FAMILY_MEMBER -> pendingFirst
                    ? repository.findForGuardianReview(actor.id(), now(), pageRequest)
                    : repository.findByGuardianRequestAndElder(actor.id(), now(), pageRequest);
            case ELDER -> pendingFirst
                    ? repository.findForElderReview(actor.id(), now(), pageRequest)
                    : repository.findByElderRequest(actor.id(), now(), pageRequest);
            case MANAGER -> repository.findByManager_IdAndElder_ManagedByManager_Id(
                    actor.id(), actor.id(), pageRequest);
            case CAREGIVER -> repository.findByCaregiver_IdAndStatusIn(actor.id(),
                    EnumSet.of(ServiceRequestStatus.ASSIGNED, ServiceRequestStatus.COMPLETED), pageRequest);
            default -> throw new ForbiddenException();
        };
        return PageResponse.from(requests.map(this::toResponse));
    }

    @Override
    public Draft detail(CustomUserDetails actor, String id) {
        var role = requireCustomer(actor);
        var request = (role == UserRole.ELDER
                ? repository.findByIdAndElder_Id(id, actor.id())
                : repository.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id(id, actor.id(), actor.id()))
                .orElseThrow(ResourceNotFoundException::new);
        requireAvailableDraft(request, now());
        return draft(request);
    }

    @Override
    @Transactional
    public Draft decide(CustomUserDetails actor, String id, long version, Decision decision, String reason,
            LocalDateTime startsAt) {
        var role = requireCustomer(actor);
        var request = (role == UserRole.ELDER
                ? repository.findElderRequestForUpdate(id, actor.id())
                : repository.findFamilyDraftForUpdate(id, actor.id()))
                .orElseThrow(ResourceNotFoundException::new);
        if (role == UserRole.FAMILY_MEMBER) {
            var currentFamily = request.getElder().getFamilyMember();
            if (currentFamily == null || !actor.id().equals(currentFamily.getId())) {
                throw new ResourceNotFoundException();
            }
        }
        var target = decision == Decision.APPROVE
                ? ServiceRequestStatus.FAMILY_APPROVED : ServiceRequestStatus.FAMILY_REJECTED;
        String rejection = decision == Decision.REJECT && reason != null ? reason.strip() : null;
        if (decision == Decision.REJECT && (rejection == null || rejection.isEmpty() || rejection.length() > 500)) {
            throw new BadRequestException("Vui lòng nhập lý do từ chối, tối đa 500 ký tự.");
        }
        if (decision == Decision.REJECT && startsAt != null) {
            throw new BadRequestException("Chỉ có thể đổi giờ khi duyệt yêu cầu.");
        }
        var selectedStart = startsAt == null ? request.getRequestedTime() : startsAt.withNano(0);
        if (request.getStatus() == target && request.getFamilyDecidedAt() != null
                && version == request.getDraftVersion() - 1
                && Objects.equals(rejection, request.getFamilyRejectionReason())
                && (startsAt == null || Objects.equals(selectedStart, request.getRequestedTime()))) {
            return draft(request);
        }
        if (request.getStatus() != ServiceRequestStatus.DRAFT_WAITING_FAMILY
                || request.getDraftVersion() != version) {
            throw new ConflictException("Yêu cầu đã thay đổi. Vui lòng tải lại trước khi quyết định.");
        }
        var decisionTime = now();
        requireAvailableDraft(request, decisionTime);
        if (decision == Decision.APPROVE) {
            if (selectedStart == null || selectedStart.isBefore(decisionTime.withNano(0).plus(MINIMUM_BOOKING_NOTICE))) {
                throw new BadRequestException("Vui lòng chọn giờ bắt đầu cách hiện tại ít nhất 2 giờ để tiếp tục thanh toán.");
            }
            var service = requestService(request);
            if (service == null || !service.isActive() || service.getPriceVnd() <= 0) {
                throw new ConflictException("Dịch vụ chưa xác định hoặc không còn cung cấp. Vui lòng từ chối và tạo yêu cầu mới.");
            }
            request.setRequestedTime(selectedStart);
            request.setCatalogService(service);
            request.setServiceName(service.getName());
        }
        request.setStatus(target);
        request.setFamilyRejectionReason(rejection);
        request.setFamilyDecidedAt(decisionTime);
        repository.flush();
        return draft(request);
    }

    @Override
    public List<RejectionNotice> rejections(CustomUserDetails actor) {
        requireRole(actor, UserRole.ELDER);
        List<RejectionNotice> notices = new ArrayList<>();
        List<ServiceRequest> familyRejected = repository
                .findTop10ByElder_IdAndStatusAndFamilyRejectionReasonIsNotNullAndWatchRejectionSeenAtIsNullOrderByFamilyDecidedAtAsc(
                        actor.id(), ServiceRequestStatus.FAMILY_REJECTED);
        if (familyRejected != null) {
            familyRejected.stream()
                    .map(r -> new RejectionNotice(r.getId(), r.getServiceName(), r.getFamilyRejectionReason()))
                    .forEach(notices::add);
        }
        List<ServiceRequest> staffBusy = repository.findWatchStaffBusyNotices(actor.id(), ApiPage.of(0, 10));
        if (staffBusy != null) {
            staffBusy.stream()
                    .map(this::buildStaffBusyNotice)
                    .forEach(notices::add);
        }
        List<ServiceRequest> bookingProgress = repository.findWatchBookingProgressNotices(actor.id(), ApiPage.of(0, 10));
        if (bookingProgress != null) {
            bookingProgress.stream()
                    .map(this::buildBookingProgressNotice)
                    .forEach(notices::add);
        }
        return notices;
    }

    @Override
    @Transactional
    public void acknowledgeRejection(CustomUserDetails actor, String id) {
        acknowledgeRejection(actor, id, null);
    }

    @Override
    @Transactional
    public void acknowledgeRejection(CustomUserDetails actor, String id, String noticeType) {
        requireRole(actor, UserRole.ELDER);
        var request = repository.findForAssignment(id).orElseThrow(ResourceNotFoundException::new);
        if (!actor.id().equals(request.getElder().getId())
                || (!isFamilyRejection(request)
                        && !isWatchStaffBusyNotice(request)
                        && !isWatchBookingProgressNotice(request))) {
            throw new ResourceNotFoundException();
        }
        // If elder dismisses an older BOOKING_PAID banner after caregiver already accepted,
        // keep watchRejectionSeenAt unset so CAREGIVER_ASSIGNED is still announced on watch.
        if (("BOOKING_PAID".equalsIgnoreCase(noticeType) || "BOOKING_PAY_LATER".equalsIgnoreCase(noticeType))
                && request.getStatus() == ServiceRequestStatus.ASSIGNED) {
            return;
        }
        if (request.getWatchRejectionSeenAt() == null) {
            request.setWatchRejectionSeenAt(now());
        }
    }

    @Scheduled(fixedDelay = 15_000)
    @Transactional
    public void deleteExpiredDrafts() {
        LocalDateTime currentTime = now();
        List<ServiceRequest> expiredDrafts = repository.findExpiredDrafts(currentTime, ApiPage.of(0, 50));
        if (expiredDrafts != null) {
            for (ServiceRequest request : expiredDrafts) {
                markPaymentOrMatchingExpired(request, currentTime);
            }
        }
        List<ServiceRequest> overdueUnpaid = repository.findOverdueUnpaidApproved(
                currentTime.plus(MATCHING_DEADLINE_BUFFER), ApiPage.of(0, 50));
        if (overdueUnpaid != null) {
            for (ServiceRequest request : overdueUnpaid) {
                markPaymentOrMatchingExpired(request, currentTime);
                expireLatestPendingAttempt(request.getId(), currentTime);
            }
        }
    }

    private void markPaymentOrMatchingExpired(ServiceRequest request, LocalDateTime time) {
        request.setStatus(ServiceRequestStatus.NOT_PERFORMED);
        request.setMatchingState(ServiceRequest.MatchingState.MATCHING_FAILED);
        request.setMatchingReason(PAYMENT_TIMEOUT_REASON);
        request.setMatchingFailedAt(time);
        request.setMatchingNextAt(null);
        request.setWatchRejectionSeenAt(null);
    }

    private void expireLatestPendingAttempt(String requestId, LocalDateTime time) {
        if (paymentAttempts == null) {
            return;
        }
        paymentAttempts.findFirstByRequest_IdOrderByCreatedAtDescIdDesc(requestId).ifPresent(attempt -> {
            if (attempt.getStatus() == BookingPaymentAttempt.Status.PENDING) {
                attempt.setStatus(BookingPaymentAttempt.Status.EXPIRED);
                attempt.setResolvedAt(time);
                paymentAttempts.save(attempt);
            }
        });
    }

    private static boolean isFamilyRejection(ServiceRequest request) {
        return request.getStatus() == ServiceRequestStatus.FAMILY_REJECTED
                && request.getFamilyRejectionReason() != null;
    }

    private static boolean isWatchStaffBusyNotice(ServiceRequest request) {
        return request.getMatchingState() == ServiceRequest.MatchingState.MATCHING_FAILED
                || (request.getStatus() == ServiceRequestStatus.NOT_PERFORMED
                        && PAYMENT_TIMEOUT_REASON.equals(request.getMatchingReason()));
    }

    private static boolean isWatchBookingProgressNotice(ServiceRequest request) {
        return request.getStatus() == ServiceRequestStatus.ASSIGNED
                || (request.getStatus() == ServiceRequestStatus.FAMILY_APPROVED
                        && (request.getPaidAt() != null
                                || request.getPaymentMethod() == BookingPaymentMethod.PAY_LATER)
                        && request.getMatchingState() != ServiceRequest.MatchingState.MATCHING_FAILED);
    }

    private RejectionNotice buildBookingProgressNotice(ServiceRequest request) {
        Elder elder = request.getElder();
        AiCompanionSetting setting = (companionSettings != null && elder != null)
                ? companionSettings.findByElderId(elder.getId()).orElse(null)
                : null;
        String honorific = resolveHonorificLower(elder, setting);
        String pronoun = resolvePronounLower(setting);
        String serviceName = request.getServiceName() != null && !request.getServiceName().isBlank()
                ? request.getServiceName().trim()
                : "chăm sóc";
        String timeText = request.getRequestedTime() != null
                ? request.getRequestedTime().format(DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM"))
                : "sắp tới";

        if (request.getStatus() == ServiceRequestStatus.ASSIGNED && request.getCaregiver() != null) {
            String caregiverName = request.getCaregiver().getFullName();
            String cacheKey = request.getId() + "|" + request.getCaregiver().getId()
                    + "|" + honorific + "|" + pronoun;
            if (assignedVoicePromptCache.size() > 256) {
                assignedVoicePromptCache.clear();
            }
            String voicePrompt = assignedVoicePromptCache.computeIfAbsent(cacheKey, key ->
                    CareAssignmentAiCopy.buildWatchVoicePrompt(
                            geminiClient, setting, elder, request,
                            honorific, pronoun, caregiverName, serviceName, timeText));
            String reason = "Nhân viên " + caregiverName + " đã nhận lịch " + serviceName + " lúc " + timeText + ".";
            String audioBase64 = synthesizeVoice(setting, voicePrompt);
            return new RejectionNotice(
                    request.getId(),
                    serviceName,
                    reason,
                    "CAREGIVER_ASSIGNED",
                    "Trợ lý AI báo đã có người nhận ca",
                    voicePrompt,
                    audioBase64);
        }

        if (request.getPaymentMethod() == BookingPaymentMethod.PAY_LATER && request.getPaidAt() == null) {
            String reason = "Lịch dịch vụ " + serviceName + " lúc " + timeText
                    + " (thanh toán sau cho người chăm sóc). Hệ thống đang tìm người chăm sóc gần nhất.";
            String voicePrompt = "Dạ " + honorific + " ơi, lịch dịch vụ " + serviceName
                    + " lúc " + timeText + " với hình thức thanh toán sau cho người chăm sóc, "
                    + pronoun + " đang gửi yêu cầu tới người chăm sóc gần nhất cho " + honorific + " ạ.";
            String audioBase64 = synthesizeVoice(setting, voicePrompt);
            return new RejectionNotice(
                    request.getId(),
                    serviceName,
                    reason,
                    "BOOKING_PAY_LATER",
                    "Đang tìm người chăm sóc",
                    voicePrompt,
                    audioBase64);
        }

        String reason = "Gia đình đã thanh toán dịch vụ " + serviceName + " lúc " + timeText
                + ". Hệ thống đang tìm người chăm sóc gần nhất.";
        String voicePrompt = "Dạ " + honorific + " ơi, gia đình đã thanh toán dịch vụ " + serviceName
                + " lúc " + timeText + ", " + pronoun + " đang gửi yêu cầu tới người chăm sóc gần nhất cho "
                + honorific + " ạ.";
        String audioBase64 = synthesizeVoice(setting, voicePrompt);
        return new RejectionNotice(
                request.getId(),
                serviceName,
                reason,
                "BOOKING_PAID",
                "Đã thanh toán dịch vụ",
                voicePrompt,
                audioBase64);
    }

    private RejectionNotice buildStaffBusyNotice(ServiceRequest request) {
        Elder elder = request.getElder();
        AiCompanionSetting setting = (companionSettings != null && elder != null)
                ? companionSettings.findByElderId(elder.getId()).orElse(null)
                : null;
        String honorific = resolveHonorificLower(elder, setting);
        String pronoun = resolvePronounLower(setting);
        String serviceName = request.getServiceName() != null && !request.getServiceName().isBlank()
                ? request.getServiceName().trim()
                : "chăm sóc";

        String reason = "Nhân viên bên CareNest đang bận, " + honorific + " hãy đặt lại vào ngày mai với ạ.";
        String voicePrompt = "Dạ " + honorific + " ơi, nhân viên bên CareNest đang bận nên chưa kịp sắp xếp lịch "
                + serviceName + ", " + honorific + " hãy đặt lại vào ngày mai với " + pronoun + " nhé ạ.";
        String audioBase64 = synthesizeVoice(setting, voicePrompt);

        return new RejectionNotice(
                request.getId(),
                serviceName,
                reason,
                "STAFF_BUSY_REBOOK",
                "Thông báo lịch chăm sóc",
                voicePrompt,
                audioBase64);
    }

    private String synthesizeVoice(AiCompanionSetting setting, String text) {
        if (speechClient == null || text == null || text.isBlank()) {
            return "";
        }
        String voiceId = "vi-VN-Neural2-A";
        double speechRate = 0.90;
        if (setting != null) {
            if (setting.getSpeechRate() != null) {
                speechRate = setting.getSpeechRate().doubleValue();
            }
            if (voiceProfiles != null && setting.getVoiceProfileId() != null) {
                voiceId = voiceProfiles.findById(setting.getVoiceProfileId())
                        .map(AiVoiceProfile::getProviderVoiceId)
                        .orElse(voiceId);
            }
        }
        return speechClient.textToSpeechBase64(text, voiceId, speechRate);
    }

    private static String resolveHonorificLower(Elder elder, AiCompanionSetting setting) {
        if (setting != null && setting.getElderHonorific() != null && !setting.getElderHonorific().isBlank()) {
            return setting.getElderHonorific().trim().toLowerCase(Locale.ROOT);
        }
        if (elder != null && elder.getGender() == Gender.FEMALE) {
            return "bà";
        }
        if (elder != null && elder.getGender() == Gender.MALE) {
            return "ông";
        }
        return "bác";
    }

    private static String resolvePronounLower(AiCompanionSetting setting) {
        if (setting != null && setting.getAiSelfPronoun() != null && !setting.getAiSelfPronoun().isBlank()) {
            return setting.getAiSelfPronoun().trim().toLowerCase(Locale.ROOT);
        }
        return "cháu";
    }

    private void requireAvailableDraft(ServiceRequest request, LocalDateTime now) {
        if (request.getStatus() != ServiceRequestStatus.DRAFT_WAITING_FAMILY
                || request.getRequestedTime() == null) {
            return;
        }
        var end = request.getScheduledEnd();
        if (end == null && request.getCatalogService() != null) {
            end = request.getRequestedTime().plusMinutes(request.getCatalogService().getDurationMinutes());
        }
        if (end != null && !end.isAfter(now)) {
            throw new ResourceNotFoundException();
        }
    }

    private void requireRole(CustomUserDetails actor, UserRole role) {
        if (actor == null || actor.role() != role) {
            throw new ForbiddenException();
        }
    }

    private UserRole requireCustomer(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.FAMILY_MEMBER && actor.role() != UserRole.ELDER)) {
            throw new ForbiddenException();
        }
        return actor.role();
    }

    private Draft draft(ServiceRequest r) {
        var service = requestService(r);
        return new Draft(r.getId(), r.getElder().getFullName(), r.getServiceName(), r.getRequestedTime(),
                r.getStatus(), r.getDraftVersion(), r.getFamilyRejectionReason(), r.getFamilyDecidedAt(),
                price(r, service), duration(r, service),
                r.getPaymentMethod() != null ? r.getPaymentMethod() : BookingPaymentMethod.PAY_NOW);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    private CatalogService requestService(ServiceRequest request) {
        return request.getCatalogService() != null ? request.getCatalogService()
                : catalog.resolveRequestService(request.getServiceName()).orElse(null);
    }

    private Long price(ServiceRequest request, CatalogService service) {
        if (request.getBookedPriceVnd() != null) return request.getBookedPriceVnd();
        return service == null ? null : Long.valueOf(service.getPriceVnd());
    }

    private Integer duration(ServiceRequest request, CatalogService service) {
        if (request.getScheduledEnd() != null && request.getRequestedTime() != null) {
            return Math.toIntExact(Duration.between(request.getRequestedTime(), request.getScheduledEnd()).toMinutes());
        }
        return service == null ? null : Integer.valueOf(service.getDurationMinutes());
    }

    private ServiceRequestResponse toResponse(ServiceRequest entity) {
        var service = requestService(entity);
        var paymentMethod = entity.getPaymentMethod() != null
                ? entity.getPaymentMethod() : BookingPaymentMethod.PAY_NOW;
        boolean awaitingPayment = entity.getStatus() == ServiceRequestStatus.FAMILY_APPROVED
                && entity.getPaidAt() == null
                && paymentMethod != BookingPaymentMethod.PAY_LATER;
        return new ServiceRequestResponse(
                entity.getId(),
                entity.getServiceName(),
                entity.getRequestedTime(),
                entity.getStatus(),
                entity.getElder() != null ? entity.getElder().getFullName() : null,
                entity.getCaregiver() != null ? entity.getCaregiver().getFullName() : null,
                entity.getFamilyMember() != null ? entity.getFamilyMember().getFullName() : null,
                price(entity, service), duration(entity, service),
                entity.getElder() != null ? entity.getElder().getId() : null,
                paymentMethod,
                awaitingPayment);
    }
}
