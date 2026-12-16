package com.carenest.backend.repository;

import com.carenest.backend.entity.AiPromptTemplate;
import com.carenest.backend.entity.SystemConfig;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AiPromptTemplateRepository {
    public static final String GROUP = "AI_PROMPT_TEMPLATE";
    private final SystemConfigRepository configs;

    public List<AiPromptTemplate> findAll() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).stream()
                .map(this::decode)
                .toList();
    }

    public List<AiPromptTemplate> findByStatus(String status) {
        return findAll().stream()
                .filter(t -> status != null && status.equals(t.getStatus()))
                .toList();
    }

    public Optional<AiPromptTemplate> findFirstByIsDefaultTrueAndStatus(String status) {
        return findByStatus(status).stream()
                .filter(t -> Boolean.TRUE.equals(t.getIsDefault()))
                .findFirst();
    }

    public Optional<AiPromptTemplate> findById(String id) {
        return configs.findByConfigGroupAndConfigKey(GROUP, id).map(this::decode);
    }

    public AiPromptTemplate save(AiPromptTemplate entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        LocalDateTime now = LocalDateTime.now();
        if (entity.getCreatedAt() == null) entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        SystemConfig row = configs.findByConfigGroupAndConfigKey(GROUP, entity.getId())
                .orElseGet(SystemConfig::new);
        row.setConfigGroup(GROUP);
        row.setConfigKey(entity.getId());
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        row.setIsActive(!"ARCHIVED".equalsIgnoreCase(entity.getStatus()));
        configs.save(row);
        return entity;
    }

    public long count() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).size();
    }

    private AiPromptTemplate decode(SystemConfig c) {
        AiPromptTemplate t = JsonPayloadCodec.fromJson(c.getPayloadJson(), AiPromptTemplate.class);
        if (t.getId() == null) t.setId(c.getConfigKey());
        return t;
    }
}
