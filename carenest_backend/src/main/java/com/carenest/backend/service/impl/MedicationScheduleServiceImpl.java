package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.MedicationScheduleRequest;
import com.carenest.backend.dto.response.MedicationScheduleResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.MedicationSchedule;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.repository.MedicationScheduleRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.MedicationScheduleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MedicationScheduleServiceImpl implements MedicationScheduleService {
    private final MedicationScheduleRepository repository;
    private final UserDataAccess access;

    @Override
    public PageResponse<MedicationScheduleResponse> list(CustomUserDetails actor, Long userId, int page, int size) {
        return PageResponse.from(repository.findByUser_Id(access.readableUserId(actor, userId),
                ApiPage.of(page, size)).map(this::toResponse));
    }

    @Override
    public MedicationScheduleResponse create(CustomUserDetails actor, MedicationScheduleRequest request) {
        throw new NotImplementedException();
    }

    @Override
    public MedicationScheduleResponse update(CustomUserDetails actor, Long id, MedicationScheduleRequest request) {
        throw new NotImplementedException();
    }

    @Override
    public void remove(CustomUserDetails actor, Long id) {
        throw new NotImplementedException();
    }

    private MedicationScheduleResponse toResponse(MedicationSchedule entity) {
        return new MedicationScheduleResponse(
                entity.getId(),
                entity.getUser().getId(),
                entity.getMedicationName(),
                entity.getDosage(),
                entity.getScheduleTime(),
                entity.getFrequency(),
                entity.getInstructions(),
                entity.getIsTakenToday(),
                entity.getIsActive());
    }
}
