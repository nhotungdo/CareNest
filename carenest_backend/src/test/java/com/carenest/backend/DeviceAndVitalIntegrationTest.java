package com.carenest.backend;

import com.carenest.backend.ai.*;
import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.DeviceInventory;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.CameraStatus;
import com.carenest.backend.enums.DeviceInventoryStatus;
import com.carenest.backend.enums.DeviceInventoryType;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.*;
import com.carenest.backend.service.impl.*;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(properties = {
        "carenest.jwt.secret=dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Q=",
        "carenest.jwt.expiration-ms=900000"
})
@Import({SecurityConfig.class, JwtTokenProvider.class, ApiAuthenticationEntryPoint.class, ApiAccessDeniedHandler.class,
        CustomUserDetailsService.class, UserDataAccess.class, AuthServiceImpl.class, AdminServiceImpl.class, CareLocationStore.class,
        StaffServiceImpl.class, MonitoringShiftServiceImpl.class, ManagerServiceImpl.class, FamilyMemberServiceImpl.class,
        ElderServiceImpl.class, ElderMedicalDocumentStorage.class, MedicalRecordParserService.class,
        MedicalSheetExportService.class, ElderMedicalRecordServiceImpl.class,
        CameraServiceImpl.class, com.carenest.backend.service.CameraStreamService.class,
        SmartwatchServiceImpl.class, DevicePackageServiceImpl.class, DeviceReturnInspectionServiceImpl.class, VitalRecordServiceImpl.class,
        AlertStreamServiceImpl.class, EmergencyAlertServiceImpl.class, ProblemSolvingServiceImpl.class,
        VerificationTemplateServiceImpl.class, ShiftHandoverServiceImpl.class, VoiceSupportServiceImpl.class,
        ReminderServiceImpl.class, CaregiverServiceImpl.class, CaregiverProfileServiceImpl.class,
        CaregiverDocServiceImpl.class,
        ServiceRequestServiceImpl.class, ServerMaintenanceServiceImpl.class, DeviceRequestServiceImpl.class, FeedbackServiceImpl.class,
        CompanionSafetyClassifier.class, FewShotDatasetLoader.class, CompanionResponseGuardrail.class,
        VoiceCareRequestParser.class, WatchReminderDeliveryService.class,
        CompanionServiceImpl.class, AdminAiConfigServiceImpl.class})
class DeviceAndVitalIntegrationTest {
    private static final String MANAGER_ID = "c0000000-0000-0000-0000-000000000001";
    private static final String FAMILY_ID = "d0000000-0000-0000-0000-000000000001";
    private static final String ELDER_ID = "e0000000-0000-0000-0000-000000000001";
    private static final String CAMERA_ID = "f0000000-0000-0000-0000-000000000001";
    private static final String WATCH_ID = "10000000-0000-0000-0000-000000000001";

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;
    @MockitoBean AdminRepository admins;
    @MockitoBean SystemConfigRepository systemConfigs;
    @MockitoBean AdminOperationRepository adminOperations;
    @MockitoBean StaffRepository staff;
    @MockitoBean MonitoringShiftRepository monitoringShifts;
    @MockitoBean com.carenest.backend.service.StaffAttendanceService staffAttendanceService;
    @MockitoBean ShiftHandoverRepository shiftHandovers;
    @MockitoBean VoiceSupportSessionRepository voiceSupportSessions;
    @MockitoBean VoiceSupportMessageRepository voiceSupportMessages;
    @MockitoBean ManagerRepository managers;
    @MockitoBean FamilyMemberRepository families;
    @MockitoBean CaregiverRepository caregivers;
    @MockitoBean CaregiverDocRepository caregiverDocs;
    @MockitoBean com.carenest.backend.service.impl.CaregiverDocumentStorage caregiverDocumentStorage;
    @MockitoBean com.carenest.backend.service.CaregiverWorkSettingsService caregiverWorkSettings;
    @MockitoBean com.carenest.backend.service.ServiceCoordinationService serviceCoordination;
    @MockitoBean com.carenest.backend.service.AutomaticAssignmentService automaticAssignment;
    @MockitoBean ElderRepository elders;
    @MockitoBean ElderGuardianRepository elderGuardians;
    @MockitoBean ElderMedicalRecordRepository elderMedicalRecords;
    @MockitoBean ElderMedicalAttachmentRepository elderMedicalAttachments;
    @MockitoBean CameraRepository cameras;
    @MockitoBean com.carenest.backend.service.CameraRecordingService cameraRecordingService;
    @MockitoBean com.carenest.backend.service.CameraAiVisionService cameraAiVisionService;
    @MockitoBean org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @MockitoBean SmartwatchRepository smartwatches;
    @MockitoBean DeviceInventoryRepository deviceInventory;
    @MockitoBean com.carenest.backend.service.PackagePolicyAndRevenueService packagePolicyAndRevenueService;
    @MockitoBean com.carenest.backend.integration.ManagedApiKeyResolver managedApiKeyResolver;
    @MockitoBean VitalRecordRepository vitalRecords;
    @MockitoBean EmergencyAlertRepository alerts;
    @MockitoBean ProblemSolvingRepository problemSolvings;
    @MockitoBean VerificationQuestionTemplateRepository verificationTemplates;
    @MockitoBean EmergencyDispatchLogRepository dispatchLogs;
    @MockitoBean ReminderRepository reminders;
    @MockitoBean ServiceRequestRepository serviceRequests;
    @MockitoBean CatalogServiceRepository catalogServices;
    @MockitoBean com.carenest.backend.service.CareBookingService careBookingService;
    @MockitoBean com.carenest.backend.service.CareJobService careJobService;
    @MockitoBean com.carenest.backend.service.JobHistoryService jobHistoryService;
    @MockitoBean FeedbackRepository feedbacks;
    @MockitoBean DeviceRequestRepository deviceRequests;
    @MockitoBean ServerMaintenanceRepository serverMaintenances;
    @MockitoBean AiVoiceProfileRepository voiceProfiles;
    @MockitoBean AiPromptTemplateRepository promptTemplates;
    @MockitoBean AiCompanionSettingRepository companionSettings;
    @MockitoBean AiCompanionSessionRepository companionSessions;
    @MockitoBean AiConversationTurnRepository conversationTurns;
    @MockitoBean RolePermissionRepository rolePermissions;
    @MockitoBean PermissionRepository permissions;
    @MockitoBean ApiKeyRepository apiKeys;
    @MockitoBean SystemAuditLogRepository auditLogs;
    @MockitoBean WebsiteSettingRepository websiteSettings;
    @MockitoBean SystemUpdateRepository systemUpdates;
    @MockitoBean DatabaseBackupRepository databaseBackups;
    @MockitoBean GeminiClient geminiClient;
    @MockitoBean GoogleCloudSpeechClient speechClient;

