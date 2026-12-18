package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServiceRequestResponse;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.enums.UserRole;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.carenest.backend.entity.CatalogService;
import java.time.Duration;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServiceRequestService;
import static com.carenest.backend.service.CareBookingService.MINIMUM_BOOKING_NOTICE;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceRequestServiceImpl implements ServiceRequestService {
    private final ServiceRequestRepository repository;
    private final CatalogServiceRepository catalog;

    @Override
    public PageResponse<ServiceRequestResponse> list(CustomUserDetails actor, int page, int size, boolean pendingFirst) {
        var pageRequest = ApiPage.of(page, size);
        var requests = switch (actor.role()) {
            case FAMILY_MEMBER -> pendingFirst
                    ? repository.findForGuardianReview(actor.id(), now(), pageRequest)
                    : repository.findByGuardianRequestAndElder(actor.id(), now(), pageRequest);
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
        requireRole(actor, UserRole.FAMILY_MEMBER);
        var request = repository.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id(id, actor.id(), actor.id())
                .orElseThrow(ResourceNotFoundException::new);
        requireAvailableDraft(request, now());
        return draft(request);
    }

    @Override
    @Transactional
    public Draft decide(CustomUserDetails actor, String id, long version, Decision decision, String reason,
            LocalDateTime startsAt) {
        requireRole(actor, UserRole.FAMILY_MEMBER);
        var request = repository.findFamilyDraftForUpdate(id, actor.id())
                .orElseThrow(ResourceNotFoundException::new);
        var currentFamily = request.getElder().getFamilyMember();
        if (currentFamily == null || !actor.id().equals(currentFamily.getId())) {
            throw new ResourceNotFoundException();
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
        return repository
                .findTop10ByElder_IdAndStatusAndFamilyRejectionReasonIsNotNullAndWatchRejectionSeenAtIsNullOrderByFamilyDecidedAtAsc(
                        actor.id(), ServiceRequestStatus.FAMILY_REJECTED)
                .stream().map(r -> new RejectionNotice(r.getId(), r.getServiceName(), r.getFamilyRejectionReason())).toList();
    }

    @Override
    @Transactional
    public void acknowledgeRejection(CustomUserDetails actor, String id) {
        requireRole(actor, UserRole.ELDER);
        var request = repository.findForAssignment(id).orElseThrow(ResourceNotFoundException::new);
        if (!actor.id().equals(request.getElder().getId()) || request.getStatus() != ServiceRequestStatus.FAMILY_REJECTED
                || request.getFamilyRejectionReason() == null) {
            throw new ResourceNotFoundException();
        }
        if (request.getWatchRejectionSeenAt() == null) {
            request.setWatchRejectionSeenAt(now());
        }
    }

    @Scheduled(fixedDelay = 30_000)
    @Transactional
    public void deleteExpiredDrafts() {
        repository.deleteExpiredDrafts(now());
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

    private Draft draft(ServiceRequest r) {
        var service = requestService(r);
        return new Draft(r.getId(), r.getElder().getFullName(), r.getServiceName(), r.getRequestedTime(),
                r.getStatus(), r.getDraftVersion(), r.getFamilyRejectionReason(), r.getFamilyDecidedAt(),
                price(r, service), duration(r, service));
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
        return new ServiceRequestResponse(
                entity.getId(),
                entity.getServiceName(),
                entity.getRequestedTime(),
                entity.getStatus(),
                entity.getElder() != null ? entity.getElder().getFullName() : null,
                entity.getCaregiver() != null ? entity.getCaregiver().getFullName() : null,
                entity.getFamilyMember() != null ? entity.getFamilyMember().getFullName() : null,
                price(entity, service), duration(entity, service),
                entity.getElder() != null ? entity.getElder().getId() : null);
    }
}
