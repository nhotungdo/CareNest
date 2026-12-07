package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ElderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ElderServiceImpl implements ElderService {
    private final ElderRepository repository;

    @Override
    public PageResponse<ElderResponse> list(CustomUserDetails actor, int page, int size) {
        var pageRequest = ApiPage.of(page, size);
        var elders = switch (actor.role()) {
            case FAMILY_MEMBER -> repository.findByFamilyMember_Id(actor.id(), pageRequest);
            case STAFF -> repository.findByAssignedStaff_Id(actor.id(), pageRequest);
            case MANAGER -> repository.findByManagedByManager_Id(actor.id(), pageRequest);
            default -> throw new ForbiddenException();
        };
        return PageResponse.from(elders.map(this::toResponse));
    }

    private ElderResponse toResponse(Elder entity) {
        return new ElderResponse(
                entity.getId(),
                entity.getFullName(),
                entity.getGender(),
                entity.getProfileStatus());
    }
}
