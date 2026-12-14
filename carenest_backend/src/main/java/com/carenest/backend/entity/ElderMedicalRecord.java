package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "elder_medical_records", indexes = {
        @Index(name = "idx_medical_records_elder", columnList = "elder_id, created_at DESC")
})
@Getter
@Setter
public class ElderMedicalRecord {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_medical_records_elder"))
    private Elder elder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by_family_id", columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_medical_records_family"))
    private FamilyMember uploadedByFamily;

    @Column(name = "title", nullable = false, length = 160)
    private String title;

    @Column(name = "record_type", nullable = false, length = 40)
    private String recordType = "GENERAL";

    @Column(name = "hospital_name", length = 160)
    private String hospitalName;

    @Column(name = "record_date")
    private LocalDate recordDate;

    @Column(name = "notes", columnDefinition = "TEXT")
    private String notes;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "content_type", length = 120)
    private String contentType;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "file_data", columnDefinition = "LONGBLOB")
    private byte[] fileData;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
