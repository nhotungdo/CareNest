package com.carenest.backend.repository;

import com.carenest.backend.entity.AdminOperation;
import com.carenest.backend.entity.SystemAuditLog;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class SystemAuditLogRepository {
    public static final String TYPE = "AUDIT_LOG";
    private final AdminOperationRepository ops;

    public Page<SystemAuditLog> findAllByOrderByCreatedAtDesc(Pageable pageable) {
        return ops.findByRecordTypeOrderByCreatedAtDesc(TYPE, pageable).map(this::decode);
    }

    public Page<SystemAuditLog> findByActorRoleOrderByCreatedAtDesc(String actorRole, Pageable pageable) {
        List<SystemAuditLog> filtered = ops.findByRecordTypeOrderByCreatedAtDesc(TYPE).stream()
                .map(this::decode)
                .filter(l -> actorRole != null && actorRole.equalsIgnoreCase(l.getActorRole()))
                .toList();
        return JsonPayloadCodec.toPage(filtered, pageable);
    }

    public SystemAuditLog save(SystemAuditLog entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getCreatedAt() == null) entity.setCreatedAt(LocalDateTime.now());
        AdminOperation row = new AdminOperation();
        row.setId(entity.getId());
        row.setRecordType(TYPE);
        row.setTitle(entity.getAction());
        row.setStatus(String.valueOf(entity.getStatusCode()));
        row.setActorId(entity.getActorId());
        row.setActorRole(entity.getActorRole());
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        ops.save(row);
        return entity;
    }

    public long count() {
        return ops.countByRecordType(TYPE);
    }

    private SystemAuditLog decode(AdminOperation op) {
        SystemAuditLog l = JsonPayloadCodec.fromJson(op.getPayloadJson(), SystemAuditLog.class);
        if (l.getId() == null) l.setId(op.getId());
        if (l.getCreatedAt() == null) l.setCreatedAt(op.getCreatedAt());
        return l;
    }
}
