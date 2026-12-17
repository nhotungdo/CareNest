package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "admin_operations", indexes = {
        @Index(name = "idx_admin_ops_type_created", columnList = "record_type, created_at"),
        @Index(name = "idx_admin_ops_type_status", columnList = "record_type, status")
})
@Getter
@Setter
public class AdminOperation {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @PrePersist
    void ensureId() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
    }

    @Column(name = "record_type", nullable = false, length = 30)
    private String recordType;

    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "status", nullable = false, length = 30)
    private String status = "ACTIVE";

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "actor_id", length = 36)
    private String actorId;

    @Column(name = "actor_role", length = 30)
    private String actorRole;

    @Column(name = "payload_json", nullable = false, columnDefinition = "JSON")
    private String payloadJson;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
