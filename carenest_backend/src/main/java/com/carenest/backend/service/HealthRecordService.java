package com.carenest.backend.service;

import com.carenest.backend.dto.response.HealthRecordResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface HealthRecordService {
    PageResponse<HealthRecordResponse> list(CustomUserDetails actor, Long userId, int page, int size);
}
