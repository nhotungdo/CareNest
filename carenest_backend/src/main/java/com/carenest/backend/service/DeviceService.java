package com.carenest.backend.service;

import com.carenest.backend.dto.request.DeviceRequest;
import com.carenest.backend.dto.response.DeviceResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.DeviceType;
import com.carenest.backend.security.CustomUserDetails;

public interface DeviceService {
    PageResponse<DeviceResponse> list(CustomUserDetails actor, Long userId, DeviceType deviceType, int page, int size);

    DeviceResponse register(CustomUserDetails actor, DeviceRequest request);

    void remove(CustomUserDetails actor, Long id);
}
