package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServiceRequestResponse;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServiceRequestService;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceRequestServiceImpl implements ServiceRequestService {
    private final ServiceRequestRepository repository;

    @Override
    public PageResponse<ServiceRequestResponse> list(CustomUserDetails actor, int page, int size) {
        var pageRequest = ApiPage.of(page, size);
        var requests = switch (actor.role()) {
            case FAMILY_MEMBER -> repository.findByFamilyMember_IdAndElder_FamilyMember_Id(
                    actor.id(), actor.id(), pageRequest);
            case ELDER -> repository.findByElder_Id(actor.id(), pageRequest);
            case MANAGER -> repository.findByManager_IdAndElder_ManagedByManager_Id(
                    actor.id(), actor.id(), pageRequest);
            case CAREGIVER -> repository.findByCaregiver_IdAndStatusIn(actor.id(),
                    EnumSet.of(ServiceRequestStatus.ASSIGNED, ServiceRequestStatus.COMPLETED), pageRequest);
            default -> throw new ForbiddenException();
        };
        return PageResponse.from(requests.map(this::toResponse));
    }

    private ServiceRequestResponse toResponse(ServiceRequest entity) {
        return new ServiceRequestResponse(
                entity.getId(),
                entity.getServiceName(),
                entity.getRequestedTime(),
                entity.getStatus(),
                entity.getElder() != null ? entity.getElder().getFullName() : null,
                entity.getCaregiver() != null ? entity.getCaregiver().getFullName() : null,
                entity.getFamilyMember() != null ? entity.getFamilyMember().getFullName() : null);
    }
}
