package com.carenest.backend.repository;

import com.carenest.backend.entity.RolePermission;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.enums.UserRole;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RolePermissionRepository {
    public static final String GROUP = "ROLE_PERMISSION";
    private final SystemConfigRepository configs;

    public Optional<RolePermission> findByRoleCode(UserRole roleCode) {
        if (roleCode == null) return Optional.empty();
        return configs.findByConfigGroupAndConfigKey(GROUP, roleCode.name()).map(this::decode);
    }

    public List<RolePermission> findAll() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).stream()
                .map(this::decode)
                .toList();
    }

    public RolePermission save(RolePermission entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        entity.setUpdatedAt(LocalDateTime.now());
        String key = entity.getRoleCode() != null ? entity.getRoleCode().name() : entity.getId();
        SystemConfig row = configs.findByConfigGroupAndConfigKey(GROUP, key)
                .orElseGet(SystemConfig::new);
        row.setConfigGroup(GROUP);
        row.setConfigKey(key);
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        row.setIsActive(true);
        row.setUpdatedByAdmin(entity.getUpdatedByAdmin());
        configs.save(row);
        return entity;
    }

    private RolePermission decode(SystemConfig c) {
        RolePermission rp = JsonPayloadCodec.fromJson(c.getPayloadJson(), RolePermission.class);
        if (rp.getId() == null) rp.setId(c.getId());
        if (rp.getUpdatedAt() == null) rp.setUpdatedAt(c.getUpdatedAt());
        return rp;
    }
}
