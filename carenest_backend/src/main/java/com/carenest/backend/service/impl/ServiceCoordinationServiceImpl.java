package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.enums.CaregiverDesiredJob;
import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServiceCoordinationService;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.StreamSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceCoordinationServiceImpl implements ServiceCoordinationService {
    private final CatalogServiceRepository catalog;
    private final ServiceRequestRepository requests;
    private final CaregiverRepository caregivers;
    private final CaregiverSchedule schedule;

    @Override
    public CatalogPage catalog(String search, CaregiverSpecialtyGroup serviceGroup, Boolean active,
            int page, int size) {
        var results = catalog.search(search.strip(), serviceGroup, active,
                ApiPage.of(page, size).withSort(Sort.by("code"))).map(this::item);
        return new CatalogPage(PageResponse.from(results), catalog.countByActive(true), catalog.countByActive(false));
    }

    @Override
    public ServiceItem detail(String id) {
        return item(catalog.findById(id).orElseThrow(ResourceNotFoundException::new));
    }

    @Override
    @Transactional
    public ServiceItem create(NewService input) {
        if (catalog.existsByCode(input.code())
                || Arrays.stream(CaregiverDesiredJob.values()).anyMatch(job -> job.name().equals(input.code()))) {
            throw new ConflictException("Mã dịch vụ đã tồn tại.");
        }
        CatalogService service = new CatalogService();
        service.setCode(input.code());
        service.setServiceGroup(input.serviceGroup());
        service.setActive(input.active());
        service.setRequiredSkill(input.service().name().strip());
        apply(service, input.service());
        return item(catalog.save(service));
    }

    @Override
    @Transactional
    public ServiceItem update(String id, ServiceInput input) {
        CatalogService service = catalog.findForUpdate(id).orElseThrow(ResourceNotFoundException::new);
        apply(service, input);
        return item(service);
    }

    @Override
    @Transactional
    public ServiceItem setStatus(String id, ServiceStatus input) {
        CatalogService service = catalog.findForUpdate(id).orElseThrow(ResourceNotFoundException::new);
        service.setActive(input.active());
        return item(service);
    }

    private void apply(CatalogService service, ServiceInput input) {
        String name = input.name().strip();
        String currentId = service.getId() == null ? "" : service.getId();
        if (catalog.existsByServiceGroupAndNameAndIdNot(service.getServiceGroup(), name, currentId)) {
            throw new ConflictException("Tên dịch vụ đã tồn tại trong nhóm này.");
        }
        service.setName(name);
        service.setDescription(input.description().strip());
        service.setDurationMinutes(input.durationMinutes().intValueExact());
        service.setPriceVnd(input.priceVnd().longValueExact());
    }

    @Override
    public PageResponse<Job> jobs(CustomUserDetails actor, String search, int page, int size) {
        requireManager(actor);
        return PageResponse.from(requests.findCoordinationJobs(actor.id(), search.strip(),
                ApiPage.of(page, size).withSort(Sort.by("requestedTime", "id"))).map(this::job));
    }

    @Override
    public List<Candidate> candidates(CustomUserDetails actor, String id) {
        var request = scoped(actor, requests.findById(id).orElseThrow(ResourceNotFoundException::new));
        requireReady(request);
        return caregivers.findByRecruitmentStatus(RecruitmentStatus.APPROVED, Pageable.unpaged()).stream()
                .filter(caregiver -> eligible(caregiver, request))
                .map(caregiver -> candidate(caregiver, request.getCatalogService()))
                .sorted(Comparator.comparing(Candidate::prefersService).reversed()
                        .thenComparing(Candidate::fullName).thenComparing(Candidate::id))
                .toList();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Job assign(CustomUserDetails actor, String id, AssignmentInput input) {
        var request = scoped(actor, requests.findForAssignment(id).orElseThrow(ResourceNotFoundException::new));
        if (request.getStatus() == ServiceRequestStatus.ASSIGNED && request.getCaregiver() != null
                && request.getCaregiver().getId().equals(input.caregiverId())) {
            return job(request);
        }
        requireReady(request);
        if (request.getMatchingState() == ServiceRequest.MatchingState.INVITING) {
            throw new ConflictException("Booking đang chờ phản hồi lời mời tự động.");
        }
        var caregiver = caregivers.findForUpdate(input.caregiverId())
                .orElseThrow(() -> new ConflictException("Người chăm sóc không còn đủ điều kiện."));
        requireReady(request);
        if (!eligible(caregiver, request)) {
            throw new ConflictException("Người chăm sóc không còn đủ điều kiện hoặc đã bận.");
        }
        request.setCaregiver(caregiver);
        request.setStatus(ServiceRequestStatus.ASSIGNED);
        request.setMatchingState(ServiceRequest.MatchingState.CONFIRMED);
        request.setMatchingReason(null);
        request.setAssignedAt(LocalDateTime.now(CaregiverSchedule.WORK_ZONE));
        return job(request);
    }

    private void requireManager(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
    }

    private ServiceRequest scoped(CustomUserDetails actor, ServiceRequest request) {
        requireManager(actor);
        var elderManager = request.getElder().getManagedByManager();
        if (request.getManager() == null || elderManager == null
                || !actor.id().equals(request.getManager().getId()) || !actor.id().equals(elderManager.getId())) {
            throw new ResourceNotFoundException();
        }
        return request;
    }

    private String blockingReason(ServiceRequest request) {
        if (request.getStatus() != ServiceRequestStatus.FAMILY_APPROVED || request.getCaregiver() != null) {
            return "Yêu cầu chưa sẵn sàng hoặc đã được phân công.";
        }
        if (request.getPaidAt() == null && request.getPaymentMethod() != BookingPaymentMethod.PAY_LATER) {
            return "Chưa có xác nhận thanh toán.";
        }
        if (request.getCatalogService() == null || request.getBookedPriceVnd() == null
                || request.getBookedPriceVnd() < 0 || request.getScheduledEnd() == null
                || !request.getScheduledEnd().isAfter(request.getRequestedTime())) {
            return "Booking thiếu dịch vụ, giá hoặc khung giờ hợp lệ.";
        }
        if (!request.getRequestedTime().minusHours(1).isAfter(LocalDateTime.now(CaregiverSchedule.WORK_ZONE))) {
            return "Đã hết hạn phân công trước giờ chăm sóc.";
        }
        return null;
    }

    private void requireReady(ServiceRequest request) {
        var reason = blockingReason(request);
        if (reason != null) {
            throw new ConflictException(reason);
        }
    }

    private boolean eligible(Caregiver caregiver, ServiceRequest request) {
        return caregiver.getAccountStatus() == AccountStatus.ACTIVE
                && caregiver.getRecruitmentStatus() == RecruitmentStatus.APPROVED
                && hasValue(caregiver.getSkills(), request.getCatalogService().getRequiredSkill())
                && schedule.available(caregiver.getId(), request.getRequestedTime(), request.getScheduledEnd());
    }

    private boolean hasValue(JsonNode values, String expected) {
        return values != null && values.isArray()
                && StreamSupport.stream(values.spliterator(), false)
                        .filter(JsonNode::isTextual)
                        .anyMatch(value -> value.asText().strip().equalsIgnoreCase(expected));
    }

    private Candidate candidate(Caregiver caregiver, CatalogService service) {
        boolean preference = hasValue(caregiver.getDesiredJobs(), service.getCode())
                || (service.getPreferredJob() != null
                        && hasValue(caregiver.getDesiredJobs(), service.getPreferredJob().name()));
        return new Candidate(caregiver.getId(), caregiver.getFullName(), caregiver.getPreferredWorkArea(), preference);
    }

    private Job job(ServiceRequest request) {
        return new Job(request.getId(), request.getServiceName(), request.getElder().getFullName(),
                request.getFamilyMember() == null ? null : request.getFamilyMember().getFullName(),
                request.getRequestedTime(), request.getScheduledEnd(), request.getBookedPriceVnd(),
                request.getStatus(), request.getCaregiver() == null ? null : request.getCaregiver().getFullName(),
                request.getAssignedAt(), blockingReason(request), request.getMatchingState(), request.getMatchingReason());
    }

    private ServiceItem item(CatalogService service) {
        return new ServiceItem(service.getId(), service.getCode(), service.getName(), service.getDescription(),
                service.getDurationMinutes(), service.getPriceVnd(), service.getRequiredSkill(),
                service.getPreferredJob(), service.isActive(), service.getServiceGroup());
    }
}
