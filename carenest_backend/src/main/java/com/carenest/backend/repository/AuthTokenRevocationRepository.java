package com.carenest.backend.repository;

import com.carenest.backend.entity.AuthTokenRevocation;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.enums.UserRole;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AuthTokenRevocationRepository {
    public static final String GROUP = "TOKEN_REVOCATION";
    private final SystemConfigRepository configs;

    public Optional<AuthTokenRevocation> findByAccountIdAndAccountRole(String accountId, UserRole accountRole) {
        if (accountId == null || accountRole == null) return Optional.empty();
        return configs.findByConfigGroupAndConfigKey(GROUP, key(accountId, accountRole))
                .map(c -> JsonPayloadCodec.fromJson(c.getPayloadJson(), AuthTokenRevocation.class));
    }

    public AuthTokenRevocation save(AuthTokenRevocation entity) {
        String k = key(entity.getAccountId(), entity.getAccountRole());
        SystemConfig row = configs.findByConfigGroupAndConfigKey(GROUP, k)
                .orElseGet(SystemConfig::new);
        row.setConfigGroup(GROUP);
        row.setConfigKey(k);
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        row.setIsActive(true);
        configs.save(row);
        return entity;
    }

    private static String key(String accountId, UserRole role) {
        return role.name() + ":" + accountId;
    }
}
