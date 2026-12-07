package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.EmergencyAlertRequest;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.exception.NotImplementedException;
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
    public PageResponse<EmergencyAlertResponse> list(CustomUserDetails actor, Long userId, AlertStatus status, int page, int size) {
        Long ownerId = access.readableUserId(actor, userId);
        var pageable = ApiPage.of(page, size);
        var alerts = status == null ? repository.findByUser_Id(ownerId, pageable)
                : repository.findByUser_IdAndStatus(ownerId, status, pageable);
        return PageResponse.from(alerts.map(this::toResponse));
    }

    @Override
    public EmergencyAlertResponse create(CustomUserDetails actor, EmergencyAlertRequest request) {
        throw new NotImplementedException();
    }

    @Override
    public EmergencyAlertResponse resolve(CustomUserDetails actor, Long id) {
        throw new NotImplementedException();
    }

    private EmergencyAlertResponse toResponse(EmergencyAlert entity) {
        return new EmergencyAlertResponse(
                entity.getId(),
                entity.getUser().getId(),
                entity.getTriggeredByUser().getId(),
                entity.getAlertType(),
                entity.getSeverity(),
                entity.getLatitude(),
                entity.getLongitude(),
                entity.getLocationAddress(),
                entity.getStatus(),
                entity.getResolvedByUser() == null ? null : entity.getResolvedByUser().getId(),
                entity.getResolvedAt(),
                entity.getCreatedAt());
    }
}
