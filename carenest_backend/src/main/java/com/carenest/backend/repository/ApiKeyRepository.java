package com.carenest.backend.repository;

import com.carenest.backend.entity.AdminOperation;
import com.carenest.backend.entity.ApiKey;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ApiKeyRepository {
    public static final String TYPE = "API_KEY";
    private final AdminOperationRepository ops;

    public List<ApiKey> findAll() {
        return findAllByOrderByCreatedAtDesc();
    }

    public List<ApiKey> findAllByOrderByCreatedAtDesc() {
        return ops.findByRecordTypeOrderByCreatedAtDesc(TYPE).stream().map(this::decode).toList();
    }

    public Optional<ApiKey> findFirstByProviderAndStatusOrderByCreatedAtDesc(String provider, String status) {
        return findByProviderAndStatusOrderByCreatedAtDesc(provider, status).stream().findFirst();
    }

    public List<ApiKey> findByProviderAndStatusOrderByCreatedAtDesc(String provider, String status) {
        return findAllByOrderByCreatedAtDesc().stream()
                .filter(k -> provider != null && provider.equalsIgnoreCase(k.getProvider())
                        && status != null && status.equalsIgnoreCase(k.getStatus()))
                .toList();
    }

    public boolean existsByProvider(String provider) {
        return findAllByOrderByCreatedAtDesc().stream()
                .anyMatch(k -> provider != null && provider.equalsIgnoreCase(k.getProvider()));
    }

    public Optional<ApiKey> findById(String id) {
        return ops.findByIdAndRecordType(id, TYPE).map(this::decode);
    }

    public ApiKey save(ApiKey entity) {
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
        row.setTitle(entity.getName());
        row.setStatus(entity.getStatus() != null ? entity.getStatus() : "ACTIVE");
        row.setActorId(entity.getCreatedByAdmin() != null ? entity.getCreatedByAdmin().getId() : null);
        row.setActorRole("ADMIN");
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        ops.save(row);
        return entity;
    }

    public void delete(ApiKey entity) {
        if (entity != null && entity.getId() != null) {
            deleteById(entity.getId());
        }
    }

    public void deleteById(String id) {
        ops.findByIdAndRecordType(id, TYPE).ifPresent(ops::delete);
    }

    public long count() {
        return ops.countByRecordType(TYPE);
    }

    private ApiKey decode(AdminOperation op) {
        ApiKey k = JsonPayloadCodec.fromJson(op.getPayloadJson(), ApiKey.class);
        if (k.getId() == null) k.setId(op.getId());
        if (k.getCreatedAt() == null) k.setCreatedAt(op.getCreatedAt());
        return k;
    }
}
