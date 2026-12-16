package com.carenest.backend.repository;

import com.carenest.backend.entity.AdminOperation;
import com.carenest.backend.entity.DatabaseBackup;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class DatabaseBackupRepository {
    public static final String TYPE = "BACKUP";
    private final AdminOperationRepository ops;

    public List<DatabaseBackup> findAll() {
        return findAllByOrderByCreatedAtDesc();
    }

    public List<DatabaseBackup> findAllByOrderByCreatedAtDesc() {
        return ops.findByRecordTypeOrderByCreatedAtDesc(TYPE).stream().map(this::decode).toList();
    }

    public Optional<DatabaseBackup> findById(String id) {
        return ops.findByIdAndRecordType(id, TYPE).map(this::decode);
    }

    public DatabaseBackup save(DatabaseBackup entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getCreatedAt() == null) entity.setCreatedAt(LocalDateTime.now());
        AdminOperation row = ops.findByIdAndRecordType(entity.getId(), TYPE).orElseGet(() -> {
            AdminOperation n = new AdminOperation();
            n.setId(entity.getId());
            return n;
        });
        row.setRecordType(TYPE);
        row.setTitle(entity.getBackupName());
        row.setStatus(entity.getStatus() != null ? entity.getStatus() : "COMPLETED");
        row.setActorId(entity.getCreatedByAdmin() != null ? entity.getCreatedByAdmin().getId() : null);
        row.setActorRole("ADMIN");
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        ops.save(row);
        return entity;
    }

    public void deleteById(String id) {
        ops.findByIdAndRecordType(id, TYPE).ifPresent(ops::delete);
    }

    public long count() {
        return ops.countByRecordType(TYPE);
    }

    private DatabaseBackup decode(AdminOperation op) {
        DatabaseBackup b = JsonPayloadCodec.fromJson(op.getPayloadJson(), DatabaseBackup.class);
        if (b.getId() == null) b.setId(op.getId());
        if (b.getCreatedAt() == null) b.setCreatedAt(op.getCreatedAt());
        return b;
    }
}
