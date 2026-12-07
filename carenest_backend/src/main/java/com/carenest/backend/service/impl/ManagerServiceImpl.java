package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.ManagerResponse;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ManagerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ManagerServiceImpl implements ManagerService {
    private final ManagerRepository repository;

    @Override
    public ManagerResponse get(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.MANAGER || !actor.id().equals(id)) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    private ManagerResponse toResponse(Manager entity) {
        return new ManagerResponse(
                entity.getId(),
                entity.getEmail(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getAccountStatus(),
                entity.getCreatedAt());
    }
}
