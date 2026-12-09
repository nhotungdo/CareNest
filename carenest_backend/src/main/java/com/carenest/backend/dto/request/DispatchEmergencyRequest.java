package com.carenest.backend.dto.request;

import jakarta.validation.constraints.Size;

public record DispatchEmergencyRequest(
        @Size(max = 30) String dispatchHotline,
        @Size(max = 120) String dispatchUnit,
        @Size(max = 1000) String symptomsNote,
        Boolean guardianNotified) {}
