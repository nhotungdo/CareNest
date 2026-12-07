package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.CaregiverResponse;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CaregiverServiceImpl implements CaregiverService {
    private final CaregiverRepository repository;

    @Override
    public CaregiverResponse get(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.CAREGIVER || !actor.id().equals(id)) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    private CaregiverResponse toResponse(Caregiver entity) {
        return new CaregiverResponse(
                entity.getId(),
                entity.getPhone(),
                entity.getEmail(),
                entity.getFullName(),
                entity.getRecruitmentStatus(),
                entity.getAccountStatus(),
                entity.getCreatedAt());
    }
}
