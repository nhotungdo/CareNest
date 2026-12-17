package com.carenest.backend.repository;

import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.EmergencyDispatchLog;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.DispatchStatus;
import com.fasterxml.jackson.core.type.TypeReference;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class EmergencyDispatchLogRepository {
    private static final TypeReference<List<DispatchRecord>> LIST_TYPE = new TypeReference<>() {};

    private record DispatchRecord(
            String id,
            String staffId,
            String staffName,
            String dispatchHotline,
            String dispatchUnit,
            String elderAddressSnapshot,
            String symptomsNote,
            String guardianName,
            String guardianPhone,
            Boolean guardianNotified,
            DispatchStatus dispatchStatus,
            LocalDateTime dispatchedAt) {}

    private final EmergencyAlertRepository alerts;
    private final StaffRepository staffs;

    public List<EmergencyDispatchLog> findByAlert_IdOrderByDispatchedAtDesc(String alertId) {
        EmergencyAlert alert = alerts.findById(alertId).orElse(null);
        if (alert == null) return List.of();
        return readRecords(alert).stream()
                .map(r -> toEntity(r, alert))
                .sorted(Comparator.comparing(
                        (EmergencyDispatchLog d) -> d.getDispatchedAt() == null ? LocalDateTime.MIN : d.getDispatchedAt()
                ).reversed())
                .toList();
    }

    public List<EmergencyDispatchLog> findByDispatchedAtBetweenOrderByDispatchedAtDesc(
            LocalDateTime start, LocalDateTime end) {
        List<EmergencyDispatchLog> out = new ArrayList<>();
        for (EmergencyAlert alert : alerts.findAll()) {
            for (DispatchRecord r : readRecords(alert)) {
                if (r.dispatchedAt() != null
                        && (start == null || !r.dispatchedAt().isBefore(start))
                        && (end == null || !r.dispatchedAt().isAfter(end))) {
                    out.add(toEntity(r, alert));
                }
            }
        }
        out.sort(Comparator.comparing(
                (EmergencyDispatchLog d) -> d.getDispatchedAt() == null ? LocalDateTime.MIN : d.getDispatchedAt()
        ).reversed());
        return out;
    }

    public boolean existsByStaff_Id(String staffId) {
        if (staffId == null) return false;
        for (EmergencyAlert alert : alerts.findAll()) {
            for (DispatchRecord r : readRecords(alert)) {
                if (staffId.equals(r.staffId())) return true;
            }
        }
        return false;
    }

    public EmergencyDispatchLog save(EmergencyDispatchLog entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getDispatchedAt() == null) {
            entity.setDispatchedAt(LocalDateTime.now());
        }
        EmergencyAlert alert = entity.getAlert() != null && entity.getAlert().getId() != null
                ? alerts.findById(entity.getAlert().getId()).orElse(entity.getAlert())
                : null;
        if (alert != null) {
            List<DispatchRecord> list = new ArrayList<>(readRecords(alert));
            list.removeIf(r -> entity.getId().equals(r.id()));
            list.add(toRecord(entity));
            alert.setDispatchLogsJson(JsonPayloadCodec.toJson(list));
            alerts.save(alert);
        }
        return entity;
    }

    private List<DispatchRecord> readRecords(EmergencyAlert alert) {
        String json = alert.getDispatchLogsJson();
        if (json == null || json.isBlank()) return List.of();
        try {
            List<DispatchRecord> list = JsonPayloadCodec.mapper().readValue(json, LIST_TYPE);
            return list == null ? List.of() : list;
        } catch (Exception ex) {
            return List.of();
        }
    }

    private static DispatchRecord toRecord(EmergencyDispatchLog d) {
        return new DispatchRecord(
                d.getId(),
                d.getStaff() != null ? d.getStaff().getId() : null,
                d.getStaff() != null ? d.getStaff().getFullName() : null,
                d.getDispatchHotline(),
                d.getDispatchUnit(),
                d.getElderAddressSnapshot(),
                d.getSymptomsNote(),
                d.getGuardianName(),
                d.getGuardianPhone(),
                d.getGuardianNotified(),
                d.getDispatchStatus(),
                d.getDispatchedAt());
    }

    private EmergencyDispatchLog toEntity(DispatchRecord r, EmergencyAlert alert) {
        EmergencyDispatchLog d = new EmergencyDispatchLog();
        d.setId(r.id());
        d.setAlert(alert);
        if (r.staffId() != null) {
            Staff st = staffs.findById(r.staffId()).orElseGet(() -> {
                Staff stub = new Staff();
                stub.setId(r.staffId());
                stub.setFullName(r.staffName());
                return stub;
            });
            d.setStaff(st);
        }
        d.setDispatchHotline(r.dispatchHotline());
        d.setDispatchUnit(r.dispatchUnit());
        d.setElderAddressSnapshot(r.elderAddressSnapshot());
        d.setSymptomsNote(r.symptomsNote());
        d.setGuardianName(r.guardianName());
        d.setGuardianPhone(r.guardianPhone());
        d.setGuardianNotified(r.guardianNotified());
        d.setDispatchStatus(r.dispatchStatus());
        d.setDispatchedAt(r.dispatchedAt());
        return d;
    }
}
