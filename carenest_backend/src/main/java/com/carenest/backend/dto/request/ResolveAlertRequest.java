package com.carenest.backend.dto.request;

import com.carenest.backend.enums.ProblemSolvingAction;
import jakarta.validation.constraints.Size;

public record ResolveAlertRequest(
        ProblemSolvingAction actionTaken,
        Boolean familyContacted,
        Boolean emergencyDispatched,
        @Size(max = 500) String resolutionNote,
        @Size(max = 60) String falseAlarmReason,
        Boolean remeasureRequested) {}
