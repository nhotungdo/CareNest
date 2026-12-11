package com.carenest.backend.dto.response;

import com.carenest.backend.enums.VoiceSupportStatus;
import java.time.LocalDateTime;
import java.util.List;

public record VoiceSupportSessionResponse(
        String id,
        String elderId,
        String elderFullName,
        String elderHomeAddress,
        String elderMedicalNotes,
        String guardianFullName,
        String guardianPhone,
        String assignedStaffId,
        String assignedStaffName,
        String handledByStaffId,
        String handledByStaffName,
        VoiceSupportStatus sessionStatus,
        String requestReason,
        String summaryNote,
        String escalatedAlertId,
        Boolean deduplicated,
        LocalDateTime requestedAt,
        LocalDateTime acceptedAt,
        LocalDateTime endedAt,
        List<VoiceSupportMessageResponse> messages
) {}
