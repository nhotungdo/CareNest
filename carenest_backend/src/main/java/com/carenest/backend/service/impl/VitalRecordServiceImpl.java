package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.VitalRecordResponse;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.VitalRecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VitalRecordServiceImpl implements VitalRecordService {
    private final VitalRecordRepository repository;
    private final UserDataAccess access;

    @Override
    public PageResponse<VitalRecordResponse> list(CustomUserDetails actor, String elderId, int page, int size) {
        access.requireElderAccess(actor, elderId);
        var records = repository.findByElder_IdAndSmartwatch_Elder_IdOrderByMeasuredAtDesc(
                elderId, elderId, ApiPage.of(page, size));
        return PageResponse.from(records.map(this::toResponse));
    }

    private VitalRecordResponse toResponse(VitalRecord entity) {
        return new VitalRecordResponse(
                entity.getId(),
                entity.getElder().getId(),
                entity.getHeartRate(),
                entity.getSpo2(),
                entity.getIsViolated(),
                entity.getMeasuredAt());
    }
}
