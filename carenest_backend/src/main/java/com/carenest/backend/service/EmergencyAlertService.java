package com.carenest.backend.service;

import com.carenest.backend.dto.request.EmergencyAlertRequest;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.security.CustomUserDetails;

public interface EmergencyAlertService {
    PageResponse<EmergencyAlertResponse> list(CustomUserDetails actor, Long userId, AlertStatus status, int page, int size);

    EmergencyAlertResponse create(CustomUserDetails actor, EmergencyAlertRequest request);

    EmergencyAlertResponse resolve(CustomUserDetails actor, Long id);
}