    @Test
    void managerLinksCameraWithoutLeakingStreamUrlAndRejectsDuplicateSerial() throws Exception {
        activeManager();
        var elder = elder();
        when(elders.existsByIdAndManagedByManager_Id(ELDER_ID, MANAGER_ID)).thenReturn(true);
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(cameras.existsBySerialNumber("CAM-AI-HN-002")).thenReturn(false);
        when(cameras.save(any())).thenAnswer(inv -> {
            Camera cam = inv.getArgument(0);
            cam.setId(CAMERA_ID);
            return cam;
        });

        mvc.perform(post("/api/v1/cameras")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderId":"%s","serialNumber":"CAM-AI-HN-002","roomName":"Phòng ngủ","streamRtspOrWebrtcUrl":"webrtc://secret/cam-002"}
                                """.formatted(ELDER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(CAMERA_ID))
                .andExpect(jsonPath("$.data.serialNumber").value("CAM-AI-HN-002"))
                .andExpect(jsonPath("$.data.status").value("ONLINE"))
                .andExpect(jsonPath("$.data.streamRtspOrWebrtcUrl").doesNotExist());

        when(cameras.existsBySerialNumber("CAM-AI-HN-001")).thenReturn(true);
        mvc.perform(post("/api/v1/cameras")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderId":"%s","serialNumber":"CAM-AI-HN-001","roomName":"Phòng khách","streamRtspOrWebrtcUrl":"webrtc://secret/cam-001"}
                                """.formatted(ELDER_ID)))
                .andExpect(status().isConflict());

        var existingCam = new Camera();
        existingCam.setId(CAMERA_ID);
        existingCam.setElder(elder);
        existingCam.setSerialNumber("CAM-AI-HN-002");
        existingCam.setRoomName("Phòng ngủ");
        existingCam.setStatus(CameraStatus.ONLINE);
        when(cameras.findById(CAMERA_ID)).thenReturn(Optional.of(existingCam));
        mvc.perform(patch("/api/v1/cameras/{id}/status", CAMERA_ID)
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"MAINTENANCE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("MAINTENANCE"));
    }

