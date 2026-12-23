package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.ElderMonitoringOverrideRequest;
import com.carenest.backend.dto.request.HospitalMonitoringConfigRequest;
import com.carenest.backend.dto.response.MonitoringPolicyDto.CriticalRange;
import com.carenest.backend.dto.response.MonitoringPolicyDto.ElderMonitoringConfigResponse;
import com.carenest.backend.dto.response.MonitoringPolicyDto.HospitalMonitoringConfig;
import com.carenest.backend.dto.response.MonitoringPolicyDto.QuietHours;
import com.carenest.backend.dto.response.MonitoringPolicyDto.WarningRange;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.SystemConfigRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.HospitalMonitoringConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HospitalMonitoringConfigServiceImpl implements HospitalMonitoringConfigService {
    public static final String GROUP_HOSPITAL = "HOSPITAL_CONFIG";
    public static final String GROUP_ELDER_OVERRIDE = "ELDER_MONITORING_OVERRIDE";
    public static final String GROUP_GLOBAL_KEYWORDS = "GLOBAL_SOS_KEYWORDS";
    public static final String DEFAULT_HOSPITAL_CODE = "DEFAULT";
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private static final List<String> DEFAULT_COMMON_SOS_KEYWORDS = List.of(
            "cuu toi", "cuu voi", "cap cuu", "goi 115", "dau nguc",
            "kho tho", "bi nga", "te nga", "dot quy", "sos");
    private static final List<String> DEFAULT_MILESTONES = List.of("07:00", "12:00", "18:00", "21:00");
    private static final List<String> DEFAULT_DIGEST_TIMES = List.of("11:30", "20:00");

    private final SystemConfigRepository configs;
    private final ElderRepository elders;
    private final SmartwatchRepository smartwatches;
    private final UserDataAccess access;
    private final ObjectMapper mapper;

    @Override
    public List<HospitalMonitoringConfig> listHospitals(CustomUserDetails actor) {
        requireOperatorRole(actor);
        List<SystemConfig> rows = configs.findByConfigGroupAndIsActiveTrueOrderByCreatedAtAsc(GROUP_HOSPITAL);
        if (rows == null || rows.isEmpty()) {
            return List.of(defaultHospitalConfig(DEFAULT_HOSPITAL_CODE));
        }
        List<HospitalMonitoringConfig> out = new ArrayList<>();
        boolean hasDefault = false;
        for (SystemConfig row : rows) {
            HospitalMonitoringConfig parsed = parseHospitalConfig(row.getConfigKey(), row.getPayloadJson(), row.getUpdatedAt());
            if (DEFAULT_HOSPITAL_CODE.equalsIgnoreCase(parsed.hospitalCode())) {
                hasDefault = true;
            }
            out.add(parsed);
        }
        if (!hasDefault) {
            out.addFirst(defaultHospitalConfig(DEFAULT_HOSPITAL_CODE));
        }
        return out;
    }

    @Override
    public HospitalMonitoringConfig getHospital(CustomUserDetails actor, String hospitalCode) {
        requireOperatorRole(actor);
        String code = normalizeHospitalCode(hospitalCode);
        return loadHospitalOrDefault(code);
    }

    @Override
    @Transactional
    public HospitalMonitoringConfig upsertHospital(
            CustomUserDetails actor, String hospitalCode, HospitalMonitoringConfigRequest request) {
        if (actor == null || (actor.role() != UserRole.ADMIN && actor.role() != UserRole.MANAGER)) {
            throw new ForbiddenException();
        }
        String code = normalizeHospitalCode(hospitalCode);
        HospitalMonitoringConfig base = loadHospitalOrDefault(code);

        String hospitalName = request.hospitalName().trim();
        String shortLabel = nonBlankOr(request.shortLabel(), hospitalName);
        String hotline = nonBlankOr(request.hotline(), base.hotline());
        List<String> wakeKeywords = request.wakeKeywords() != null
                ? sanitizeKeywordList(request.wakeKeywords())
                : base.wakeKeywords();
        List<String> commonKeywords = request.commonSosKeywords() != null
                ? sanitizeKeywordList(request.commonSosKeywords())
                : base.commonSosKeywords();
        String sosAckSpeech = nonBlankOr(
                request.sosAckSpeech(),
                "Đã gửi tín hiệu tới " + shortLabel + ", nhân viên y tế đang tiếp nhận.");

        String measureMode = normalizeMeasureMode(request.measureMode(), base.measureMode());
        int intervalMinutes = request.intervalMinutes() != null ? request.intervalMinutes() : base.intervalMinutes();
        List<String> milestones = request.milestones() != null
                ? sanitizeTimes(request.milestones(), DEFAULT_MILESTONES)
                : base.milestones();
        int recheckDelaySec = request.recheckDelaySec() != null ? request.recheckDelaySec() : base.recheckDelaySec();
        int consecutiveCount = request.consecutiveCountToAlert() != null
                ? request.consecutiveCountToAlert() : base.consecutiveCountToAlert();
        int consecutiveWindow = request.consecutiveWindowMinutes() != null
                ? request.consecutiveWindowMinutes() : base.consecutiveWindowMinutes();
        int cooldownMinutes = request.alertCooldownMinutes() != null
                ? request.alertCooldownMinutes() : base.alertCooldownMinutes();

        WarningRange warning = sanitizeWarningRange(
                request.warningRange() != null ? request.warningRange() : base.warningRange());
        CriticalRange critical = sanitizeCriticalRange(
                request.criticalRange() != null ? request.criticalRange() : base.criticalRange());
        validateRanges(warning, critical);

        List<String> digestTimes = request.digestTimes() != null
                ? sanitizeTimes(request.digestTimes(), DEFAULT_DIGEST_TIMES)
                : base.digestTimes();
        QuietHours quietHours = sanitizeQuietHours(
                request.quietHours() != null ? request.quietHours() : base.quietHours());

        HospitalMonitoringConfig updated = new HospitalMonitoringConfig(
                code, hospitalName, shortLabel, hotline, wakeKeywords, commonKeywords,
                sosAckSpeech, measureMode, intervalMinutes, milestones, recheckDelaySec,
                consecutiveCount, consecutiveWindow, cooldownMinutes,
                warning, critical, digestTimes, quietHours, LocalDateTime.now());

        SystemConfig entity = configs.findByConfigGroupAndConfigKey(GROUP_HOSPITAL, code)
                .orElseGet(SystemConfig::new);
        entity.setConfigGroup(GROUP_HOSPITAL);
        entity.setConfigKey(code);
        entity.setIsActive(true);
        entity.setPayloadJson(toHospitalJson(updated));
        configs.save(entity);
        return updated;
    }

    @Override
    public ElderMonitoringConfigResponse getEffectiveElderConfig(CustomUserDetails actor, String elderId) {
        access.requireElderAccess(actor, elderId);
        return resolveElderConfigInternal(elderId);
    }

    @Override
    public ElderMonitoringConfigResponse resolveElderConfigInternal(String elderId) {
        Elder elder = elders.findById(elderId).orElse(null);
        Smartwatch watch = smartwatches.findByElder_Id(elderId).orElse(null);
        SystemConfig overrideRow = configs.findByConfigGroupAndConfigKey(GROUP_ELDER_OVERRIDE, elderId)
                .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
                .orElse(null);

        JsonNode overrideJson = parseJson(overrideRow == null ? null : overrideRow.getPayloadJson());
        String hospitalCode = normalizeHospitalCode(
                overrideJson != null && overrideJson.hasNonNull("hospitalCode")
                        ? overrideJson.path("hospitalCode").asText()
                        : DEFAULT_HOSPITAL_CODE);

        HospitalMonitoringConfig hosp = loadHospitalOrDefault(hospitalCode);

        String measureMode = overrideJson != null && overrideJson.hasNonNull("measureMode")
                ? normalizeMeasureMode(overrideJson.path("measureMode").asText(), hosp.measureMode())
                : hosp.measureMode();
        int intervalMinutes = overrideJson != null && overrideJson.hasNonNull("intervalMinutes")
                ? clamp(overrideJson.path("intervalMinutes").asInt(), 1, 1440)
                : hosp.intervalMinutes();
        List<String> milestones = overrideJson != null && overrideJson.has("milestones")
                ? readTimes(overrideJson.get("milestones"), hosp.milestones())
                : hosp.milestones();
        int recheckDelaySec = overrideJson != null && overrideJson.hasNonNull("recheckDelaySec")
                ? clamp(overrideJson.path("recheckDelaySec").asInt(), 5, 120)
                : hosp.recheckDelaySec();
        int consecutiveCount = overrideJson != null && overrideJson.hasNonNull("consecutiveCountToAlert")
                ? clamp(overrideJson.path("consecutiveCountToAlert").asInt(), 1, 20)
                : hosp.consecutiveCountToAlert();
        int consecutiveWindow = overrideJson != null && overrideJson.hasNonNull("consecutiveWindowMinutes")
                ? clamp(overrideJson.path("consecutiveWindowMinutes").asInt(), 1, 180)
                : hosp.consecutiveWindowMinutes();
        int cooldownMinutes = overrideJson != null && overrideJson.hasNonNull("alertCooldownMinutes")
                ? clamp(overrideJson.path("alertCooldownMinutes").asInt(), 1, 180)
                : hosp.alertCooldownMinutes();

        WarningRange warning = hosp.warningRange();
        if (overrideJson != null && overrideJson.has("warningRange")) {
            warning = readWarningRange(overrideJson.get("warningRange"), warning);
        } else if (watch != null) {
            warning = new WarningRange(
                    warning.minHr(),
                    watch.getMaxHeartRateSetup() != null ? watch.getMaxHeartRateSetup() : warning.maxHr(),
                    watch.getMinSpo2Setup() != null ? watch.getMinSpo2Setup() : warning.minSpo2());
        }

        CriticalRange critical = overrideJson != null && overrideJson.has("criticalRange")
                ? readCriticalRange(overrideJson.get("criticalRange"), hosp.criticalRange())
                : hosp.criticalRange();

        List<String> digestTimes = overrideJson != null && overrideJson.has("digestTimes")
                ? readTimes(overrideJson.get("digestTimes"), hosp.digestTimes())
                : hosp.digestTimes();
        QuietHours quietHours = overrideJson != null && overrideJson.has("quietHours")
                ? readQuietHours(overrideJson.get("quietHours"), hosp.quietHours())
                : hosp.quietHours();
        String patientGroup = overrideJson != null && overrideJson.hasNonNull("patientGroup")
                ? overrideJson.path("patientGroup").asText()
                : "GENERAL";

        Set<String> mergedKeywords = new LinkedHashSet<>(hosp.wakeKeywords());
        mergedKeywords.addAll(hosp.commonSosKeywords());
        mergedKeywords.addAll(getGlobalSosKeywords());

        return new ElderMonitoringConfigResponse(
                elderId,
                elder != null ? elder.getFullName() : "Bệnh nhân",
                hosp.hospitalCode(),
                hosp.hospitalName(),
                hosp.shortLabel(),
                hosp.hotline(),
                hosp.wakeKeywords(),
                hosp.commonSosKeywords(),
                List.copyOf(mergedKeywords),
                hosp.sosAckSpeech(),
                measureMode,
                intervalMinutes,
                milestones,
                recheckDelaySec,
                consecutiveCount,
                consecutiveWindow,
                cooldownMinutes,
                warning,
                critical,
                digestTimes,
                quietHours,
                patientGroup,
                overrideRow != null,
                overrideRow != null && overrideRow.getUpdatedAt() != null
                        ? overrideRow.getUpdatedAt() : hosp.updatedAt());
    }

    @Override
    @Transactional
    public ElderMonitoringConfigResponse updateElderOverride(
            CustomUserDetails actor, String elderId, ElderMonitoringOverrideRequest request) {
        if (actor == null || (actor.role() != UserRole.ADMIN
                && actor.role() != UserRole.MANAGER && actor.role() != UserRole.STAFF)) {
            throw new ForbiddenException();
        }
        access.requireElderAccess(actor, elderId);
        elders.findById(elderId).orElseThrow(() -> new ResourceNotFoundException("Elder not found"));

        ElderMonitoringConfigResponse current = resolveElderConfigInternal(elderId);
        String hospitalCode = request.hospitalCode() != null && !request.hospitalCode().isBlank()
                ? normalizeHospitalCode(request.hospitalCode())
                : current.hospitalCode();

        WarningRange warning = sanitizeWarningRange(
                request.warningRange() != null ? request.warningRange() : current.warningRange());
        CriticalRange critical = sanitizeCriticalRange(
                request.criticalRange() != null ? request.criticalRange() : current.criticalRange());
        validateRanges(warning, critical);

        ObjectNode node = mapper.createObjectNode();
        node.put("hospitalCode", hospitalCode);
        node.put("patientGroup", nonBlankOr(request.patientGroup(), current.patientGroup()));
        node.put("measureMode", normalizeMeasureMode(request.measureMode(), current.measureMode()));
        node.put("intervalMinutes", request.intervalMinutes() != null
                ? request.intervalMinutes() : current.intervalMinutes());
        node.set("milestones", toStringArray(request.milestones() != null
                ? sanitizeTimes(request.milestones(), current.milestones()) : current.milestones()));
        node.put("recheckDelaySec", request.recheckDelaySec() != null
                ? request.recheckDelaySec() : current.recheckDelaySec());
        node.put("consecutiveCountToAlert", request.consecutiveCountToAlert() != null
                ? request.consecutiveCountToAlert() : current.consecutiveCountToAlert());
        node.put("consecutiveWindowMinutes", request.consecutiveWindowMinutes() != null
                ? request.consecutiveWindowMinutes() : current.consecutiveWindowMinutes());
        node.put("alertCooldownMinutes", request.alertCooldownMinutes() != null
                ? request.alertCooldownMinutes() : current.alertCooldownMinutes());
        node.set("warningRange", toWarningNode(warning));
        node.set("criticalRange", toCriticalNode(critical));
        node.set("digestTimes", toStringArray(request.digestTimes() != null
                ? sanitizeTimes(request.digestTimes(), current.digestTimes()) : current.digestTimes()));
        node.set("quietHours", toQuietHoursNode(sanitizeQuietHours(
                request.quietHours() != null ? request.quietHours() : current.quietHours())));

        SystemConfig entity = configs.findByConfigGroupAndConfigKey(GROUP_ELDER_OVERRIDE, elderId)
                .orElseGet(SystemConfig::new);
        entity.setConfigGroup(GROUP_ELDER_OVERRIDE);
        entity.setConfigKey(elderId);
        entity.setIsActive(true);
        entity.setPayloadJson(node.toString());
        configs.save(entity);

        smartwatches.findByElder_Id(elderId).ifPresent(watch -> {
            if (warning.minHr() != null) {
                watch.setMinHeartRateSetup(warning.minHr());
            } else if (critical.minHr() != null) {
                watch.setMinHeartRateSetup(critical.minHr());
            }
            if (warning.maxHr() != null) {
                watch.setMaxHeartRateSetup(warning.maxHr());
            }
            if (warning.minSpo2() != null) {
                watch.setMinSpo2Setup(warning.minSpo2());
            }
            smartwatches.save(watch);
        });

        return resolveElderConfigInternal(elderId);
    }

    @Override
    public List<String> getGlobalSosKeywords() {
        SystemConfig global = configs.findByConfigGroupAndConfigKey(GROUP_GLOBAL_KEYWORDS, DEFAULT_HOSPITAL_CODE)
                .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
                .orElse(null);
        if (global == null || global.getPayloadJson() == null) {
            return DEFAULT_COMMON_SOS_KEYWORDS;
        }
        JsonNode root = parseJson(global.getPayloadJson());
        if (root == null) {
            return DEFAULT_COMMON_SOS_KEYWORDS;
        }
        JsonNode arr = root.isArray() ? root : root.get("keywords");
        List<String> parsed = readStringArray(arr);
        return parsed.isEmpty() ? DEFAULT_COMMON_SOS_KEYWORDS : parsed;
    }

    @Override
    public boolean isInQuietHours(ElderMonitoringConfigResponse config, LocalTime time) {
        if (config == null || config.quietHours() == null || !config.quietHours().enabled() || time == null) {
            return false;
        }
        LocalTime start = parseLocalTimeOrNull(config.quietHours().start());
        LocalTime end = parseLocalTimeOrNull(config.quietHours().end());
        if (start == null || end == null || start.equals(end)) {
            return false;
        }
        if (start.isBefore(end)) {
            return !time.isBefore(start) && time.isBefore(end);
        }
        return !time.isBefore(start) || time.isBefore(end);
    }

    private HospitalMonitoringConfig loadHospitalOrDefault(String code) {
        SystemConfig row = configs.findByConfigGroupAndConfigKey(GROUP_HOSPITAL, code)
                .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
                .orElse(null);
        if (row != null) {
            return parseHospitalConfig(code, row.getPayloadJson(), row.getUpdatedAt());
        }
        if (!DEFAULT_HOSPITAL_CODE.equals(code)) {
            SystemConfig defRow = configs.findByConfigGroupAndConfigKey(GROUP_HOSPITAL, DEFAULT_HOSPITAL_CODE)
                    .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
                    .orElse(null);
            if (defRow != null) {
                return parseHospitalConfig(DEFAULT_HOSPITAL_CODE, defRow.getPayloadJson(), defRow.getUpdatedAt());
            }
        }
        return defaultHospitalConfig(code);
    }

    private HospitalMonitoringConfig defaultHospitalConfig(String code) {
        return new HospitalMonitoringConfig(
                code,
                "CareNest Medical Partner",
                "CareNest",
                "115",
                List.of(),
                DEFAULT_COMMON_SOS_KEYWORDS,
                "Đã gửi tín hiệu tới nhân viên y tế trực, bác giữ bình tĩnh nhé.",
                "MILESTONES",
                30,
                DEFAULT_MILESTONES,
                20,
                3,
                15,
                15,
                new WarningRange(null, 100, 91),
                new CriticalRange(45, 130, 90),
                DEFAULT_DIGEST_TIMES,
                new QuietHours(true, "22:00", "06:30"),
                LocalDateTime.now());
    }

    private HospitalMonitoringConfig parseHospitalConfig(String code, String json, LocalDateTime updatedAt) {
        HospitalMonitoringConfig fallback = defaultHospitalConfig(code);
        JsonNode root = parseJson(json);
        if (root == null) {
            return fallback;
        }
        String name = nonBlankOr(root.path("hospitalName").asText(null), fallback.hospitalName());
        String shortLabel = nonBlankOr(root.path("shortLabel").asText(null), name);
        String hotline = nonBlankOr(root.path("hotline").asText(null), fallback.hotline());
        List<String> wakeKeywords = root.has("wakeKeywords")
                ? sanitizeKeywordList(readStringArray(root.get("wakeKeywords")))
                : fallback.wakeKeywords();
        List<String> commonKeywords = root.has("commonSosKeywords")
                ? sanitizeKeywordList(readStringArray(root.get("commonSosKeywords")))
                : fallback.commonSosKeywords();
        if (commonKeywords.isEmpty()) {
            commonKeywords = fallback.commonSosKeywords();
        }
        String sosAckSpeech = nonBlankOr(root.path("sosAckSpeech").asText(null), fallback.sosAckSpeech());
        String measureMode = normalizeMeasureMode(root.path("measureMode").asText(null), fallback.measureMode());
        int intervalMinutes = root.hasNonNull("intervalMinutes")
                ? clamp(root.path("intervalMinutes").asInt(), 1, 1440)
                : fallback.intervalMinutes();
        List<String> milestones = root.has("milestones")
                ? readTimes(root.get("milestones"), fallback.milestones())
                : fallback.milestones();
        int recheckDelaySec = root.hasNonNull("recheckDelaySec")
                ? clamp(root.path("recheckDelaySec").asInt(), 5, 120)
                : fallback.recheckDelaySec();
        int consecutiveCount = root.hasNonNull("consecutiveCountToAlert")
                ? clamp(root.path("consecutiveCountToAlert").asInt(), 1, 20)
                : fallback.consecutiveCountToAlert();
        int consecutiveWindow = root.hasNonNull("consecutiveWindowMinutes")
                ? clamp(root.path("consecutiveWindowMinutes").asInt(), 1, 180)
                : fallback.consecutiveWindowMinutes();
        int cooldownMinutes = root.hasNonNull("alertCooldownMinutes")
                ? clamp(root.path("alertCooldownMinutes").asInt(), 1, 180)
                : fallback.alertCooldownMinutes();
        WarningRange warning = root.has("warningRange")
                ? readWarningRange(root.get("warningRange"), fallback.warningRange())
                : fallback.warningRange();
        CriticalRange critical = root.has("criticalRange")
                ? readCriticalRange(root.get("criticalRange"), fallback.criticalRange())
                : fallback.criticalRange();
        List<String> digestTimes = root.has("digestTimes")
                ? readTimes(root.get("digestTimes"), fallback.digestTimes())
                : fallback.digestTimes();
        QuietHours quietHours = root.has("quietHours")
                ? readQuietHours(root.get("quietHours"), fallback.quietHours())
                : fallback.quietHours();
        return new HospitalMonitoringConfig(
                code, name, shortLabel, hotline, wakeKeywords, commonKeywords, sosAckSpeech,
                measureMode, intervalMinutes, milestones, recheckDelaySec,
                consecutiveCount, consecutiveWindow, cooldownMinutes,
                warning, critical, digestTimes, quietHours,
                updatedAt != null ? updatedAt : fallback.updatedAt());
    }

    private String toHospitalJson(HospitalMonitoringConfig c) {
        ObjectNode root = mapper.createObjectNode();
        root.put("hospitalCode", c.hospitalCode());
        root.put("hospitalName", c.hospitalName());
        root.put("shortLabel", c.shortLabel());
        root.put("hotline", c.hotline());
        root.set("wakeKeywords", toStringArray(c.wakeKeywords()));
        root.set("commonSosKeywords", toStringArray(c.commonSosKeywords()));
        root.put("sosAckSpeech", c.sosAckSpeech());
        root.put("measureMode", c.measureMode());
        root.put("intervalMinutes", c.intervalMinutes());
        root.set("milestones", toStringArray(c.milestones()));
        root.put("recheckDelaySec", c.recheckDelaySec());
        root.put("consecutiveCountToAlert", c.consecutiveCountToAlert());
        root.put("consecutiveWindowMinutes", c.consecutiveWindowMinutes());
        root.put("alertCooldownMinutes", c.alertCooldownMinutes());
        root.set("warningRange", toWarningNode(c.warningRange()));
        root.set("criticalRange", toCriticalNode(c.criticalRange()));
        root.set("digestTimes", toStringArray(c.digestTimes()));
        root.set("quietHours", toQuietHoursNode(c.quietHours()));
        return root.toString();
    }

    private void requireOperatorRole(CustomUserDetails actor) {
        if (actor == null || (actor.role() != UserRole.ADMIN
                && actor.role() != UserRole.MANAGER && actor.role() != UserRole.STAFF)) {
            throw new ForbiddenException();
        }
    }

    private JsonNode parseJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return mapper.readTree(raw);
        } catch (Exception ignored) {
            return null;
        }
    }

    private List<String> readStringArray(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        node.forEach(item -> {
            if (item != null && !item.asText("").isBlank()) {
                out.add(item.asText().trim());
            }
        });
        return out;
    }

    private ArrayNode toStringArray(List<String> items) {
        ArrayNode arr = mapper.createArrayNode();
        if (items != null) {
            items.forEach(arr::add);
        }
        return arr;
    }

    private ObjectNode toWarningNode(WarningRange r) {
        ObjectNode node = mapper.createObjectNode();
        if (r.minHr() != null) {
            node.put("minHr", r.minHr());
        } else {
            node.putNull("minHr");
        }
        if (r.maxHr() != null) {
            node.put("maxHr", r.maxHr());
        } else {
            node.putNull("maxHr");
        }
        if (r.minSpo2() != null) {
            node.put("minSpo2", r.minSpo2());
        } else {
            node.putNull("minSpo2");
        }
        return node;
    }

    private ObjectNode toCriticalNode(CriticalRange r) {
        ObjectNode node = mapper.createObjectNode();
        node.put("minHr", r.minHr() != null ? r.minHr() : 45);
        node.put("maxHr", r.maxHr() != null ? r.maxHr() : 130);
        node.put("minSpo2", r.minSpo2() != null ? r.minSpo2() : 90);
        return node;
    }

    private ObjectNode toQuietHoursNode(QuietHours q) {
        ObjectNode node = mapper.createObjectNode();
        node.put("enabled", q.enabled());
        node.put("start", q.start());
        node.put("end", q.end());
        return node;
    }

    private WarningRange readWarningRange(JsonNode node, WarningRange fallback) {
        if (node == null || !node.isObject()) {
            return fallback;
        }
        Integer minHr = node.has("minHr") && !node.get("minHr").isNull()
                ? node.get("minHr").asInt() : null;
        Integer maxHr = node.hasNonNull("maxHr") ? node.get("maxHr").asInt() : fallback.maxHr();
        Integer minSpo2 = node.hasNonNull("minSpo2") ? node.get("minSpo2").asInt() : fallback.minSpo2();
        return sanitizeWarningRange(new WarningRange(minHr, maxHr, minSpo2));
    }

    private CriticalRange readCriticalRange(JsonNode node, CriticalRange fallback) {
        if (node == null || !node.isObject()) {
            return fallback;
        }
        int minHr = node.hasNonNull("minHr") ? node.get("minHr").asInt() : fallback.minHr();
        int maxHr = node.hasNonNull("maxHr") ? node.get("maxHr").asInt() : fallback.maxHr();
        int minSpo2 = node.hasNonNull("minSpo2") ? node.get("minSpo2").asInt() : fallback.minSpo2();
        return sanitizeCriticalRange(new CriticalRange(minHr, maxHr, minSpo2));
    }

    private QuietHours readQuietHours(JsonNode node, QuietHours fallback) {
        if (node == null || !node.isObject()) {
            return fallback;
        }
        boolean enabled = node.has("enabled") ? node.get("enabled").asBoolean(fallback.enabled()) : fallback.enabled();
        String start = nonBlankOr(node.path("start").asText(null), fallback.start());
        String end = nonBlankOr(node.path("end").asText(null), fallback.end());
        return sanitizeQuietHours(new QuietHours(enabled, start, end));
    }

    private WarningRange sanitizeWarningRange(WarningRange r) {
        Integer minHr = r.minHr() != null ? clamp(r.minHr(), 30, 180) : null;
        Integer maxHr = r.maxHr() != null ? clamp(r.maxHr(), 50, 220) : 100;
        Integer minSpo2 = r.minSpo2() != null ? clamp(r.minSpo2(), 70, 99) : 91;
        return new WarningRange(minHr, maxHr, minSpo2);
    }

    private CriticalRange sanitizeCriticalRange(CriticalRange r) {
        int minHr = r.minHr() != null ? clamp(r.minHr(), 25, 160) : 45;
        int maxHr = r.maxHr() != null ? clamp(r.maxHr(), 70, 250) : 130;
        int minSpo2 = r.minSpo2() != null ? clamp(r.minSpo2(), 60, 98) : 90;
        return new CriticalRange(minHr, maxHr, minSpo2);
    }

    private void validateRanges(WarningRange warning, CriticalRange critical) {
        if (critical.minHr() >= critical.maxHr()) {
            throw new BadRequestException("Ngưỡng nhịp tim Đỏ thấp phải nhỏ hơn ngưỡng Đỏ cao");
        }
        if (warning.maxHr() != null && warning.maxHr() > critical.maxHr()) {
            throw new BadRequestException("Ngưỡng nhịp tim Vàng cao không được lớn hơn ngưỡng Đỏ cao");
        }
        if (warning.minHr() != null && warning.minHr() < critical.minHr()) {
            throw new BadRequestException("Ngưỡng nhịp tim Vàng thấp không được nhỏ hơn ngưỡng Đỏ thấp");
        }
        if (warning.minSpo2() != null && warning.minSpo2() < critical.minSpo2()) {
            throw new BadRequestException("Ngưỡng SpO2 Vàng không được thấp hơn ngưỡng SpO2 Đỏ");
        }
    }

    private QuietHours sanitizeQuietHours(QuietHours q) {
        String start = normalizeTimeString(q.start(), "22:00");
        String end = normalizeTimeString(q.end(), "06:30");
        return new QuietHours(q.enabled(), start, end);
    }

    private List<String> readTimes(JsonNode node, List<String> fallback) {
        return sanitizeTimes(readStringArray(node), fallback);
    }

    private List<String> sanitizeTimes(List<String> raw, List<String> fallback) {
        if (raw == null || raw.isEmpty()) {
            return fallback;
        }
        Set<String> valid = new LinkedHashSet<>();
        for (String item : raw) {
            LocalTime t = parseLocalTimeOrNull(item);
            if (t != null) {
                valid.add(t.format(HH_MM));
            }
        }
        return valid.isEmpty() ? fallback : List.copyOf(valid);
    }

    private List<String> sanitizeKeywordList(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        Set<String> clean = new LinkedHashSet<>();
        for (String item : raw) {
            if (item != null && !item.isBlank()) {
                clean.add(item.trim().toLowerCase(Locale.ROOT));
            }
        }
        return List.copyOf(clean);
    }

    private static String normalizeHospitalCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_HOSPITAL_CODE;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "_");
        return norm.isEmpty() ? DEFAULT_HOSPITAL_CODE : norm;
    }

    private static String normalizeMeasureMode(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return ("INTERVAL".equals(upper) || "MILESTONES".equals(upper)) ? upper : fallback;
    }

    private static String normalizeTimeString(String raw, String fallback) {
        LocalTime t = parseLocalTimeOrNull(raw);
        return t != null ? t.format(HH_MM) : fallback;
    }

    private static LocalTime parseLocalTimeOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() == 4 && trimmed.charAt(1) == ':') {
            trimmed = "0" + trimmed;
        }
        try {
            return LocalTime.parse(trimmed, HH_MM);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static String nonBlankOr(String candidate, String fallback) {
        return (candidate != null && !candidate.isBlank()) ? candidate.trim() : fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
