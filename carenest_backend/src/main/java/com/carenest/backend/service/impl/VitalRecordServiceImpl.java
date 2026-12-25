package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.VitalBatchSyncRequest;
import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.dto.response.EmergencyAlertResponse;
import com.carenest.backend.dto.response.MonitoringPolicyDto.CriticalRange;
import com.carenest.backend.dto.response.MonitoringPolicyDto.ElderMonitoringConfigResponse;
import com.carenest.backend.dto.response.MonitoringPolicyDto.WarningRange;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.VitalBatchSyncResponse;
import com.carenest.backend.dto.response.VitalRecordResponse;
import com.carenest.backend.dto.response.VitalSyncResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.SystemConfigRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.HospitalMonitoringConfigService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.VitalRecordService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class VitalRecordServiceImpl implements VitalRecordService {
    private static final long VITAL_DEDUP_WINDOW_SECONDS = 120L;
    private static final List<AlertStatus> OPEN_STATUSES = List.of(AlertStatus.NEW, AlertStatus.PROCESSING);
    private static final String GROUP_DEDUP_SAMPLES = "VITAL_SYNC_DEDUP";
    private static final String GROUP_TRIAGE_STATE = "VITAL_TRIAGE_STATE";
    private static final int MAX_DEDUP_IDS = 500;

    private static final int DEFAULT_CRITICAL_MIN_HR = 45;
    private static final int DEFAULT_CRITICAL_MAX_HR = 130;
    private static final int DEFAULT_CRITICAL_MIN_SPO2 = 90;
    private static final int DEFAULT_CONSECUTIVE_REQUIRED = 3;
    private static final int DEFAULT_CONSECUTIVE_WINDOW_MIN = 15;
    private static final int DEFAULT_COOLDOWN_MIN = 15;

    public enum TriageTier {
        GREEN, YELLOW, RED
    }

    private final VitalRecordRepository repository;
    private final SmartwatchRepository smartwatches;
    private final EmergencyAlertRepository alerts;
    private final MonitoringShiftService shiftService;
    private final AlertStreamService streamService;
    private final UserDataAccess access;

    @Autowired(required = false)
    private HospitalMonitoringConfigService monitoringConfigs;

    @Autowired(required = false)
    private SystemConfigRepository systemConfigs;

    @Autowired(required = false)
    private ObjectMapper objectMapper;

    @Override
    public PageResponse<VitalRecordResponse> list(
            CustomUserDetails actor,
            String elderId,
            LocalDateTime from,
            LocalDateTime to,
            int page,
            int size) {
        access.requireElderAccess(actor, elderId);
        if (from != null || to != null) {
            LocalDateTime safeFrom = from != null ? from : LocalDateTime.now().minusDays(30);
            LocalDateTime safeTo = to != null ? to : LocalDateTime.now().plusMinutes(1);
            var records = repository.findByElder_IdAndMeasuredAtBetweenOrderByMeasuredAtDesc(
                    elderId, safeFrom, safeTo, ApiPage.of(page, size));
            return PageResponse.from(records.map(this::toResponse));
        }
        var records = repository.findByElder_IdAndSmartwatch_Elder_IdOrderByMeasuredAtDesc(
                elderId, elderId, ApiPage.of(page, size));
        return PageResponse.from(records.map(this::toResponse));
    }

    @Override
    @Transactional
    public VitalSyncResponse sync(CustomUserDetails actor, VitalSyncRequest request) {
        Smartwatch watch = loadOwnedConnectedWatch(actor, request.smartwatchId());
        LocalDateTime now = LocalDateTime.now();
        String clientSampleId = trimOrNull(request.clientSampleId());

        Set<String> seenIds = loadDedupIds(watch.getId());
        if (clientSampleId != null && seenIds.contains(clientSampleId)) {
            VitalRecord latest = repository.findFirstByElder_IdOrderByMeasuredAtDesc(watch.getElder().getId())
                    .orElse(null);
            return new VitalSyncResponse(
                    latest == null ? null : toResponse(latest),
                    latest != null && Boolean.TRUE.equals(latest.getIsViolated()),
                    false,
                    null,
                    watch.getBatteryPercent(),
                    now,
                    "GREEN",
                    true);
        }

        LocalDateTime measuredAt = normalizeMeasuredAt(request.measuredAt(), now);
        ElderMonitoringConfigResponse config = resolveElderConfig(watch);
        TriageState state = loadTriageState(watch.getElder().getId());

        SampleOutcome outcome = processSingleSample(
                watch,
                config,
                state,
                request.heartRate(),
                request.spo2(),
                measuredAt);

        if (clientSampleId != null) {
            seenIds.add(clientSampleId);
            saveDedupIds(watch.getId(), seenIds);
        }
        saveTriageState(watch.getElder().getId(), state);

        if (request.batteryPercent() != null) {
            watch.setBatteryPercent(request.batteryPercent());
        }
        watch.setLastSyncAt(now);
        smartwatches.save(watch);
        broadcastVitalSynced(watch, outcome.record(), now);

        return new VitalSyncResponse(
                toResponse(outcome.record()),
                outcome.violated(),
                outcome.alertId() != null,
                outcome.alertId(),
                watch.getBatteryPercent(),
                now,
                outcome.tier().name(),
                false);
    }

    @Override
    @Transactional
    public VitalBatchSyncResponse syncBatch(CustomUserDetails actor, VitalBatchSyncRequest request) {
        Smartwatch watch = loadOwnedConnectedWatch(actor, request.smartwatchId());
        LocalDateTime now = LocalDateTime.now();
        ElderMonitoringConfigResponse config = resolveElderConfig(watch);
        Set<String> seenIds = loadDedupIds(watch.getId());
        TriageState state = loadTriageState(watch.getElder().getId());

        List<VitalBatchSyncRequest.Sample> ordered = new ArrayList<>(request.samples());
        ordered.sort(Comparator.comparing(
                s -> normalizeMeasuredAt(s.measuredAt(), now)));

        int savedCount = 0;
        int deduplicatedCount = 0;
        int redAlertCount = 0;
        int yellowAlertCount = 0;
        List<String> processedIds = new ArrayList<>();
        List<String> triggeredAlertIds = new ArrayList<>();
        Integer latestBattery = request.batteryPercent();
        VitalRecord latestRecord = null;

        for (VitalBatchSyncRequest.Sample sample : ordered) {
            String cid = trimOrNull(sample.clientSampleId());
            if (cid != null && seenIds.contains(cid)) {
                deduplicatedCount++;
                processedIds.add(cid);
                continue;
            }
            if (sample.batteryPercent() != null) {
                latestBattery = sample.batteryPercent();
            }
            LocalDateTime measuredAt = normalizeMeasuredAt(sample.measuredAt(), now);
            SampleOutcome outcome = processSingleSample(
                    watch,
                    config,
                    state,
                    sample.heartRate(),
                    sample.spo2(),
                    measuredAt);
            latestRecord = outcome.record();
            savedCount++;
            if (cid != null) {
                seenIds.add(cid);
                processedIds.add(cid);
            }
            if (outcome.alertId() != null) {
                triggeredAlertIds.add(outcome.alertId());
                if (outcome.tier() == TriageTier.RED) {
                    redAlertCount++;
                } else if (outcome.tier() == TriageTier.YELLOW) {
                    yellowAlertCount++;
                }
            }
        }

        if (!seenIds.isEmpty()) {
            saveDedupIds(watch.getId(), seenIds);
        }
        saveTriageState(watch.getElder().getId(), state);

        if (latestBattery != null) {
            watch.setBatteryPercent(latestBattery);
        }
        watch.setLastSyncAt(now);
        smartwatches.save(watch);
        if (latestRecord != null) {
            broadcastVitalSynced(watch, latestRecord, now);
        }

        return new VitalBatchSyncResponse(
                request.samples().size(),
                savedCount,
                deduplicatedCount,
                redAlertCount,
                yellowAlertCount,
                processedIds,
                triggeredAlertIds,
                watch.getBatteryPercent(),
                now);
    }

    private void broadcastVitalSynced(Smartwatch watch, VitalRecord record, LocalDateTime lastSyncAt) {
        if (streamService == null || watch == null || record == null || watch.getElder() == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", record.getId());
        payload.put("elderId", watch.getElder().getId());
        payload.put("smartwatchId", watch.getId());
        payload.put("heartRate", record.getHeartRate());
        payload.put("spo2", record.getSpo2());
        payload.put("batteryPercent", watch.getBatteryPercent());
        payload.put("measuredAt", record.getMeasuredAt() != null ? record.getMeasuredAt().toString() : (lastSyncAt != null ? lastSyncAt.toString() : null));
        payload.put("lastSyncAt", lastSyncAt != null ? lastSyncAt.toString() : null);
        payload.put("isViolated", Boolean.TRUE.equals(record.getIsViolated()));
        payload.put("watchOnline", true);
        streamService.broadcastCustomEvent("vital.synced", payload);
    }

    private Smartwatch loadOwnedConnectedWatch(CustomUserDetails actor, String smartwatchId) {
        Smartwatch watch = smartwatches.findById(smartwatchId)
                .orElseThrow(() -> new ResourceNotFoundException("Smartwatch not found"));
        access.requireElderAccess(actor, watch.getElder().getId());
        if (!Boolean.TRUE.equals(watch.getIsConnected())) {
            throw new BadRequestException("Smartwatch is disconnected; cannot sync vital signs");
        }
        return watch;
    }

    private SampleOutcome processSingleSample(
            Smartwatch watch,
            ElderMonitoringConfigResponse config,
            TriageState state,
            int heartRate,
            int spo2,
            LocalDateTime measuredAt) {
        TriageTier tier = classifyTier(watch, config, heartRate, spo2);
        boolean violated = tier != TriageTier.GREEN;

        var record = new VitalRecord();
        record.setSmartwatch(watch);
        record.setElder(watch.getElder());
        record.setHeartRate(heartRate);
        record.setSpo2(spo2);
        record.setIsViolated(violated);
        record.setMeasuredAt(measuredAt);
        VitalRecord savedRecord = repository.save(record);
        if (savedRecord.getMeasuredAt() == null) {
            savedRecord.setMeasuredAt(measuredAt);
        }

        String alertId = null;
        if (tier == TriageTier.RED) {
            state.yellowTimestamps.clear();
            String summary = formatCriticalSummary(watch, config, heartRate, spo2);
            alertId = raiseOrDedupAlert(
                    watch,
                    AlertSeverity.CRITICAL,
                    summary,
                    measuredAt);
        } else if (tier == TriageTier.YELLOW) {
            int requiredCount = config != null ? config.consecutiveCountToAlert() : DEFAULT_CONSECUTIVE_REQUIRED;
            int windowMinutes = config != null ? config.consecutiveWindowMinutes() : DEFAULT_CONSECUTIVE_WINDOW_MIN;
            int cooldownMinutes = config != null ? config.alertCooldownMinutes() : DEFAULT_COOLDOWN_MIN;

            LocalDateTime windowStart = measuredAt.minusMinutes(windowMinutes);
            state.yellowTimestamps.removeIf(ts -> ts.isBefore(windowStart));
            state.yellowTimestamps.add(measuredAt);

            boolean enoughConsecutive = state.yellowTimestamps.size() >= requiredCount;
            boolean cooldownElapsed = state.lastYellowAlertAt == null
                    || !measuredAt.isBefore(state.lastYellowAlertAt.plusMinutes(cooldownMinutes));

            if (enoughConsecutive && cooldownElapsed) {
                String summary = formatYellowSummary(
                        watch, config, heartRate, spo2, state.yellowTimestamps.size(), windowMinutes);
                alertId = raiseOrDedupAlert(
                        watch,
                        AlertSeverity.HIGH,
                        summary,
                        measuredAt);
                state.yellowTimestamps.clear();
                state.lastYellowAlertAt = measuredAt;
            }
        } else {
            // GREEN resets the consecutive yellow streak so sporadic spikes don't accumulate
            state.yellowTimestamps.clear();
        }

        return new SampleOutcome(savedRecord, tier, violated, alertId);
    }

    TriageTier classifyTier(
            Smartwatch watch,
            ElderMonitoringConfigResponse config,
            int heartRate,
            int spo2) {
        CriticalRange critical = config != null && config.criticalRange() != null
                ? config.criticalRange()
                : new CriticalRange(DEFAULT_CRITICAL_MIN_HR, DEFAULT_CRITICAL_MAX_HR, DEFAULT_CRITICAL_MIN_SPO2);
        int critMinHr = critical.minHr() != null ? critical.minHr() : DEFAULT_CRITICAL_MIN_HR;
        int critMaxHr = critical.maxHr() != null ? critical.maxHr() : DEFAULT_CRITICAL_MAX_HR;
        int critMinSpo2 = critical.minSpo2() != null ? critical.minSpo2() : DEFAULT_CRITICAL_MIN_SPO2;

        if (heartRate < critMinHr || heartRate > critMaxHr || spo2 <= critMinSpo2) {
            return TriageTier.RED;
        }

        WarningRange warning = config != null && config.warningRange() != null
                ? config.warningRange()
                : new WarningRange(null, watch.getMaxHeartRateSetup(), watch.getMinSpo2Setup());
        Integer warnMinHr = warning.minHr() != null ? warning.minHr() : watch.getMinHeartRateSetup();
        int warnMaxHr = warning.maxHr() != null
                ? warning.maxHr()
                : (watch.getMaxHeartRateSetup() != null ? watch.getMaxHeartRateSetup() : 100);
        int warnMinSpo2 = watch.getMinSpo2Setup() != null
                ? watch.getMinSpo2Setup()
                : (warning.minSpo2() != null ? warning.minSpo2() : 94);

        boolean yellowHr = (warnMinHr != null && heartRate < warnMinHr) || heartRate > warnMaxHr;
        boolean yellowSpo2 = spo2 < warnMinSpo2;
        if (yellowHr || yellowSpo2) {
            return TriageTier.YELLOW;
        }
        return TriageTier.GREEN;
    }

    private String raiseOrDedupAlert(
            Smartwatch watch,
            AlertSeverity severity,
            String summary,
            LocalDateTime eventTime) {
        Elder elder = watch.getElder();
        Optional<EmergencyAlert> existing = alerts
                .findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                        elder.getId(),
                        AlertTriggerSource.WATCH_VITAL_VIOLATION,
                        OPEN_STATUSES,
                        eventTime.minusSeconds(VITAL_DEDUP_WINDOW_SECONDS));

        if (existing.isPresent()) {
            EmergencyAlert alert = existing.get();
            int count = alert.getOccurrenceCount() == null ? 1 : alert.getOccurrenceCount();
            alert.setOccurrenceCount(count + 1);
            if (severity == AlertSeverity.CRITICAL) {
                alert.setSeverity(AlertSeverity.CRITICAL);
            }
            alert.setLastTriggeredAt(eventTime);
            alert.setDescription(summary);
            EmergencyAlert savedAlert = alerts.save(alert);
            streamService.broadcast("alert.deduplicated", toAlertResponse(savedAlert, true));
            return savedAlert.getId();
        }

        var alert = new EmergencyAlert();
        alert.setElder(elder);
        alert.setSmartwatch(watch);
        alert.setTriggerSource(AlertTriggerSource.WATCH_VITAL_VIOLATION);
        alert.setSeverity(severity);
        alert.setWatchVoiceAsked(false);
        alert.setElderRespondedOnWatch(false);
        alert.setAlertStatus(AlertStatus.NEW);
        alert.setOccurrenceCount(1);
        alert.setLastTriggeredAt(eventTime);
        alert.setDescription(summary);
        shiftService.findResponsibleStaffForElder(elder.getId())
                .or(() -> Optional.ofNullable(elder.getAssignedStaff()))
                .ifPresent(alert::setAssignedStaff);
        EmergencyAlert savedAlert = alerts.save(alert);
        streamService.broadcast("alert.created", toAlertResponse(savedAlert, false));
        return savedAlert.getId();
    }

    private String formatCriticalSummary(
            Smartwatch watch, ElderMonitoringConfigResponse config, int hr, int spo2) {
        int critMinHr = config != null && config.criticalRange() != null && config.criticalRange().minHr() != null
                ? config.criticalRange().minHr() : DEFAULT_CRITICAL_MIN_HR;
        int critMaxHr = config != null && config.criticalRange() != null && config.criticalRange().maxHr() != null
                ? config.criticalRange().maxHr() : DEFAULT_CRITICAL_MAX_HR;
        int critMinSpo2 = config != null && config.criticalRange() != null && config.criticalRange().minSpo2() != null
                ? config.criticalRange().minSpo2() : DEFAULT_CRITICAL_MIN_SPO2;
        return String.format(
                "[MỨC ĐỎ] Nhịp tim %d bpm · SpO2 %d%% vượt ngưỡng nguy kịch (%d–%d bpm / >%d%%)",
                hr, spo2, critMinHr, critMaxHr, critMinSpo2);
    }

    private String formatYellowSummary(
            Smartwatch watch,
            ElderMonitoringConfigResponse config,
            int hr,
            int spo2,
            int consecutiveCount,
            int windowMinutes) {
        int warnMaxHr = config != null && config.warningRange() != null && config.warningRange().maxHr() != null
                ? config.warningRange().maxHr()
                : (watch.getMaxHeartRateSetup() != null ? watch.getMaxHeartRateSetup() : 100);
        int warnMinSpo2 = watch.getMinSpo2Setup() != null ? watch.getMinSpo2Setup() : 94;
        return String.format(
                "[MỨC VÀNG · %d lần/%d phút] Nhịp tim %d bpm · SpO2 %d%% (ngưỡng theo dõi ≤%d bpm / ≥%d%%)",
                consecutiveCount, windowMinutes, hr, spo2, warnMaxHr, warnMinSpo2);
    }

    private ElderMonitoringConfigResponse resolveElderConfig(Smartwatch watch) {
        if (monitoringConfigs == null || watch.getElder() == null || watch.getElder().getId() == null) {
            return null;
        }
        try {
            return monitoringConfigs.resolveElderConfigInternal(watch.getElder().getId());
        } catch (Exception ignored) {
            return null;
        }
    }

    private Set<String> loadDedupIds(String smartwatchId) {
        Set<String> ids = new LinkedHashSet<>();
        if (systemConfigs == null || objectMapper == null || smartwatchId == null) {
            return ids;
        }
        systemConfigs.findByConfigGroupAndConfigKey(GROUP_DEDUP_SAMPLES, smartwatchId)
                .filter(c -> c.getPayloadJson() != null)
                .ifPresent(c -> {
                    try {
                        JsonNode root = objectMapper.readTree(c.getPayloadJson());
                        JsonNode arr = root.get("ids");
                        if (arr != null && arr.isArray()) {
                            arr.forEach(item -> {
                                if (item != null && !item.asText("").isBlank()) {
                                    ids.add(item.asText());
                                }
                            });
                        }
                    } catch (Exception ignored) {
                    }
                });
        return ids;
    }

    private void saveDedupIds(String smartwatchId, Set<String> ids) {
        if (systemConfigs == null || objectMapper == null || smartwatchId == null) {
            return;
        }
        List<String> list = new ArrayList<>(ids);
        if (list.size() > MAX_DEDUP_IDS) {
            list = list.subList(list.size() - MAX_DEDUP_IDS, list.size());
        }
        ObjectNode node = objectMapper.createObjectNode();
        ArrayNode arr = objectMapper.createArrayNode();
        list.forEach(arr::add);
        node.set("ids", arr);

        SystemConfig cfg = systemConfigs.findByConfigGroupAndConfigKey(GROUP_DEDUP_SAMPLES, smartwatchId)
                .orElseGet(SystemConfig::new);
        cfg.setConfigGroup(GROUP_DEDUP_SAMPLES);
        cfg.setConfigKey(smartwatchId);
        cfg.setIsActive(true);
        cfg.setPayloadJson(node.toString());
        systemConfigs.save(cfg);
    }

    private TriageState loadTriageState(String elderId) {
        TriageState state = new TriageState();
        if (systemConfigs == null || objectMapper == null || elderId == null) {
            return state;
        }
        systemConfigs.findByConfigGroupAndConfigKey(GROUP_TRIAGE_STATE, elderId)
                .filter(c -> c.getPayloadJson() != null)
                .ifPresent(c -> {
                    try {
                        JsonNode root = objectMapper.readTree(c.getPayloadJson());
                        JsonNode arr = root.get("yellowTimestamps");
                        if (arr != null && arr.isArray()) {
                            arr.forEach(item -> {
                                try {
                                    state.yellowTimestamps.add(
                                            LocalDateTime.parse(item.asText(), DateTimeFormatter.ISO_LOCAL_DATE_TIME));
                                } catch (Exception ignored) {
                                }
                            });
                        }
                        if (root.hasNonNull("lastYellowAlertAt")) {
                            state.lastYellowAlertAt = LocalDateTime.parse(
                                    root.get("lastYellowAlertAt").asText(), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
                        }
                    } catch (Exception ignored) {
                    }
                });
        return state;
    }

    private void saveTriageState(String elderId, TriageState state) {
        if (systemConfigs == null || objectMapper == null || elderId == null) {
            return;
        }
        ObjectNode node = objectMapper.createObjectNode();
        ArrayNode arr = objectMapper.createArrayNode();
        for (LocalDateTime ts : state.yellowTimestamps) {
            arr.add(ts.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        }
        node.set("yellowTimestamps", arr);
        if (state.lastYellowAlertAt != null) {
            node.put("lastYellowAlertAt", state.lastYellowAlertAt.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        } else {
            node.putNull("lastYellowAlertAt");
        }

        SystemConfig cfg = systemConfigs.findByConfigGroupAndConfigKey(GROUP_TRIAGE_STATE, elderId)
                .orElseGet(SystemConfig::new);
        cfg.setConfigGroup(GROUP_TRIAGE_STATE);
        cfg.setConfigKey(elderId);
        cfg.setIsActive(true);
        cfg.setPayloadJson(node.toString());
        systemConfigs.save(cfg);
    }

    private static LocalDateTime normalizeMeasuredAt(LocalDateTime candidate, LocalDateTime now) {
        if (candidate == null) {
            return now;
        }
        // Guard against slightly ahead device clocks (> 5 min in future)
        return candidate.isAfter(now.plusMinutes(5)) ? now : candidate;
    }

    private static String trimOrNull(String raw) {
        if (raw == null) {
            return null;
        }
        String t = raw.trim();
        return t.isEmpty() ? null : t;
    }

    private VitalRecordResponse toResponse(VitalRecord entity) {
        return new VitalRecordResponse(
                entity.getId(),
                entity.getElder().getId(),
                entity.getHeartRate(),
                entity.getSpo2(),
                entity.getIsViolated(),
                entity.getMeasuredAt());
    }

    private EmergencyAlertResponse toAlertResponse(EmergencyAlert entity, boolean deduplicated) {
        Elder elder = entity.getElder();
        Staff assigned = entity.getAssignedStaff();
        return new EmergencyAlertResponse(
                entity.getId(),
                elder.getId(),
                entity.getTriggerSource(),
                entity.getAlertStatus(),
                entity.getCreatedAt(),
                entity.getSeverity(),
                assigned == null ? null : assigned.getId(),
                assigned == null ? null : assigned.getFullName(),
                null,
                null,
                entity.getOccurrenceCount(),
                entity.getLastTriggeredAt(),
                entity.getIsSimulated(),
                entity.getDescription(),
                elder.getFullName(),
                deduplicated,
                null);
    }

    private record SampleOutcome(VitalRecord record, TriageTier tier, boolean violated, String alertId) {}

    private static final class TriageState {
        final List<LocalDateTime> yellowTimestamps = new ArrayList<>();
        LocalDateTime lastYellowAlertAt;
    }
}
