package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffResponse;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.StaffService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffServiceImpl implements StaffService {
    private final StaffRepository repository;

    @Override
    public StaffResponse get(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.STAFF || !actor.id().equals(id)) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public PageResponse<StaffResponse> list(CustomUserDetails actor, int page, int size) {
        if (actor.role() != UserRole.ADMIN && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        var pageRequest = ApiPage.of(page, size);
        return PageResponse.from(repository.findAll(pageRequest).map(this::toResponse));
    }

    private StaffResponse toResponse(Staff entity) {
        return new StaffResponse(
                entity.getId(),
                entity.getEmail(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getWorkShift(),
                entity.getIsOnlineOnDuty(),
                entity.getAccountStatus(),
                entity.getCreatedAt());
    }
}
