package com.carenest.backend.service;

import com.carenest.backend.dto.request.SmartwatchLinkRequest;
import com.carenest.backend.dto.request.SmartwatchStatusUpdateRequest;
import com.carenest.backend.dto.request.SmartwatchThresholdRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.SmartwatchResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface SmartwatchService {
    PageResponse<SmartwatchResponse> list(CustomUserDetails actor, String elderId, int page, int size);

    SmartwatchResponse get(CustomUserDetails actor, String id);

    SmartwatchResponse link(CustomUserDetails actor, SmartwatchLinkRequest request);

    SmartwatchResponse updateStatus(CustomUserDetails actor, String id, SmartwatchStatusUpdateRequest request);

    SmartwatchResponse updateThresholds(CustomUserDetails actor, String id, SmartwatchThresholdRequest request);

    void unlink(CustomUserDetails actor, String id);
}
