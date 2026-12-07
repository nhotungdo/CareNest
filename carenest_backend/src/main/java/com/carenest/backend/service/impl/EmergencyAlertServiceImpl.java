package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.EmergencyAlertService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmergencyAlertServiceImpl implements EmergencyAlertService {
    private final EmergencyAlertRepository repository;
    private final UserDataAccess access;

    @Override
    public PageResponse<EmergencyAlertResponse> list(CustomUserDetails actor, String elderId, AlertStatus status, int page, int size) {
        access.requireElderAccess(actor, elderId);
        var pageRequest = ApiPage.of(page, size);
        var alerts = status == null ? repository.findByElder_IdOrderByCreatedAtDesc(elderId, pageRequest)
                : repository.findByElder_IdAndAlertStatusOrderByCreatedAtDesc(elderId, status, pageRequest);
        return PageResponse.from(alerts.map(this::toResponse));
    }

    private EmergencyAlertResponse toResponse(EmergencyAlert entity) {
        return new EmergencyAlertResponse(
                entity.getId(),
                entity.getElder().getId(),
                entity.getTriggerSource(),
                entity.getAlertStatus(),
                entity.getCreatedAt());
    }
}