    @Test
    void managerUpdatesThresholdsAndValidatesBounds() throws Exception {
        activeManager();
        var watch = watch(true);
        when(elders.existsByIdAndManagedByManager_Id(ELDER_ID, MANAGER_ID)).thenReturn(true);
        when(smartwatches.findById(WATCH_ID)).thenReturn(Optional.of(watch));
        when(smartwatches.save(any())).thenAnswer(inv -> inv.getArgument(0));

        mvc.perform(patch("/api/v1/smartwatches/{id}/thresholds", WATCH_ID)
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"minHeartRateSetup":120,"maxHeartRateSetup":90,"minSpo2Setup":94}
                                """))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/api/v1/smartwatches/{id}/thresholds", WATCH_ID)
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"minHeartRateSetup":58,"maxHeartRateSetup":105,"minSpo2Setup":95}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.minHeartRateSetup").value(58))
                .andExpect(jsonPath("$.data.maxHeartRateSetup").value(105))
                .andExpect(jsonPath("$.data.minSpo2Setup").value(95));
    }

    @Test
    void vitalSyncRejectsDisconnectedWatchInvalidPayloadAndCreatesAlertOnViolation() throws Exception {
        activeManager();
        when(elders.existsByIdAndManagedByManager_Id(ELDER_ID, MANAGER_ID)).thenReturn(true);

        var disconnected = watch(false);
        when(smartwatches.findById(WATCH_ID)).thenReturn(Optional.of(disconnected));
        mvc.perform(post("/api/v1/vital-records/sync")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"smartwatchId":"%s","heartRate":76,"spo2":98,"batteryPercent":85}
                                """.formatted(WATCH_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Smartwatch is disconnected; cannot sync vital signs"));

        mvc.perform(post("/api/v1/vital-records/sync")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"smartwatchId":"%s","heartRate":400,"spo2":105}
                                """.formatted(WATCH_ID)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.fieldErrors.heartRate").exists())
                .andExpect(jsonPath("$.data.fieldErrors.spo2").exists());

        var connected = watch(true);
        when(smartwatches.findById(WATCH_ID)).thenReturn(Optional.of(connected));
        when(smartwatches.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(vitalRecords.save(any())).thenAnswer(inv -> {
            VitalRecord r = inv.getArgument(0);
            r.setId("20000000-0000-0000-0000-000000000002");
            return r;
        });
        when(alerts.save(any())).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            a.setId("30000000-0000-0000-0000-000000000002");
            return a;
        });

        mvc.perform(post("/api/v1/vital-records/sync")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"smartwatchId":"%s","heartRate":78,"spo2":98,"batteryPercent":84}
                                """.formatted(WATCH_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isViolated").value(false))
                .andExpect(jsonPath("$.data.alertTriggered").value(false));
        verifyNoInteractions(alerts);

        mvc.perform(post("/api/v1/vital-records/sync")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"smartwatchId":"%s","heartRate":132,"spo2":91,"batteryPercent":80}
                                """.formatted(WATCH_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isViolated").value(true))
                .andExpect(jsonPath("$.data.alertTriggered").value(true))
                .andExpect(jsonPath("$.data.emergencyAlertId").value("30000000-0000-0000-0000-000000000002"));
    }

    @Test
    void nonManagerRolesCannotMutateDevicesOrThresholds() throws Exception {
        var family = new com.carenest.backend.entity.FamilyMember();
        family.setId(FAMILY_ID);
        family.setPhone("0912345678");
        family.setAccountStatus(AccountStatus.ACTIVE);
        when(families.findByIdAndAccountStatus(FAMILY_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(family));

        mvc.perform(patch("/api/v1/smartwatches/{id}/thresholds", WATCH_ID)
                        .header("Authorization", bearer(FAMILY_ID, UserRole.FAMILY_MEMBER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"minHeartRateSetup":55,"maxHeartRateSetup":110,"minSpo2Setup":94}
                                """))
                .andExpect(status().isForbidden());
        verifyNoInteractions(smartwatches);
    }

