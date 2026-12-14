package com.carenest.backend.service;

import com.carenest.backend.dto.request.CameraLinkRequest;
import com.carenest.backend.dto.request.CameraStatusUpdateRequest;
import com.carenest.backend.dto.response.CameraMonitorInfoResponse;
import com.carenest.backend.dto.response.CameraResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface CameraService {
    PageResponse<CameraResponse> list(CustomUserDetails actor, String elderId, int page, int size);

    CameraResponse get(CustomUserDetails actor, String id);

    CameraMonitorInfoResponse getMonitorInfo(CustomUserDetails actor, String id);

    CameraMonitorInfoResponse getMonitorInfoBySerial(CustomUserDetails actor, String serialNumber);

    CameraResponse link(CustomUserDetails actor, CameraLinkRequest request);

    CameraResponse updateStatus(CustomUserDetails actor, String id, CameraStatusUpdateRequest request);

    void unlink(CustomUserDetails actor, String id);
}
