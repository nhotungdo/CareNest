package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "ai_conversation_turns", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ai_turns_session_idx", columnNames = {"session_id", "turn_index"})
})
@Getter
@Setter
@DynamicInsert
public class AiConversationTurn {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "session_id", nullable = false, length = 36, columnDefinition = "CHAR(36)")
    private String sessionId;

    @Column(name = "turn_index", nullable = false)
    private Integer turnIndex;

    @Column(name = "speaker", nullable = false, length = 20)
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
}
