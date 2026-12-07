package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.HealthRecordResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.HealthRecord;
import com.carenest.backend.repository.HealthRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.HealthRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HealthRecordServiceImpl implements HealthRecordService {
    private final HealthRecordRepository repository;
    private final UserDataAccess access;

    @Override
    public PageResponse<HealthRecordResponse> list(CustomUserDetails actor, Long userId, int page, int size) {
        return PageResponse.from(repository.findByUser_IdOrderByRecordedAtDescIdDesc(
                access.readableUserId(actor, userId), ApiPage.of(page, size)).map(this::toResponse));
    }

    private HealthRecordResponse toResponse(HealthRecord entity) {
        return new HealthRecordResponse(
                entity.getId(),
                entity.getUser().getId(),
                entity.getDevice() == null ? null : entity.getDevice().getId(),
                entity.getHeartRate(),
                entity.getSystolicBp(),
                entity.getDiastolicBp(),
                entity.getSpo2(),
                entity.getTemperature(),
                entity.getSteps(),
                entity.getRecordedAt());
    }
}
