package com.carenest.backend.repository;

import com.carenest.backend.entity.AdminOperation;
import com.carenest.backend.entity.SystemUpdate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class SystemUpdateRepository {
    public static final String TYPE = "SYSTEM_UPDATE";
    private final AdminOperationRepository ops;

    public List<SystemUpdate> findAll() {
        return findAllByOrderByCreatedAtDesc();
    }

    public List<SystemUpdate> findAllByOrderByCreatedAtDesc() {
        return ops.findByRecordTypeOrderByCreatedAtDesc(TYPE).stream().map(this::decode).toList();
    }

    public Optional<SystemUpdate> findById(String id) {
        return ops.findByIdAndRecordType(id, TYPE).map(this::decode);
    }

    public SystemUpdate save(SystemUpdate entity) {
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
        row.setTitle(entity.getTitle());
        row.setStatus(entity.getDeploymentStatus() != null ? entity.getDeploymentStatus() : "PENDING");
        row.setActorId(entity.getDeployedByAdmin() != null ? entity.getDeployedByAdmin().getId() : null);
        row.setActorRole("ADMIN");
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        ops.save(row);
        return entity;
    }

    public long count() {
        return ops.countByRecordType(TYPE);
    }

    private SystemUpdate decode(AdminOperation op) {
        SystemUpdate u = JsonPayloadCodec.fromJson(op.getPayloadJson(), SystemUpdate.class);
        if (u.getId() == null) u.setId(op.getId());
        if (u.getCreatedAt() == null) u.setCreatedAt(op.getCreatedAt());
        return u;
    }
}
