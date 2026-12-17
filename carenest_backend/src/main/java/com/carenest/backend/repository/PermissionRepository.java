package com.carenest.backend.repository;

import com.carenest.backend.entity.Permission;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.enums.UserRole;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class PermissionRepository {
    public static final String GROUP = "PERMISSION";
    private final SystemConfigRepository configs;

    public List<Permission> findAll() {
        return findAllByOrderByRoleCodeAscSortOrderAsc();
    }

    public List<Permission> findByRoleCodeOrderBySortOrderAsc(UserRole roleCode) {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).stream()
                .map(this::decode)
                .filter(p -> p.getRoleCode() == roleCode)
                .sorted(Comparator.comparingInt(p -> p.getSortOrder() == null ? 0 : p.getSortOrder()))
                .toList();
    }

    public List<Permission> findAllByOrderByRoleCodeAscSortOrderAsc() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).stream()
                .map(this::decode)
                .sorted(Comparator
                        .comparing((Permission p) -> p.getRoleCode() == null ? "" : p.getRoleCode().name())
                        .thenComparingInt(p -> p.getSortOrder() == null ? 0 : p.getSortOrder()))
                .toList();
    }

    public Optional<Permission> findById(String code) {
        return configs.findByConfigGroupAndConfigKey(GROUP, code).map(this::decode);
    }

    public Permission save(Permission entity) {
        if (entity.getCode() == null || entity.getCode().isBlank()) {
            entity.setCode(UUID.randomUUID().toString());
        }
        SystemConfig row = configs.findByConfigGroupAndConfigKey(GROUP, entity.getCode())
                .orElseGet(SystemConfig::new);
        row.setConfigGroup(GROUP);
        row.setConfigKey(entity.getCode());
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        row.setIsActive(true);
        configs.save(row);
        return entity;
    }

    public List<Permission> saveAll(Iterable<Permission> entities) {
        List<Permission> out = new java.util.ArrayList<>();
        for (Permission p : entities) out.add(save(p));
        return out;
    }

    public long count() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).size();
    }

    private Permission decode(SystemConfig c) {
        Permission p = JsonPayloadCodec.fromJson(c.getPayloadJson(), Permission.class);
        if (p.getCode() == null) p.setCode(c.getConfigKey());
        return p;
    }
}
