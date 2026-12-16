package com.carenest.backend.entity;

import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackSenderType;
import com.carenest.backend.enums.FeedbackStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "feedbacks", indexes = {
        @Index(name = "idx_feedbacks_category_status", columnList = "category, status")
})
@Getter
@Setter
public class Feedback {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 20)
    private FeedbackCategory category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handled_by_admin_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_feedbacks_admin"))
    private Admin handledByAdmin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handled_by_manager_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_feedbacks_manager"))
    private Manager handledByManager;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "sender_type", nullable = false, length = 20)
    private FeedbackSenderType senderType;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "sender_id", nullable = false, length = 36)
    private String senderId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private FeedbackStatus status = FeedbackStatus.NEW;

    @Column(name = "resolution_note", columnDefinition = "TEXT")
    private String resolutionNote;

    @Column(name = "metadata_json", columnDefinition = "JSON")
    private String metadataJson;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
