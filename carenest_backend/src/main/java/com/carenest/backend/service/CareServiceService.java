package com.carenest.backend.service;

import com.carenest.backend.dto.response.CareServiceResponse;
import com.carenest.backend.dto.response.PageResponse;

public interface CareServiceService {
    PageResponse<CareServiceResponse> list(int page, int size);
}
