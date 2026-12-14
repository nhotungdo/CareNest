package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "elder_medical_attachments", uniqueConstraints = {
        @UniqueConstraint(name = "uk_elder_medical_att_key", columnNames = {"storage_object_key"})
}, indexes = {
        @Index(name = "idx_elder_medical_att_elder", columnList = "elder_id, uploaded_at DESC")
})
@Getter
@Setter
public class ElderMedicalAttachment {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_elder_medical_att_elder"))
    private Elder elder;

    @Column(name = "storage_object_key", nullable = false, length = 255)
    private String storageObjectKey;

    @Column(name = "original_file_name", nullable = false, length = 255)
    private String originalFileName;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private long fileSize = 0L;

    @Column(name = "sheet_object_key", length = 255)
    private String sheetObjectKey;

    @Column(name = "extracted_spo2")
    private Double extractedSpo2;

    @Column(name = "extracted_heart_rate")
    private Integer extractedHeartRate;

    @Column(name = "extracted_pulse")
    private Integer extractedPulse;

    @Column(name = "extracted_info_summary", columnDefinition = "TEXT")
    private String extractedInfoSummary;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "uploaded_by_id", length = 36)
    private String uploadedById;

    @Column(name = "uploaded_by_role", length = 30)
    private String uploadedByRole;

    @Column(name = "uploaded_by_name", length = 120)
    private String uploadedByName;

    @Generated
    @Column(name = "uploaded_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime uploadedAt;
}
