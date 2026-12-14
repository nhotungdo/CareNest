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
@Table(name = "database_backups", indexes = {
        @Index(name = "idx_database_backups_created", columnList = "created_at DESC")
})
@Getter
@Setter
public class DatabaseBackup {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "backup_name", nullable = false, length = 160)
    private String backupName;

    @Column(name = "backup_type", nullable = false, length = 20)
    private String backupType = "MANUAL";

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes = 0L;

    @Column(name = "table_count", nullable = false)
    private int tableCount = 0;

    @Column(name = "total_rows", nullable = false)
    private long totalRows = 0L;

    @Column(name = "checksum", nullable = false, length = 64)
    private String checksum;

    @Column(name = "snapshot_json", columnDefinition = "LONGTEXT")
    private String snapshotJson;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "COMPLETED";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_admin_id", columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_database_backups_admin"))
    private Admin createdByAdmin;

    @Column(name = "restored_at")
    private LocalDateTime restoredAt;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
