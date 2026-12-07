package com.carenest.backend.module.companion.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "ai_conversation_turns")
public class AiConversationTurn {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "session_id", nullable = false, length = 36)
    private String sessionId;

    @Column(name = "turn_index", nullable = false)
    private Integer turnIndex;

    @Column(nullable = false, length = 20)
    private String speaker;

    @Column(name = "transcript_text", nullable = false, columnDefinition = "TEXT")
    private String transcriptText;

    @Column(name = "detected_intent", length = 64)
    private String detectedIntent;

    @Column(name = "safety_flag", nullable = false, length = 30)
    private String safetyFlag = "NONE";

    @Column(name = "total_latency_ms")
    private Integer totalLatencyMs;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public String getId() { return id; }
    public String getSessionId() { return sessionId; }
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    public Integer getTurnIndex() { return turnIndex; }
    public void setTurnIndex(Integer turnIndex) { this.turnIndex = turnIndex; }
    public String getSpeaker() { return speaker; }
    public void setSpeaker(String speaker) { this.speaker = speaker; }
    public String getTranscriptText() { return transcriptText; }
    public void setTranscriptText(String transcriptText) { this.transcriptText = transcriptText; }
    public String getDetectedIntent() { return detectedIntent; }
    public void setDetectedIntent(String detectedIntent) { this.detectedIntent = detectedIntent; }
    public String getSafetyFlag() { return safetyFlag; }
    public void setSafetyFlag(String safetyFlag) { this.safetyFlag = safetyFlag; }
    public Integer getTotalLatencyMs() { return totalLatencyMs; }
    public void setTotalLatencyMs(Integer totalLatencyMs) { this.totalLatencyMs = totalLatencyMs; }
}
