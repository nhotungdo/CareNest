package com.carenest.backend.entity;

import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ProblemSolvingStatus;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "problem_solvings", indexes = {
        @Index(name = "idx_problem_solvings_alert", columnList = "alert_id"),
        @Index(name = "idx_problem_solvings_staff", columnList = "staff_id")
})
@Getter
@Setter
@DynamicInsert
public class ProblemSolving {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alert_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_problem_solvings_alert"))
    private EmergencyAlert alert;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_problem_solvings_staff"))
    private Staff staff;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "confirm_questions")
    private JsonNode confirmQuestions;

    @Column(name = "elder_confirm_reply", columnDefinition = "TEXT")
    private String elderConfirmReply;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "action_taken", nullable = false, length = 40)
    private ProblemSolvingAction actionTaken = ProblemSolvingAction.VERIFYING;

    @Column(name = "emergency_dispatched", nullable = false)
    private Boolean emergencyDispatched = false;

    @Column(name = "family_contacted", nullable = false)
    private Boolean familyContacted = false;

    @Column(name = "resolution_note", columnDefinition = "TEXT")
    private String resolutionNote;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "solving_status", nullable = false, length = 20)
    private ProblemSolvingStatus solvingStatus = ProblemSolvingStatus.IN_PROGRESS;

    @Column(name = "solved_at")
    private LocalDateTime solvedAt;
}
