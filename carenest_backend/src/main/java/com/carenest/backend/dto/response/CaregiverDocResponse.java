package com.carenest.backend.dto.response;

import com.carenest.backend.enums.CaregiverDocType;
import com.carenest.backend.enums.VerificationStatus;
import java.time.LocalDateTime;

public record CaregiverDocResponse(
        String id,
        CaregiverDocType docType,
        VerificationStatus verifyStatus,
        LocalDateTime uploadedAt) {}
