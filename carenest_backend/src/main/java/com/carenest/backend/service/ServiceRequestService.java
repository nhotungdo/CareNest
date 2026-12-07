package com.carenest.backend.service;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServiceRequestResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ServiceRequestService {
    PageResponse<ServiceRequestResponse> list(CustomUserDetails actor, int page, int size);
}
