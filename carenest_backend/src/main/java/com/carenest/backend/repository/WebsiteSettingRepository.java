package com.carenest.backend.repository;

import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.entity.WebsiteSetting;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class WebsiteSettingRepository {
    public static final String GROUP = "WEBSITE_SETTING";
    private final SystemConfigRepository configs;

    public List<WebsiteSetting> findAll() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).stream()
                .map(c -> decode(c))
                .toList();
    }

    public Optional<WebsiteSetting> findById(String id) {
        return configs.findByConfigGroupAndConfigKey(GROUP, id).map(this::decode);
    }

    public WebsiteSetting save(WebsiteSetting entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        entity.setUpdatedAt(LocalDateTime.now());
        SystemConfig row = configs.findByConfigGroupAndConfigKey(GROUP, entity.getId())
                .orElseGet(SystemConfig::new);
        row.setConfigGroup(GROUP);
        row.setConfigKey(entity.getId());
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        row.setIsActive(true);
        row.setUpdatedByAdmin(entity.getUpdatedByAdmin());
        configs.save(row);
        return entity;
    }

    public long count() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).size();
    }

    private WebsiteSetting decode(SystemConfig c) {
        WebsiteSetting w = JsonPayloadCodec.fromJson(c.getPayloadJson(), WebsiteSetting.class);
        if (w.getId() == null) w.setId(c.getConfigKey());
        if (w.getUpdatedAt() == null) w.setUpdatedAt(c.getUpdatedAt());
        return w;
    }
}
