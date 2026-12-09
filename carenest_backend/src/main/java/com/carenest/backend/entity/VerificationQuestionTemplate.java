package com.carenest.backend.entity;

import com.carenest.backend.enums.AlertTriggerSource;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "verification_question_templates", indexes = {
        @Index(name = "idx_vqt_source_order", columnList = "trigger_source, sort_order")
})
@Getter
@Setter
@DynamicInsert
public class VerificationQuestionTemplate {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "trigger_source", nullable = false, length = 40)
    private AlertTriggerSource triggerSource;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "questions_json", nullable = false)
    private JsonNode questionsJson;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 1;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_manager_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_vqt_manager"))
    private Manager createdByManager;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