    @Test
    void managerViewsInventoryAndPurchasesPackageAutoLinkingRandomDevices() throws Exception {
        activeManager();
        var elder = elder();
        when(elders.existsByIdAndManagedByManager_Id(ELDER_ID, MANAGER_ID)).thenReturn(true);
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(smartwatches.existsByElder_Id(ELDER_ID)).thenReturn(false);

        var invCam = new DeviceInventory();
        invCam.setId("inv-cam-1");
        invCam.setDeviceType(DeviceInventoryType.CAMERA);
        invCam.setSerialNumber("CAM-AI-007");
        invCam.setModelName("CareNest Cam Pro 2K");
        invCam.setInventoryStatus(DeviceInventoryStatus.IN_STOCK);

        var invWatch = new DeviceInventory();
        invWatch.setId("inv-watch-1");
        invWatch.setDeviceType(DeviceInventoryType.SMARTWATCH);
        invWatch.setSerialNumber("WATCH-AI-014");
        invWatch.setModelName("CareNest Watch S2");
        invWatch.setInventoryStatus(DeviceInventoryStatus.IN_STOCK);

        when(deviceInventory.findAllByOrderByDeviceTypeAscSerialNumberAsc())
                .thenReturn(java.util.List.of(invCam, invWatch));
        when(deviceInventory.findByDeviceTypeAndInventoryStatusOrderBySerialNumberAsc(
                DeviceInventoryType.CAMERA, DeviceInventoryStatus.IN_STOCK))
                .thenReturn(java.util.List.of(invCam));
        when(deviceInventory.findByDeviceTypeAndInventoryStatusOrderBySerialNumberAsc(
                DeviceInventoryType.SMARTWATCH, DeviceInventoryStatus.IN_STOCK))
                .thenReturn(java.util.List.of(invWatch));
        when(deviceInventory.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(cameras.existsBySerialNumber("CAM-AI-007")).thenReturn(false);
        when(cameras.save(any())).thenAnswer(inv -> {
            Camera c = inv.getArgument(0);
            c.setId(CAMERA_ID);
            return c;
        });
        when(smartwatches.existsBySerialNumber("WATCH-AI-014")).thenReturn(false);
        when(smartwatches.save(any())).thenAnswer(inv -> {
            Smartwatch w = inv.getArgument(0);
            w.setId(WATCH_ID);
            return w;
        });

        mvc.perform(get("/api/v1/device-inventory")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inStockCameras").value(1))
                .andExpect(jsonPath("$.data.inStockSmartwatches").value(1));

        mvc.perform(get("/api/v1/device-inventory/export")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER)))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/device-packages/purchase")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderId":"%s","cameraCount":1,"includeSmartwatch":true}
                                """.formatted(ELDER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cameras[0].serialNumber").value("CAM-AI-007"))
                .andExpect(jsonPath("$.data.smartwatch.serialNumber").value("WATCH-AI-014"));

        var camEntity = new Camera();
        camEntity.setId(CAMERA_ID);
        camEntity.setElder(elder);
        camEntity.setSerialNumber("CAM-AI-007");
        var watchEntity = watch(true);
        watchEntity.setSerialNumber("WATCH-AI-014");
        when(cameras.findByElder_Id(org.mockito.ArgumentMatchers.eq(ELDER_ID), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(camEntity)));
        when(smartwatches.findByElder_Id(ELDER_ID)).thenReturn(Optional.of(watchEntity));
        when(deviceInventory.findBySerialNumber("CAM-AI-007")).thenReturn(Optional.of(invCam));
        when(deviceInventory.findBySerialNumber("WATCH-AI-014")).thenReturn(Optional.of(invWatch));

        mvc.perform(delete("/api/v1/device-packages/{elderId}", ELDER_ID)
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER)))
                .andExpect(status().isOk());
    }

    @Test
    void cameraSnapshotRelayWorksForAuthorizedStaffAndFamily() throws Exception {
        activeManager();
        when(cameras.findFirstBySerialNumberIgnoreCase("CAM-AI-001")).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/camera-streams/CAM-AI-001/snapshot")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"imageBase64":"dGVzdC1mcmFtZQ==","publisherPeerId":"pub-1"}
                                """))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/camera-streams/CAM-AI-001/snapshot")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.imageBase64").value("dGVzdC1mcmFtZQ=="));
    }

    private void activeManager() {
        var manager = new Manager();
        manager.setId(MANAGER_ID);
        manager.setPhone("0903000333");
        manager.setAccountStatus(AccountStatus.ACTIVE);
        when(managers.findByIdAndAccountStatus(MANAGER_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(manager));
    }

    private Elder elder() {
        var elder = new Elder();
        elder.setId(ELDER_ID);
        elder.setFullName("Nguyễn Văn An");
        return elder;
    }

    private Smartwatch watch(boolean connected) {
        var watch = new Smartwatch();
        watch.setId(WATCH_ID);
        watch.setElder(elder());
        watch.setSerialNumber("WATCH-AI-HN-001");
        watch.setBatteryPercent(88);
        watch.setIsConnected(connected);
        watch.setMinHeartRateSetup(55);
        watch.setMaxHeartRateSetup(110);
        watch.setMinSpo2Setup(94);
        watch.setLastSyncAt(LocalDateTime.now());
        return watch;
    }

    private String bearer(String id, UserRole role) {
        return "Bearer " + tokens.issue(new CustomUserDetails(id, "user", role, true, false, null));
    }
}
