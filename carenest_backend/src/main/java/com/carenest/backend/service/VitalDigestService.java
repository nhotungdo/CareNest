package com.carenest.backend.service;

import com.carenest.backend.dto.response.MonitoringPolicyDto.VitalDigestResponse;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDateTime;

public interface VitalDigestService {
    VitalDigestResponse getDigest(
            CustomUserDetails actor, String elderId, LocalDateTime windowStart, LocalDateTime windowEnd);

    void runScheduledDigests();
}
