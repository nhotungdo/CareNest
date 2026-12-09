package com.carenest.backend.dto.response;

import com.carenest.backend.enums.DispatchStatus;
import java.time.LocalDateTime;

public record EmergencyDispatchLogResponse(
        String id,
        String alertId,
        String staffId,
        String staffName,
        String dispatchHotline,
        String dispatchUnit,
        String elderAddressSnapshot,
        String symptomsNote,
        String guardianName,
        String guardianPhone,
        Boolean guardianNotified,
        DispatchStatus dispatchStatus,
        LocalDateTime dispatchedAt) {}
