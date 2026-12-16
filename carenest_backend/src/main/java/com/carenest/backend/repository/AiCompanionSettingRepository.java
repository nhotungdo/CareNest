package com.carenest.backend.repository;

import com.carenest.backend.entity.AiCompanionSetting;
import com.carenest.backend.entity.Elder;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class AiCompanionSettingRepository {
    private final ElderRepository elders;

    public Optional<AiCompanionSetting> findByElderId(String elderId) {
        if (elderId == null) return Optional.empty();
        return elders.findById(elderId)
                .map(Elder::getCompanionSettingsJson)
                .filter(j -> j != null && !j.isBlank())
                .map(j -> {
                    AiCompanionSetting s = JsonPayloadCodec.fromJson(j, AiCompanionSetting.class);
                    if (s.getElderId() == null) s.setElderId(elderId);
                    return s;
                });
    }

    public AiCompanionSetting save(AiCompanionSetting entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        entity.setUpdatedAt(LocalDateTime.now());
        if (entity.getElderId() != null) {
            elders.findById(entity.getElderId()).ifPresent(elder -> {
                elder.setCompanionSettingsJson(JsonPayloadCodec.toJson(entity));
                elders.save(elder);
            });
        }
        return entity;
    }
}
