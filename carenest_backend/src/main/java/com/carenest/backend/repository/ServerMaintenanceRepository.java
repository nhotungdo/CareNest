package com.carenest.backend.repository;

import com.carenest.backend.entity.AdminOperation;
import com.carenest.backend.entity.ServerMaintenance;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ServerMaintenanceRepository {
    public static final String TYPE = "MAINTENANCE";
    private final AdminOperationRepository ops;

    public Page<ServerMaintenance> findByAdmin_Id(String id, Pageable page) {
        List<ServerMaintenance> all = ops.findByRecordTypeOrderByCreatedAtDesc(TYPE).stream()
                .map(this::decode)
                .filter(m -> m.getAdmin() != null && id != null && id.equals(m.getAdmin().getId()))
                .toList();
        return JsonPayloadCodec.toPage(all, page);
    }

    public Page<ServerMaintenance> findAllByOrderByPerformedAtDesc(Pageable page) {
        List<ServerMaintenance> all = ops.findByRecordTypeOrderByCreatedAtDesc(TYPE).stream()
                .map(this::decode)
                .sorted(Comparator.comparing(
                        (ServerMaintenance m) -> m.getPerformedAt() == null ? LocalDateTime.MIN : m.getPerformedAt()
                ).reversed())
                .toList();
        return JsonPayloadCodec.toPage(all, page);
    }

    public List<ServerMaintenance> findAll() {
        return ops.findByRecordTypeOrderByCreatedAtDesc(TYPE).stream().map(this::decode).toList();
    }

    public Optional<ServerMaintenance> findById(String id) {
        return ops.findByIdAndRecordType(id, TYPE).map(this::decode);
    }

    public ServerMaintenance save(ServerMaintenance entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getPerformedAt() == null) entity.setPerformedAt(LocalDateTime.now());
        AdminOperation row = ops.findByIdAndRecordType(entity.getId(), TYPE).orElseGet(() -> {
            AdminOperation n = new AdminOperation();
            n.setId(entity.getId());
            return n;
        });
        row.setRecordType(TYPE);
        row.setTitle(entity.getActionTitle());
        row.setStatus(entity.getStatus() != null ? entity.getStatus().name() : "COMPLETED");
        row.setActorId(entity.getAdmin() != null ? entity.getAdmin().getId() : null);
        row.setActorRole("ADMIN");
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        ops.save(row);
        return entity;
    }

    public long count() {
        return ops.countByRecordType(TYPE);
    }

    private ServerMaintenance decode(AdminOperation op) {
        ServerMaintenance m = JsonPayloadCodec.fromJson(op.getPayloadJson(), ServerMaintenance.class);
        if (m.getId() == null) m.setId(op.getId());
        return m;
    }
}
