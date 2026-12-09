package com.carenest.backend.dto.response;

public record WatchTurnResponse(
        String transcript,
        String replyText,
        String audioBase64,
        boolean safetyEscalated,
        String emergencyAlertId,
        int latencyMs,
        String intent,
        String severity,
        String action) {

    public WatchTurnResponse(
            String transcript,
            String replyText,
            String audioBase64,
            boolean safetyEscalated,
            String emergencyAlertId,
            int latencyMs) {
        this(transcript, replyText, audioBase64, safetyEscalated, emergencyAlertId, latencyMs,
                "tro_chuyen_chung", "L0", "none");
    }
}
