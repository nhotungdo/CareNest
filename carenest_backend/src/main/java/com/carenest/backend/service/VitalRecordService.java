package com.carenest.backend.service;

import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.VitalRecordResponse;
import com.carenest.backend.dto.response.VitalSyncResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface VitalRecordService {
    PageResponse<VitalRecordResponse> list(CustomUserDetails actor, String elderId, int page, int size);

    VitalSyncResponse sync(CustomUserDetails actor, VitalSyncRequest request);
}
