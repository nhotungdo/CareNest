package com.carenest.backend.dto.response;

import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ProblemSolvingStatus;
import com.carenest.backend.enums.VerificationStatus;
import java.time.LocalDateTime;
import java.util.List;

public record ProblemSolvingResponse(
        String id,
        String alertId,
        ProblemSolvingAction actionTaken,
        ProblemSolvingStatus solvingStatus,
        LocalDateTime solvedAt,
        String staffName,
        String resolutionNote,
        Boolean familyContacted,
        Boolean emergencyDispatched,
        List<String> confirmQuestions,
        String elderConfirmReply,
        VerificationStatus verificationStatus,
        LocalDateTime verificationSentAt,
        LocalDateTime verificationRepliedAt,
        String falseAlarmReason,
        Boolean remeasureRequested) {}
