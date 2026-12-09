package com.carenest.backend.dto.response;

import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.VerificationStatus;
import java.time.LocalDateTime;
import java.util.List;

public record PendingVerificationResponse(
        String alertId,
        String problemSolvingId,
        String elderId,
        String elderName,
        AlertTriggerSource triggerSource,
        String staffName,
        List<String> questions,
        VerificationStatus verificationStatus,
        LocalDateTime verificationSentAt,
        String elderConfirmReply,
        LocalDateTime verificationRepliedAt) {}
