package com.carenest.backend.service;

import com.carenest.backend.dto.request.VitalBatchSyncRequest;
import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.VitalBatchSyncResponse;
import com.carenest.backend.dto.response.VitalRecordResponse;
import com.carenest.backend.dto.response.VitalSyncResponse;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDateTime;

public interface VitalRecordService {
    default PageResponse<VitalRecordResponse> list(CustomUserDetails actor, String elderId, int page, int size) {
        return list(actor, elderId, null, null, page, size);
    }

    PageResponse<VitalRecordResponse> list(
            CustomUserDetails actor,
            String elderId,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size);

    VitalSyncResponse sync(CustomUserDetails actor, VitalSyncRequest request);

    VitalBatchSyncResponse syncBatch(CustomUserDetails actor, VitalBatchSyncRequest request);
}
