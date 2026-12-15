package com.carenest.backend.service;

import com.carenest.backend.dto.request.DeviceRequestCreateRequest;
import com.carenest.backend.dto.response.DeviceRequestResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface DeviceRequestService {
    PageResponse<DeviceRequestResponse> list(CustomUserDetails actor, int page, int size);

    DeviceRequestResponse create(CustomUserDetails actor, DeviceRequestCreateRequest request);

    void deleteResolved(CustomUserDetails actor, String id);
}
