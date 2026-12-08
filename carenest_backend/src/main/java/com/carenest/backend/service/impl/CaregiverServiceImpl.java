package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.CaregiverResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ManagerRepository;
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
    private final ManagerRepository managerRepository;

    @Override
    public CaregiverResponse get(CustomUserDetails actor, String id) {
        if (actor.role() != UserRole.CAREGIVER || !actor.id().equals(id)) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public PageResponse<CaregiverResponse> list(
            CustomUserDetails actor, RecruitmentStatus status, int page, int size) {
        if (actor.role() != UserRole.ADMIN && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        var pageRequest = ApiPage.of(page, size);
        var caregivers = status == null
                ? repository.findAll(pageRequest)
                : repository.findByRecruitmentStatus(status, pageRequest);
        return PageResponse.from(caregivers.map(this::toResponse));
    }

    @Override
    @Transactional
    public CaregiverResponse updateRecruitment(
            CustomUserDetails actor, String id, RecruitmentStatus status) {
        if (actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        var caregiver = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        var manager = managerRepository.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        caregiver.setRecruitmentStatus(status);
        caregiver.setApprovedByManager(manager);
        return toResponse(repository.save(caregiver));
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
