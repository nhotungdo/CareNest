package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.CaregiverApprovalRequest;
import com.carenest.backend.dto.response.CaregiverResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Manager;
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
    private final ManagerRepository managers;

    @Override
    public CaregiverResponse get(CustomUserDetails actor, String id) {
        boolean allowed = (actor.role() == UserRole.CAREGIVER && actor.id().equals(id))
                || actor.role() == UserRole.MANAGER;
        if (!allowed) {
            throw new ForbiddenException();
        }
        return repository.findById(id).map(this::toResponse).orElseThrow(ResourceNotFoundException::new);
    }

    @Override
    public PageResponse<CaregiverResponse> list(
            CustomUserDetails actor, RecruitmentStatus recruitmentStatus, int page, int size) {
        if (actor.role() != UserRole.ADMIN && actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        var pageRequest = ApiPage.of(page, size);
        var caregivers = recruitmentStatus != null
                ? repository.findByRecruitmentStatus(recruitmentStatus, pageRequest)
                : repository.findAll(pageRequest);
        return PageResponse.from(caregivers.map(this::toResponse));
    }

    @Override
    @Transactional
    public CaregiverResponse updateRecruitment(
            CustomUserDetails actor, String id, CaregiverApprovalRequest request) {
        if (actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
        Manager manager = managers.findById(actor.id()).orElseThrow(ResourceNotFoundException::new);
        Caregiver caregiver = repository.findById(id).orElseThrow(ResourceNotFoundException::new);
        caregiver.setApprovedByManager(manager);
        caregiver.setRecruitmentStatus(request.recruitmentStatus());
        return toResponse(repository.save(caregiver));
    }

    private CaregiverResponse toResponse(Caregiver entity) {
        return new CaregiverResponse(
                entity.getId(),
                entity.getPhone(),
                entity.getFullName(),
                entity.getPersonalBio(),
                entity.getSkills(),
                entity.getDesiredJobs(),
                entity.getRecruitmentStatus(),
                entity.getAccountStatus(),
                entity.getCreatedAt(),
                entity.getSubmittedAt() == null ? null : entity.getPreferredWorkArea());
    }
}
