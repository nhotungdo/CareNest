package com.carenest.backend.dto.response;

import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ProblemSolvingStatus;
import java.time.LocalDateTime;

public record ProblemSolvingResponse(
        String id,
        String alertId,
        ProblemSolvingAction actionTaken,
        ProblemSolvingStatus solvingStatus,
        LocalDateTime solvedAt,
        String staffName,
        String resolutionNote,
        Boolean familyContacted,
        Boolean emergencyDispatched) {}
