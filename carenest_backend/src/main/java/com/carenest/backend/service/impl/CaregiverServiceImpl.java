package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.CaregiverResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.CaregiverProfile;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.CaregiverProfileRepository;
import com.carenest.backend.service.CaregiverService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CaregiverServiceImpl implements CaregiverService {
    private final CaregiverProfileRepository repository;

    @Override
    public PageResponse<CaregiverResponse> list(int page, int size) {
        return PageResponse.from(repository.findByIsAvailableTrueAndUser_IsActiveTrueAndUser_Role(
                UserRole.caregiver, ApiPage.of(page, size)).map(this::toResponse));
    }

    private CaregiverResponse toResponse(CaregiverProfile entity) {
        return new CaregiverResponse(
                entity.getId(),
                entity.getUser().getId(),
                entity.getUser().getFullName(),
                entity.getUser().getAvatarUrl(),
                entity.getBio(),
                entity.getExperienceYears(),
                entity.getHourlyRate(),
                entity.getCertifications(),
                entity.getRatingAvg(),
                entity.getTotalReviews());
    }
}
