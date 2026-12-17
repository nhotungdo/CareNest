package com.carenest.backend.repository;

import com.carenest.backend.entity.AiVoiceProfile;
import com.carenest.backend.entity.SystemConfig;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AiVoiceProfileRepository {
    public static final String GROUP = "AI_VOICE_PROFILE";
    private final SystemConfigRepository configs;

    public List<AiVoiceProfile> findAll() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).stream()
                .map(this::decode)
                .toList();
    }

    public List<AiVoiceProfile> findByIsActiveTrue() {
        return configs.findByConfigGroupAndIsActiveTrueOrderByCreatedAtAsc(GROUP).stream()
                .map(this::decode)
                .filter(v -> Boolean.TRUE.equals(v.getIsActive()))
                .toList();
    }

    public Optional<AiVoiceProfile> findById(String id) {
        return configs.findByConfigGroupAndConfigKey(GROUP, id).map(this::decode);
    }

    public AiVoiceProfile save(AiVoiceProfile entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getCreatedAt() == null) entity.setCreatedAt(LocalDateTime.now());
        SystemConfig row = configs.findByConfigGroupAndConfigKey(GROUP, entity.getId())
                .orElseGet(SystemConfig::new);
        row.setConfigGroup(GROUP);
        row.setConfigKey(entity.getId());
        row.setPayloadJson(JsonPayloadCodec.toJson(entity));
        row.setIsActive(!Boolean.FALSE.equals(entity.getIsActive()));
        configs.save(row);
        return entity;
    }

    public long count() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).size();
    }

    private AiVoiceProfile decode(SystemConfig c) {
        AiVoiceProfile v = JsonPayloadCodec.fromJson(c.getPayloadJson(), AiVoiceProfile.class);
        if (v.getId() == null) v.setId(c.getConfigKey());
        return v;
    }
}
