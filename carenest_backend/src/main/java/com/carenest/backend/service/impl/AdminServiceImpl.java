package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminServiceImpl implements AdminService {
    private final AdminRepository repository;

    @Override
    public AdminResponse get(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.ADMIN || !actor.id().equals(id)) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    private AdminResponse toResponse(Admin entity) {
        return new AdminResponse(
                entity.getId(),
                entity.getUsername(),
                entity.getEmail(),
                entity.getFullName(),
                entity.getPhone(),
                entity.getStatus(),
                entity.getCreatedAt());
    }
}
