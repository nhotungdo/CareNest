package com.carenest.backend.dto.response;

public record WatchTurnResponse(
        String transcript,
        String replyText,
        String audioBase64,
        boolean safetyEscalated,
        String emergencyAlertId,
        int latencyMs) {}
