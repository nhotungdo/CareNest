package com.carenest.backend.repository;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CaregiverAvailability;
import com.fasterxml.jackson.core.type.TypeReference;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CaregiverAvailabilityRepository {
    private static final TypeReference<List<CaregiverAvailability>> LIST_TYPE = new TypeReference<>() {};

    private final CaregiverRepository caregivers;

    public List<CaregiverAvailability> findByCaregiverIdAndStartsAtLessThanAndEndsAtGreaterThanOrderByStartsAt(
            String caregiverId, LocalDateTime end, LocalDateTime start) {
        Caregiver cg = caregivers.findById(caregiverId).orElse(null);
        if (cg == null) return List.of();
        return readSlots(cg).stream()
                .filter(s -> s.getStartsAt() != null && s.getEndsAt() != null
                        && s.getStartsAt().isBefore(end) && s.getEndsAt().isAfter(start))
                .sorted(Comparator.comparing(CaregiverAvailability::getStartsAt))
                .toList();
    }

    public Optional<CaregiverAvailability> findByIdAndCaregiverId(String id, String caregiverId) {
        Caregiver cg = caregivers.findById(caregiverId).orElse(null);
        if (cg == null) return Optional.empty();
        return readSlots(cg).stream().filter(s -> id != null && id.equals(s.getId())).findFirst();
    }

    public boolean existsByCaregiverIdAndStartsAtLessThanAndEndsAtGreaterThanAndIdNot(
            String caregiverId, LocalDateTime end, LocalDateTime start, String excludedId) {
        Caregiver cg = caregivers.findById(caregiverId).orElse(null);
        if (cg == null) return false;
        return readSlots(cg).stream()
                .anyMatch(s -> s.getStartsAt() != null && s.getEndsAt() != null
                        && s.getStartsAt().isBefore(end) && s.getEndsAt().isAfter(start)
                        && (excludedId == null || !excludedId.equals(s.getId())));
    }

    public CaregiverAvailability save(CaregiverAvailability entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getCaregiverId() != null) {
            caregivers.findById(entity.getCaregiverId()).ifPresent(cg -> {
                List<CaregiverAvailability> list = new ArrayList<>(readSlots(cg));
                list.removeIf(s -> entity.getId().equals(s.getId()));
                list.add(entity);
                cg.setAvailabilityJson(JsonPayloadCodec.toJson(list));
                caregivers.save(cg);
            });
        }
        return entity;
    }

    public void delete(CaregiverAvailability entity) {
        if (entity == null || entity.getId() == null || entity.getCaregiverId() == null) return;
        caregivers.findById(entity.getCaregiverId()).ifPresent(cg -> {
            List<CaregiverAvailability> list = new ArrayList<>(readSlots(cg));
            if (list.removeIf(s -> entity.getId().equals(s.getId()))) {
                cg.setAvailabilityJson(JsonPayloadCodec.toJson(list));
                caregivers.save(cg);
            }
        });
    }

    private List<CaregiverAvailability> readSlots(Caregiver cg) {
        String json = cg.getAvailabilityJson();
        if (json == null || json.isBlank()) return List.of();
        try {
            List<CaregiverAvailability> list = JsonPayloadCodec.mapper().readValue(json, LIST_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception ex) {
            return List.of();
        }
    }
}
