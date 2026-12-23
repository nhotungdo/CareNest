package com.carenest.backend;

import com.carenest.backend.ai.CompanionSafetyClassifier;
import com.carenest.backend.ai.CompanionSeverity;
import com.carenest.backend.dto.request.ElderMonitoringOverrideRequest;
import com.carenest.backend.dto.request.HospitalMonitoringConfigRequest;
import com.carenest.backend.dto.request.SosTriggerRequest;
import com.carenest.backend.dto.request.VitalBatchSyncRequest;
import com.carenest.backend.dto.request.VitalSyncRequest;
import com.carenest.backend.dto.response.MonitoringPolicyDto.CriticalRange;
import com.carenest.backend.dto.response.MonitoringPolicyDto.QuietHours;
import com.carenest.backend.dto.response.MonitoringPolicyDto.WarningRange;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.EmergencyDispatchLogRepository;
import com.carenest.backend.repository.ProblemSolvingRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.SystemConfigRepository;
import com.carenest.backend.repository.VerificationQuestionTemplateRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.impl.EmergencyAlertServiceImpl;
import com.carenest.backend.service.impl.HospitalMonitoringConfigServiceImpl;
import com.carenest.backend.service.impl.VitalDigestServiceImpl;
import com.carenest.backend.service.impl.VitalRecordServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HospitalTriageAndDigestTest {
    private static final String MANAGER_ID = "c0000000-0000-0000-0000-000000000001";
    private static final String ELDER_ID = "e0000000-0000-0000-0000-000000000001";
    private static final String WATCH_ID = "10000000-0000-0000-0000-000000000001";

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void multiHospitalDynamicWakeKeywordsAreNotHardcoded() {
        SystemConfigRepository configs = inMemoryConfigRepo();
        ElderRepository elders = mock(ElderRepository.class);
        SmartwatchRepository watches = mock(SmartwatchRepository.class);
        Elder elder = elder();
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(elders.existsByIdAndManagedByManager_Id(ELDER_ID, MANAGER_ID)).thenReturn(true);
        when(watches.findByElder_Id(ELDER_ID)).thenReturn(Optional.empty());

        var configService = new HospitalMonitoringConfigServiceImpl(
                configs, elders, watches, new UserDataAccess(elders), mapper);
        var manager = new CustomUserDetails(MANAGER_ID, "0903000333", UserRole.MANAGER, true, false, null);

        configService.upsertHospital(manager, "HOSP_ALPHA", new HospitalMonitoringConfigRequest(
                "Bệnh viện Alpha", "Alpha", "19001111",
                List.of("alpha oi", "goi alpha"),
                null,
                "Đã báo tới Bệnh viện Alpha.",
                "MILESTONES", 30, List.of("07:00", "12:00", "18:00", "21:00"),
                20, 3, 15, 15,
                new WarningRange(null, 100, 91),
                new CriticalRange(45, 130, 90),
                List.of("11:30", "20:00"),
                new QuietHours(true, "22:00", "06:30")));

        configService.upsertHospital(manager, "HOSP_BETA", new HospitalMonitoringConfigRequest(
                "Bệnh viện Beta", "Beta", "19002222",
                List.of("beta oi"),
                null,
                "Đã báo tới Bệnh viện Beta.",
                "INTERVAL", 15, List.of("08:00", "20:00"),
                15, 2, 10, 10,
                new WarningRange(null, 105, 92),
                new CriticalRange(45, 135, 89),
                List.of("20:00"),
                new QuietHours(true, "22:00", "06:30")));

        configService.updateElderOverride(manager, ELDER_ID, new ElderMonitoringOverrideRequest(
                "HOSP_ALPHA", "CARDIAC", null, null, null, null, null, null, null, null, null, null, null));

        var resolvedAlpha = configService.getEffectiveElderConfig(manager, ELDER_ID);
        assertThat(resolvedAlpha.hospitalCode()).isEqualTo("HOSP_ALPHA");
        assertThat(resolvedAlpha.wakeKeywords()).containsExactly("alpha oi", "goi alpha");
        assertThat(resolvedAlpha.sosAckSpeech()).contains("Alpha");

        var classifier = new CompanionSafetyClassifier();
        var matchedAlpha = classifier.classify("Alpha ơi giúp bác với", 75, 98, false, resolvedAlpha.effectiveSosKeywords());
        assertThat(matchedAlpha.severity()).isEqualTo(CompanionSeverity.L3);

        // Beta keyword does NOT falsely trigger for Alpha patient
        var betaNotAlpha = classifier.classify("Beta ơi hôm nay trời mát", 75, 98, false, resolvedAlpha.effectiveSosKeywords());
        assertThat(betaNotAlpha.severity()).isNotEqualTo(CompanionSeverity.L3);
    }

    @Test
    void yellowRequiresThreeConsecutiveSamplesInWindowWhileRedTriggersImmediatelyAndBatchDeduplicates() {
        SystemConfigRepository configs = inMemoryConfigRepo();
        ElderRepository elders = mock(ElderRepository.class);
        SmartwatchRepository watches = mock(SmartwatchRepository.class);
        VitalRecordRepository vitalRepo = mock(VitalRecordRepository.class);
        EmergencyAlertRepository alertRepo = mock(EmergencyAlertRepository.class);
        MonitoringShiftService shiftService = mock(MonitoringShiftService.class);
        AlertStreamService streamService = mock(AlertStreamService.class);

        Elder elder = elder();
        Smartwatch watch = watch(elder);
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(elders.existsByIdAndManagedByManager_Id(ELDER_ID, MANAGER_ID)).thenReturn(true);
        when(watches.findById(WATCH_ID)).thenReturn(Optional.of(watch));
        when(watches.findByElder_Id(ELDER_ID)).thenReturn(Optional.of(watch));
        when(watches.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(shiftService.findResponsibleStaffForElder(ELDER_ID)).thenReturn(Optional.empty());

        List<VitalRecord> savedVitals = new ArrayList<>();
        when(vitalRepo.save(any())).thenAnswer(inv -> {
            VitalRecord v = inv.getArgument(0);
            if (v.getId() == null) {
                v.setId(UUID.randomUUID().toString());
            }
            savedVitals.add(v);
            return v;
        });
        List<EmergencyAlert> savedAlerts = new ArrayList<>();
        when(alertRepo.findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                anyString(), any(), any(), any())).thenReturn(Optional.empty());
        when(alertRepo.save(any())).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId("alert-" + (savedAlerts.size() + 1));
            }
            savedAlerts.add(a);
            return a;
        });

        var configService = new HospitalMonitoringConfigServiceImpl(
                configs, elders, watches, new UserDataAccess(elders), mapper);
        var vitalService = new VitalRecordServiceImpl(
                vitalRepo, watches, alertRepo, shiftService, streamService, new UserDataAccess(elders));
        ReflectionTestUtils.setField(vitalService, "monitoringConfigs", configService);
        ReflectionTestUtils.setField(vitalService, "systemConfigs", configs);
        ReflectionTestUtils.setField(vitalService, "objectMapper", mapper);

        var manager = new CustomUserDetails(MANAGER_ID, "0903000333", UserRole.MANAGER, true, false, null);
        LocalDateTime t0 = LocalDateTime.now().minusMinutes(10);

        // 1st YELLOW -> no alert
        var y1 = vitalService.sync(manager, new VitalSyncRequest(WATCH_ID, 112, 96, 90, t0, "s-1", true));
        assertThat(y1.triageLevel()).isEqualTo("YELLOW");
        assertThat(y1.alertTriggered()).isFalse();

        // 2nd YELLOW -> still no alert
        var y2 = vitalService.sync(manager, new VitalSyncRequest(WATCH_ID, 115, 95, 90, t0.plusMinutes(2), "s-2", true));
        assertThat(y2.triageLevel()).isEqualTo("YELLOW");
        assertThat(y2.alertTriggered()).isFalse();

        // GREEN sample resets consecutive yellow streak!
        var greenReset = vitalService.sync(manager, new VitalSyncRequest(WATCH_ID, 78, 98, 90, t0.plusMinutes(3), "s-3", false));
        assertThat(greenReset.triageLevel()).isEqualTo("GREEN");
        assertThat(savedAlerts).isEmpty();

        // Batch with 3 consecutive YELLOW + 1 duplicate clientSampleId -> creates 1 HIGH alert & deduplicates replay
        var batchReq = new VitalBatchSyncRequest(
                WATCH_ID,
                88,
                List.of(
                        new VitalBatchSyncRequest.Sample("b-3", 118, 92, 88, t0.plusMinutes(6), true),
                        new VitalBatchSyncRequest.Sample("b-1", 110, 93, 89, t0.plusMinutes(4), true),
                        new VitalBatchSyncRequest.Sample("b-2", 114, 92, 89, t0.plusMinutes(5), true),
                        new VitalBatchSyncRequest.Sample("b-2", 114, 92, 89, t0.plusMinutes(5), true)));
        var batchRes = vitalService.syncBatch(manager, batchReq);
        assertThat(batchRes.savedCount()).isEqualTo(3);
        assertThat(batchRes.deduplicatedCount()).isEqualTo(1);
        assertThat(batchRes.yellowAlertCount()).isEqualTo(1);
        assertThat(savedAlerts).hasSize(1);
        assertThat(savedAlerts.getFirst().getSeverity()).isEqualTo(AlertSeverity.HIGH);

        // 4th YELLOW within cooldown -> no new alert
        var yCooldown = vitalService.sync(manager, new VitalSyncRequest(WATCH_ID, 119, 92, 87, t0.plusMinutes(8), "s-4", true));
        assertThat(yCooldown.triageLevel()).isEqualTo("YELLOW");
        assertThat(yCooldown.alertTriggered()).isFalse();
        assertThat(savedAlerts).hasSize(1);

        // Replay exact same batch -> 100% deduplicated, 0 new rows
        int countBeforeReplay = savedVitals.size();
        var replayRes = vitalService.syncBatch(manager, batchReq);
        assertThat(replayRes.savedCount()).isZero();
        assertThat(replayRes.deduplicatedCount()).isEqualTo(4);
        assertThat(savedVitals).hasSize(countBeforeReplay);

        // Single RED sample -> immediate CRITICAL alert
        var redRes = vitalService.sync(manager, new VitalSyncRequest(WATCH_ID, 142, 89, 85, t0.plusMinutes(9), "red-1", false));
        assertThat(redRes.triageLevel()).isEqualTo("RED");
        assertThat(redRes.alertTriggered()).isTrue();
        assertThat(savedAlerts).hasSize(2);
        assertThat(savedAlerts.getLast().getSeverity()).isEqualTo(AlertSeverity.CRITICAL);
    }

    @Test
    void digestAggregatesTrendAndRespectsQuietHoursWhileOfflineSosDeduplicatesByClientEventId() {
        SystemConfigRepository configs = inMemoryConfigRepo();
        ElderRepository elders = mock(ElderRepository.class);
        SmartwatchRepository watches = mock(SmartwatchRepository.class);
        VitalRecordRepository vitalRepo = mock(VitalRecordRepository.class);
        EmergencyAlertRepository alertRepo = mock(EmergencyAlertRepository.class);
        StaffRepository staffs = mock(StaffRepository.class);
        ProblemSolvingRepository problemSolvings = mock(ProblemSolvingRepository.class);
        VerificationQuestionTemplateRepository templates = mock(VerificationQuestionTemplateRepository.class);
        EmergencyDispatchLogRepository dispatchLogs = mock(EmergencyDispatchLogRepository.class);
        MonitoringShiftService shiftService = mock(MonitoringShiftService.class);
        AlertStreamService streamService = mock(AlertStreamService.class);

        Elder elder = elder();
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(elders.existsByIdAndManagedByManager_Id(ELDER_ID, MANAGER_ID)).thenReturn(true);
        when(watches.findByElder_Id(ELDER_ID)).thenReturn(Optional.empty());
        when(shiftService.findResponsibleStaffForElder(ELDER_ID)).thenReturn(Optional.empty());

        var configService = new HospitalMonitoringConfigServiceImpl(
                configs, elders, watches, new UserDataAccess(elders), mapper);

        // Quiet hours check: 23:00 is quiet, 12:00 is not quiet
        var cfg = configService.resolveElderConfigInternal(ELDER_ID);
        assertThat(configService.isInQuietHours(cfg, LocalTime.of(23, 0))).isTrue();
        assertThat(configService.isInQuietHours(cfg, LocalTime.of(12, 0))).isFalse();

        VitalRecord v1 = new VitalRecord();
        v1.setElder(elder);
        v1.setHeartRate(72);
        v1.setSpo2(98);
        v1.setIsViolated(false);
        VitalRecord v2 = new VitalRecord();
        v2.setElder(elder);
        v2.setHeartRate(108);
        v2.setSpo2(95);
        v2.setIsViolated(true);
        VitalRecord prev = new VitalRecord();
        prev.setElder(elder);
        prev.setHeartRate(74);
        prev.setSpo2(98);
        prev.setIsViolated(false);

        LocalDateTime start = LocalDateTime.of(2026, 12, 23, 12, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 23, 18, 0);
        when(vitalRepo.findByElder_IdAndMeasuredAtBetweenOrderByMeasuredAtAsc(ELDER_ID, start, end))
                .thenReturn(List.of(v1, v2));
        when(vitalRepo.findByElder_IdAndMeasuredAtBetweenOrderByMeasuredAtAsc(
                ELDER_ID, start.minusDays(1), end.minusDays(1)))
                .thenReturn(List.of(prev));

        var digestService = new VitalDigestServiceImpl(
                elders, vitalRepo, configService, configs, streamService, new UserDataAccess(elders));
        var manager = new CustomUserDetails(MANAGER_ID, "0903000333", UserRole.MANAGER, true, false, null);
        var digest = digestService.getDigest(manager, ELDER_ID, start, end);
        assertThat(digest.sampleCount()).isEqualTo(2);
        assertThat(digest.minHeartRate()).isEqualTo(72);
        assertThat(digest.maxHeartRate()).isEqualTo(108);
        assertThat(digest.mildAnomalyCount()).isEqualTo(1);
        assertThat(digest.summaryText()).contains("Nhịp tim TB 90 bpm (72–108)");
        assertThat(digest.summaryText()).contains("+16 bpm so với hôm qua");

        // Offline SOS replay with clientEventId must not duplicate alert
        Map<String, EmergencyAlert> storedAlerts = new HashMap<>();
        when(alertRepo.findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                anyString(), any(), any(), any())).thenReturn(Optional.empty());
        when(alertRepo.save(any())).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            if (a.getId() == null) {
                a.setId("sos-" + (storedAlerts.size() + 1));
            }
            storedAlerts.put(a.getId(), a);
            return a;
        });
        when(alertRepo.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(storedAlerts.get(inv.getArgument(0))));
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(anyString())).thenReturn(Optional.empty());

        var alertService = new EmergencyAlertServiceImpl(
                alertRepo, elders, staffs, watches, vitalRepo,
                problemSolvings, templates, dispatchLogs, new UserDataAccess(elders),
                shiftService, streamService, mapper);
        ReflectionTestUtils.setField(alertService, "systemConfigs", configs);

        var sosReq = new SosTriggerRequest(
                ELDER_ID, AlertTriggerSource.WATCH_SOS, false, false, false,
                "Offline SOS", "evt-offline-001", LocalDateTime.now().minusMinutes(3));
        var firstSos = alertService.triggerSos(manager, sosReq);
        var replayedSos = alertService.triggerSos(manager, sosReq);
        assertThat(firstSos.deduplicated()).isFalse();
        assertThat(replayedSos.deduplicated()).isTrue();
        assertThat(replayedSos.id()).isEqualTo(firstSos.id());
        assertThat(storedAlerts).hasSize(1);
    }

    private Elder elder() {
        var e = new Elder();
        e.setId(ELDER_ID);
        e.setFullName("Nguyễn Văn A");
        return e;
    }

    private Smartwatch watch(Elder elder) {
        var w = new Smartwatch();
        w.setId(WATCH_ID);
        w.setElder(elder);
        w.setSerialNumber("WATCH-GW4-001");
        w.setIsConnected(true);
        w.setBatteryPercent(90);
        w.setMinHeartRateSetup(50);
        w.setMaxHeartRateSetup(100);
        w.setMinSpo2Setup(94);
        return w;
    }

    private SystemConfigRepository inMemoryConfigRepo() {
        Map<String, SystemConfig> store = new HashMap<>();
        SystemConfigRepository repo = mock(SystemConfigRepository.class);
        when(repo.findByConfigGroupAndConfigKey(anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0) + "::" + inv.getArgument(1);
            return Optional.ofNullable(store.get(key));
        });
        when(repo.existsByConfigGroupAndConfigKey(anyString(), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0) + "::" + inv.getArgument(1);
            return store.containsKey(key);
        });
        when(repo.findByConfigGroupAndIsActiveTrueOrderByCreatedAtAsc(anyString())).thenAnswer(inv -> {
            String group = inv.getArgument(0);
            return store.values().stream()
                    .filter(c -> group.equals(c.getConfigGroup()) && Boolean.TRUE.equals(c.getIsActive()))
                    .toList();
        });
        when(repo.save(any())).thenAnswer(inv -> {
            SystemConfig cfg = inv.getArgument(0);
            if (cfg.getId() == null) {
                cfg.setId(UUID.randomUUID().toString());
            }
            store.put(cfg.getConfigGroup() + "::" + cfg.getConfigKey(), cfg);
            return cfg;
        });
        return repo;
    }
}
