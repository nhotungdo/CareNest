package com.carenest.backend.service;

import com.carenest.backend.dto.response.CaregiverResponse;
import com.carenest.backend.dto.response.PageResponse;

public interface CaregiverService {
    PageResponse<CaregiverResponse> list(int page, int size);
}
