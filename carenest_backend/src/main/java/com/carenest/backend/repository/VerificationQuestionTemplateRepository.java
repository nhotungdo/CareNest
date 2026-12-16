package com.carenest.backend.repository;

import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.entity.VerificationQuestionTemplate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class VerificationQuestionTemplateRepository {
    public static final String GROUP = "VERIFICATION_TEMPLATE";
    private final SystemConfigRepository configs;

    private static final Comparator<VerificationQuestionTemplate> ORDER = Comparator
            .comparingInt((VerificationQuestionTemplate t) -> t.getSortOrder() == null ? 0 : t.getSortOrder())
            .thenComparing(t -> t.getCreatedAt() == null ? LocalDateTime.MIN : t.getCreatedAt());

    public List<VerificationQuestionTemplate> findAll() {
        return findAllByOrderBySortOrderAscCreatedAtAsc();
    }

    public List<VerificationQuestionTemplate> findAllByOrderBySortOrderAscCreatedAtAsc() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).stream()
                .map(this::decode)
                .sorted(ORDER)
                .toList();
    }

    public List<VerificationQuestionTemplate> findByIsActiveTrueOrderBySortOrderAscCreatedAtAsc() {
        return configs.findByConfigGroupAndIsActiveTrueOrderByCreatedAtAsc(GROUP).stream()
                .map(this::decode)
                .filter(t -> Boolean.TRUE.equals(t.getIsActive()))
                .sorted(ORDER)
                .toList();
    }

    public List<VerificationQuestionTemplate> findByTriggerSourceOrderBySortOrderAscCreatedAtAsc(String triggerSource) {
        return findAllByOrderBySortOrderAscCreatedAtAsc().stream()
                .filter(t -> triggerSource != null && triggerSource.equals(t.getTriggerSource()))
                .toList();
    }

    public List<VerificationQuestionTemplate> findByTriggerSourceAndIsActiveTrueOrderBySortOrderAscCreatedAtAsc(
            String triggerSource) {
        return findByIsActiveTrueOrderBySortOrderAscCreatedAtAsc().stream()
                .filter(t -> triggerSource != null && triggerSource.equals(t.getTriggerSource()))
                .toList();
    }

    public Optional<VerificationQuestionTemplate> findById(String id) {
        return configs.findByConfigGroupAndConfigKey(GROUP, id).map(this::decode);
    }

    public VerificationQuestionTemplate save(VerificationQuestionTemplate entity) {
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
        row.setIsActive(!Boolean.FALSE.equals(entity.getIsActive()));
        configs.save(row);
        return entity;
    }

    public void delete(VerificationQuestionTemplate entity) {
        if (entity != null && entity.getId() != null) {
            deleteById(entity.getId());
        }
    }

    public void deleteById(String id) {
        configs.findByConfigGroupAndConfigKey(GROUP, id).ifPresent(configs::delete);
    }

    public long count() {
        return configs.findByConfigGroupOrderByCreatedAtAsc(GROUP).size();
    }

    private VerificationQuestionTemplate decode(SystemConfig c) {
        VerificationQuestionTemplate t = JsonPayloadCodec.fromJson(c.getPayloadJson(), VerificationQuestionTemplate.class);
        if (t.getId() == null) t.setId(c.getConfigKey());
        if (t.getCreatedAt() == null) t.setCreatedAt(c.getCreatedAt());
        return t;
    }
}
