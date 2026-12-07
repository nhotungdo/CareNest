package com.carenest.backend.service;

import com.carenest.backend.dto.request.MedicationScheduleRequest;
import com.carenest.backend.dto.response.MedicationScheduleResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface MedicationScheduleService {
    PageResponse<MedicationScheduleResponse> list(CustomUserDetails actor, Long userId, int page, int size);

    MedicationScheduleResponse create(CustomUserDetails actor, MedicationScheduleRequest request);

    MedicationScheduleResponse update(CustomUserDetails actor, Long id, MedicationScheduleRequest request);

    void remove(CustomUserDetails actor, Long id);
}
