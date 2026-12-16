package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CaregiverDoc;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ElderMedicalAttachment;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.CaregiverDocType;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.*;
import com.carenest.backend.service.impl.*;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(properties = {
        "carenest.jwt.secret=dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Q=",
        "carenest.jwt.expiration-ms=900000",
        "carenest.storage.gcs.caregiver-bucket=carenest-caregiver-docs-local",
        "carenest.storage.gcs.elder-medical-bucket=carenest-elder-medical-local"
})
@Import({SecurityConfig.class, JwtTokenProvider.class, ApiAuthenticationEntryPoint.class, ApiAccessDeniedHandler.class,
        CustomUserDetailsService.class, UserDataAccess.class, AuthServiceImpl.class, AdminServiceImpl.class,
        StaffServiceImpl.class, MonitoringShiftServiceImpl.class, ManagerServiceImpl.class, FamilyMemberServiceImpl.class,
        ElderServiceImpl.class, ElderMedicalDocumentStorage.class, MedicalRecordParserService.class,
        MedicalSheetExportService.class, ElderMedicalRecordServiceImpl.class,
        CameraServiceImpl.class, com.carenest.backend.service.CameraStreamService.class, SmartwatchServiceImpl.class,
        DevicePackageServiceImpl.class, VitalRecordServiceImpl.class,
        AlertStreamServiceImpl.class, EmergencyAlertServiceImpl.class, ProblemSolvingServiceImpl.class,
        VerificationTemplateServiceImpl.class, ShiftHandoverServiceImpl.class, VoiceSupportServiceImpl.class,
        ReminderServiceImpl.class, CaregiverServiceImpl.class, CaregiverProfileServiceImpl.class,
        CaregiverDocServiceImpl.class, ServiceRequestServiceImpl.class, ServerMaintenanceServiceImpl.class, DeviceRequestServiceImpl.class,
        FeedbackServiceImpl.class, CompanionServiceImpl.class, AdminAiConfigServiceImpl.class,
        com.carenest.backend.ai.CompanionResponseGuardrail.class,
        com.carenest.backend.ai.CompanionSafetyClassifier.class,
        com.carenest.backend.ai.FewShotDatasetLoader.class,
        com.carenest.backend.ai.VoiceCareRequestParser.class,
        WatchReminderDeliveryService.class})
class ElderMedicalStorageIntegrationTest {
    private static final String FAMILY_A_ID = "10000000-0000-4000-8000-000000000001";
    private static final String FAMILY_B_ID = "10000000-0000-4000-8000-000000000002";
    private static final String ELDER_A_ID = "20000000-0000-4000-8000-000000000001";
    private static final String ELDER_B_ID = "20000000-0000-4000-8000-000000000002";
    private static final String ATT_A_ID = "30000000-0000-4000-8000-000000000001";

    private static final Set<String> BUCKETS = ConcurrentHashMap.newKeySet();
    private static final Map<String, byte[]> OBJECTS = new ConcurrentHashMap<>();
    private static HttpServer fakeGcsServer;

    @DynamicPropertySource
    static void registerFakeGcs(DynamicPropertyRegistry registry) throws IOException {
        if (fakeGcsServer == null) {
            fakeGcsServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            fakeGcsServer.createContext("/storage/v1/b", exchange -> {
                String method = exchange.getRequestMethod();
                String path = exchange.getRequestURI().getPath();
                String query = exchange.getRequestURI().getRawQuery();
                if ("POST".equals(method) && "/storage/v1/b".equals(path)) {
                    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                    String bucket = body.replaceAll(".*\"name\"\\s*:\\s*\"([^\"]+)\".*", "$1");
                    BUCKETS.add(bucket);
                    byte[] resp = ("{\"name\":\"" + bucket + "\"}").getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, resp.length);
                    exchange.getResponseBody().write(resp);
                    exchange.close();
                    return;
                }
                if (path.contains("/o/")) {
                    String remainder = path.substring("/storage/v1/b/".length());
                    int slashO = remainder.indexOf("/o/");
                    String bucket = URLDecoder.decode(remainder.substring(0, slashO), StandardCharsets.UTF_8);
                    String key = URLDecoder.decode(remainder.substring(slashO + 3), StandardCharsets.UTF_8);
                    String fullKey = bucket + "/" + key;
                    if ("GET".equals(method) && query != null && query.contains("alt=media")) {
                        byte[] data = OBJECTS.get(fullKey);
                        if (data == null) {
                            exchange.sendResponseHeaders(404, -1);
                        } else {
                            exchange.sendResponseHeaders(200, data.length);
                            exchange.getResponseBody().write(data);
                        }
                        exchange.close();
                        return;
                    }
                    if ("DELETE".equals(method)) {
                        OBJECTS.remove(fullKey);
                        exchange.sendResponseHeaders(204, -1);
                        exchange.close();
                        return;
                    }
                }
                String bucket = URLDecoder.decode(path.substring("/storage/v1/b/".length()), StandardCharsets.UTF_8);
                if ("GET".equals(method) && !bucket.contains("/")) {
                    if (BUCKETS.contains(bucket)) {
                        byte[] resp = ("{\"name\":\"" + bucket + "\"}").getBytes(StandardCharsets.UTF_8);
                        exchange.sendResponseHeaders(200, resp.length);
                        exchange.getResponseBody().write(resp);
                    } else {
                        exchange.sendResponseHeaders(404, -1);
                    }
                    exchange.close();
                    return;
                }
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
            });
            fakeGcsServer.createContext("/upload/storage/v1/b/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                String after = path.substring("/upload/storage/v1/b/".length());
                String bucket = URLDecoder.decode(after.substring(0, after.indexOf("/o")), StandardCharsets.UTF_8);
                String rawQuery = exchange.getRequestURI().getRawQuery();
                String key = "";
                for (String part : rawQuery.split("&")) {
                    if (part.startsWith("name=")) {
                        key = URLDecoder.decode(part.substring(5), StandardCharsets.UTF_8);
                    }
                }
                byte[] bytes = exchange.getRequestBody().readAllBytes();
                OBJECTS.put(bucket + "/" + key, bytes);
                byte[] resp = ("{\"bucket\":\"" + bucket + "\",\"name\":\"" + key + "\"}").getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, resp.length);
                exchange.getResponseBody().write(resp);
                exchange.close();
            });
            fakeGcsServer.start();
        }
        registry.add("carenest.storage.gcs.endpoint",
                () -> "http://127.0.0.1:" + fakeGcsServer.getAddress().getPort());
    }

    @AfterAll
    static void stopFakeGcs() {
        if (fakeGcsServer != null) {
            fakeGcsServer.stop(0);
            fakeGcsServer = null;
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;
    @MockitoBean AdminRepository admins;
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
    @MockitoBean DeviceInventoryRepository deviceInventory;
    @MockitoBean com.carenest.backend.service.PackagePolicyAndRevenueService packagePolicyAndRevenueService;
    @MockitoBean com.carenest.backend.service.CareJobService careJobService;
    @MockitoBean com.carenest.backend.service.JobHistoryService jobHistoryService;
    @MockitoBean com.carenest.backend.integration.ManagedApiKeyResolver managedApiKeyResolver;
    @MockitoBean ElderGuardianRepository elderGuardians;
    @MockitoBean ElderMedicalRecordRepository elderMedicalRecords;
    @MockitoBean ElderMedicalAttachmentRepository elderMedicalAttachments;
    @MockitoBean CameraRepository cameras;
    @MockitoBean com.carenest.backend.service.CameraRecordingService cameraRecordingService;
    @MockitoBean com.carenest.backend.service.CameraAiVisionService cameraAiVisionService;
    @MockitoBean org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @MockitoBean SmartwatchRepository smartwatches;
    @MockitoBean VitalRecordRepository vitalRecords;
    @MockitoBean EmergencyAlertRepository alerts;
    @MockitoBean ProblemSolvingRepository problemSolvings;
    @MockitoBean VerificationQuestionTemplateRepository verificationTemplates;
    @MockitoBean EmergencyDispatchLogRepository dispatchLogs;
    @MockitoBean ServiceRequestRepository serviceRequests;
    @MockitoBean CatalogServiceRepository catalogServices;
    @MockitoBean com.carenest.backend.service.CareBookingService careBookingService;
    @MockitoBean com.carenest.backend.service.CareJobService careJobService;
    @MockitoBean com.carenest.backend.service.JobHistoryService jobHistoryService;
    @MockitoBean com.carenest.backend.service.PackagePolicyAndRevenueService packagePolicyAndRevenueService;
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
    @MockitoBean ReminderRepository reminders;
    @MockitoBean com.carenest.backend.integration.gemini.GeminiClient geminiClient;
    @MockitoBean com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient speechClient;

    @Test
    void uploadSamplePdfToGcsAndDenyOtherElderOwnerEvenWhenKnowingFileId() throws Exception {
        FamilyMember familyA = new FamilyMember();
        familyA.setId(FAMILY_A_ID);
        familyA.setPhone("0901111111");
        familyA.setFullName("Nguyễn Gia Đình A");
        familyA.setAccountStatus(AccountStatus.ACTIVE);

        FamilyMember familyB = new FamilyMember();
        familyB.setId(FAMILY_B_ID);
        familyB.setPhone("0902222222");
        familyB.setFullName("Trần Gia Đình B");
        familyB.setAccountStatus(AccountStatus.ACTIVE);

        Elder elderA = new Elder();
        elderA.setId(ELDER_A_ID);
        elderA.linkGuardian(familyA, "Con gái", true);
        elderA.setFullName("Bà Nguyễn Thị Lan");
        elderA.setGender(com.carenest.backend.enums.Gender.FEMALE);
        elderA.setDateOfBirth(java.time.LocalDate.of(1948, 5, 10));
        elderA.setHomeAddress("128 Võ Văn Tần, Quận 3, TP.HCM");

        when(elders.save(any(Elder.class))).thenAnswer(inv -> inv.getArgument(0));

        when(families.findByIdAndAccountStatus(FAMILY_A_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(familyA));
        when(families.findByIdAndAccountStatus(FAMILY_B_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(familyB));
        when(elders.existsByIdAndGuardianId(ELDER_A_ID, FAMILY_A_ID)).thenReturn(true);
        when(elders.existsByIdAndGuardianId(ELDER_A_ID, FAMILY_B_ID)).thenReturn(false);
        when(elders.existsByIdAndGuardianId(ELDER_B_ID, FAMILY_B_ID)).thenReturn(true);
        when(elders.findById(ELDER_A_ID)).thenReturn(Optional.of(elderA));

        Smartwatch watchA = new Smartwatch();
        watchA.setId("88888888-8888-4888-8888-888888888888");
        watchA.setElder(elderA);
        watchA.setSerialNumber("CW-A-01");
        watchA.setMinHeartRateSetup(50);
        watchA.setMaxHeartRateSetup(100);
        watchA.setMinSpo2Setup(94);
        when(smartwatches.findByElder_Id(ELDER_A_ID)).thenReturn(Optional.of(watchA));
        when(smartwatches.save(any(Smartwatch.class))).thenAnswer(inv -> inv.getArgument(0));

        Map<String, ElderMedicalAttachment> savedAttachments = new ConcurrentHashMap<>();
        when(elderMedicalAttachments.save(any(ElderMedicalAttachment.class))).thenAnswer(inv -> {
            ElderMedicalAttachment att = inv.getArgument(0);
            att.setId(ATT_A_ID);
            att.setUploadedAt(LocalDateTime.now());
            savedAttachments.put(ATT_A_ID, att);
            return att;
        });
        when(elderMedicalAttachments.findById(ATT_A_ID)).thenAnswer(inv -> Optional.ofNullable(savedAttachments.get(ATT_A_ID)));
        when(elderMedicalAttachments.findByElder_IdOrderByUploadedAtDesc(ELDER_A_ID))
                .thenAnswer(inv -> savedAttachments.values().stream().toList());

        Path samplePdf = Path.of("..", "BỆNH ÁN LÃO KHOA - TMCT PDF.pdf");
        byte[] sampleBytes = Files.exists(samplePdf)
                ? Files.readAllBytes(samplePdf)
                : "%PDF-1.4\n%CareNest Sample Medical Record\n".getBytes(StandardCharsets.UTF_8);

        MockMultipartFile multipartFile = new MockMultipartFile(
                "file",
                "BỆNH ÁN LÃO KHOA - TMCT PDF.pdf",
                MediaType.APPLICATION_PDF_VALUE,
                sampleBytes);

        String bearerA = "Bearer " + tokens.issue(new CustomUserDetails(
                FAMILY_A_ID, familyA.getPhone(), UserRole.FAMILY_MEMBER, true, false, null, familyA.getFullName()));
        String bearerB = "Bearer " + tokens.issue(new CustomUserDetails(
                FAMILY_B_ID, familyB.getPhone(), UserRole.FAMILY_MEMBER, true, false, null, familyB.getFullName()));

        if (Files.exists(samplePdf)) {
            // 0. Upload BEFORE sync detects mismatch with registered Elder and MUST NOT store to Docker GCS
            mvc.perform(multipart("/api/v1/elders/{elderId}/medical-records", ELDER_A_ID)
                            .file(multipartFile)
                            .header("Authorization", bearerA))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("Hồ sơ bệnh án không khớp"))
                    .andExpect(jsonPath("$.data.code").value("ELDER_PROFILE_MISMATCH"))
                    .andExpect(jsonPath("$.data.mismatches.length()").value(4));
            assertThat(savedAttachments).isEmpty();
            assertThat(OBJECTS).doesNotContainKey("carenest-elder-medical-local/elders/" + ELDER_A_ID);
        }

        // 1. User picks Option 1 ("nộp hồ sơ bệnh án và sửa các thông tin không khớp theo hồ sơ")
        //    -> syncs Elder fields, then stores PDF + XLSX in bucket carenest-elder-medical-local
        mvc.perform(multipart("/api/v1/elders/{elderId}/medical-records", ELDER_A_ID)
                        .file(multipartFile)
                        .param("conflictAction", "SYNC_ELDER_AND_UPLOAD")
                        .header("Authorization", bearerA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(ATT_A_ID))
                .andExpect(jsonPath("$.data.elderId").value(ELDER_A_ID))
                .andExpect(jsonPath("$.data.originalFileName").value("BỆNH ÁN LÃO KHOA - TMCT PDF.pdf"))
                .andExpect(jsonPath("$.data.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.data.uploadedById").value(FAMILY_A_ID))
                .andExpect(jsonPath("$.data.storageObjectKey").value(org.hamcrest.Matchers.matchesPattern(
                        "^elders/" + ELDER_A_ID + "/medical-records/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.data.sheetObjectKey").value(org.hamcrest.Matchers.matchesPattern(
                        "^elders/" + ELDER_A_ID + "/medical-sheets/[0-9a-f-]{36}\\.xlsx$")));

        if (Files.exists(samplePdf)) {
            assertThat(elderA.getGender()).isEqualTo(com.carenest.backend.enums.Gender.MALE);
            assertThat(elderA.getFullName()).isEqualTo("Ông BÙI VĂN H.");
            assertThat(elderA.getDateOfBirth()).isEqualTo(java.time.LocalDate.of(1952, 5, 10));
            assertThat(elderA.getHomeAddress()).contains("Long Thành");
        }

        assertThat(BUCKETS).contains("carenest-elder-medical-local");
        ElderMedicalAttachment storedMeta = savedAttachments.get(ATT_A_ID);
        assertThat(storedMeta).isNotNull();
        assertThat(OBJECTS).containsKey("carenest-elder-medical-local/" + storedMeta.getStorageObjectKey());
        assertThat(OBJECTS).containsKey("carenest-elder-medical-local/" + storedMeta.getSheetObjectKey());
        if (Files.exists(samplePdf)) {
            assertThat(storedMeta.getExtractedHeartRate()).isEqualTo(68);
            assertThat(storedMeta.getExtractedPulse()).isEqualTo(68);
            // Docker sheet auto-pushes derived safe thresholds onto the Elder's Smartwatch (68 bpm * 0.85 / 1.2)
            assertThat(watchA.getMinHeartRateSetup()).isEqualTo(58);
            assertThat(watchA.getMaxHeartRateSetup()).isEqualTo(82);
            assertThat(watchA.getMinSpo2Setup()).isEqualTo(94);

            mvc.perform(get("/api/v1/elders/{elderId}/medical-records/latest-sheet-metrics", ELDER_A_ID)
                            .header("Authorization", bearerA))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.heartRate").value(68))
                    .andExpect(jsonPath("$.data.averageHeartRate").value(68))
                    .andExpect(jsonPath("$.data.cardiovascularHistory").value(true))
                    .andExpect(jsonPath("$.data.suggestedMinHeartRate").value(58))
                    .andExpect(jsonPath("$.data.suggestedMaxHeartRate").value(82))
                    .andExpect(jsonPath("$.data.suggestedMinSpo2").value(94))
                    .andExpect(jsonPath("$.data.smartwatchSynced").value(true));
        }

        // 2. Family A lists & downloads sample PDF + generated Excel sheet (.xlsx) -> 200 OK
        mvc.perform(get("/api/v1/elders/{elderId}/medical-records", ELDER_A_ID)
                        .header("Authorization", bearerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        byte[] downloadedA = mvc.perform(get("/api/v1/elders/{elderId}/medical-records/{recordId}/file", ELDER_A_ID, ATT_A_ID)
                        .header("Authorization", bearerA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(downloadedA).isEqualTo(sampleBytes);

        byte[] downloadedSheet = mvc.perform(get("/api/v1/elders/{elderId}/medical-records/{recordId}/sheet", ELDER_A_ID, ATT_A_ID)
                        .header("Authorization", bearerA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(downloadedSheet.length).isGreaterThan(100);
        assertThat(downloadedSheet[0]).isEqualTo((byte) 'P');
        assertThat(downloadedSheet[1]).isEqualTo((byte) 'K');

        // 3. Family B (different elder profile) is DENIED (403) even when knowing exact file ID:
        //    (a) via direct file-ID download route
        mvc.perform(get("/api/v1/elders/medical-records/{recordId}/file", ATT_A_ID)
                        .header("Authorization", bearerB))
                .andExpect(status().isForbidden());
        //    (b) via Elder A's route (file & sheet)
        mvc.perform(get("/api/v1/elders/{elderId}/medical-records/{recordId}/file", ELDER_A_ID, ATT_A_ID)
                        .header("Authorization", bearerB))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/elders/{elderId}/medical-records/{recordId}/sheet", ELDER_A_ID, ATT_A_ID)
                        .header("Authorization", bearerB))
                .andExpect(status().isForbidden());
        //    (c) via Family B's own Elder B route with File A's ID
        mvc.perform(get("/api/v1/elders/{elderId}/medical-records/{recordId}/file", ELDER_B_ID, ATT_A_ID)
                        .header("Authorization", bearerB))
                .andExpect(status().isForbidden());
        //    (d) cross-profile upload/list/delete denied
        mvc.perform(get("/api/v1/elders/{elderId}/medical-records", ELDER_A_ID)
                        .header("Authorization", bearerB))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/elders/{elderId}/medical-records/{recordId}", ELDER_A_ID, ATT_A_ID)
                        .header("Authorization", bearerB))
                .andExpect(status().isForbidden());

        // 4. Family A deletes attachment -> removes MySQL row + PDF + Sheet objects in GCS
        mvc.perform(delete("/api/v1/elders/{elderId}/medical-records/{recordId}", ELDER_A_ID, ATT_A_ID)
                        .header("Authorization", bearerA))
                .andExpect(status().isOk());
        assertThat(OBJECTS).doesNotContainKey("carenest-elder-medical-local/" + storedMeta.getStorageObjectKey());
        assertThat(OBJECTS).doesNotContainKey("carenest-elder-medical-local/" + storedMeta.getSheetObjectKey());
    }

    @Test
    void uploadFourCaregiverDocTypesToGcsBucketAndDownload() throws Exception {
        String caregiverId = "77777777-7777-4777-8777-777777777777";
        Caregiver caregiver = new Caregiver();
        caregiver.setId(caregiverId);
        caregiver.setPhone("0903334444");
        caregiver.setFullName("Nguyễn Thị Hoa");
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        caregiver.setRecruitmentStatus(RecruitmentStatus.PENDING);

        FamilyMember otherFamily = new FamilyMember();
        otherFamily.setId(FAMILY_B_ID);
        otherFamily.setPhone("0902222222");
        otherFamily.setAccountStatus(AccountStatus.ACTIVE);

        when(caregivers.findByIdAndAccountStatus(caregiverId, AccountStatus.ACTIVE)).thenReturn(Optional.of(caregiver));
        when(caregivers.findForUpdate(caregiverId)).thenReturn(Optional.of(caregiver));
        when(caregivers.findById(caregiverId)).thenReturn(Optional.of(caregiver));
        when(families.findByIdAndAccountStatus(FAMILY_B_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(otherFamily));

        Map<CaregiverDocType, CaregiverDoc> storedDocs = new ConcurrentHashMap<>();
        Map<String, byte[]> caregiverBlobs = new ConcurrentHashMap<>();
        when(caregiverDocs.save(any(CaregiverDoc.class))).thenAnswer(inv -> {
            CaregiverDoc d = inv.getArgument(0);
            if (d.getId() == null) {
                d.setId(java.util.UUID.randomUUID().toString());
            }
            storedDocs.put(d.getDocType(), d);
            return d;
        });
        when(caregiverDocs.findUploaded(any(), any(), any()))
                .thenAnswer(inv -> {
                    CaregiverDoc d = storedDocs.get(inv.getArgument(1));
                    return d == null ? java.util.List.of() : java.util.List.of(d);
                });
        when(caregiverDocs.uploadedTypes(caregiverId))
                .thenAnswer(inv -> storedDocs.keySet().stream().toList());
        org.mockito.Mockito.doAnswer(inv -> {
            caregiverBlobs.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(caregiverDocumentStorage).upload(any(), any());
        when(caregiverDocumentStorage.download(any()))
                .thenAnswer(inv -> caregiverBlobs.get(inv.getArgument(0)));

        String caregiverBearer = "Bearer " + tokens.issue(new CustomUserDetails(
                caregiverId, caregiver.getPhone(), UserRole.CAREGIVER, true, false, null, caregiver.getFullName()));
        String otherBearer = "Bearer " + tokens.issue(new CustomUserDetails(
                FAMILY_B_ID, otherFamily.getPhone(), UserRole.FAMILY_MEMBER, true, false, null, "Người khác"));

        for (CaregiverDocType type : CaregiverDocType.values()) {
            byte[] docBytes = ("%PDF-1.4\n%" + type.name() + " Caregiver Document\n").getBytes(StandardCharsets.UTF_8);
            MockMultipartFile mf = new MockMultipartFile(
                    "file", type.name().toLowerCase() + ".pdf", MediaType.APPLICATION_PDF_VALUE, docBytes);

            mvc.perform(multipart(org.springframework.http.HttpMethod.PUT,
                            "/api/v1/caregiver-profiles/me/documents/{type}", type.name())
                            .file(mf)
                            .header("Authorization", caregiverBearer))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.documents", org.hamcrest.Matchers.hasItem(type.name())));

            CaregiverDoc saved = storedDocs.get(type);
            assertThat(saved).isNotNull();
            assertThat(saved.getFileContent()).isNull();
            assertThat(saved.getStorageObjectKey()).startsWith("caregivers/" + caregiverId + "/" + type.name() + "/");
            assertThat(caregiverBlobs).containsKey(saved.getStorageObjectKey());

            byte[] downloaded = mvc.perform(get("/api/v1/caregiver-profiles/{id}/documents/{type}",
                            caregiverId, type.name())
                            .header("Authorization", caregiverBearer))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsByteArray();
            assertThat(downloaded).isEqualTo(docBytes);

            mvc.perform(get("/api/v1/caregiver-profiles/{id}/documents/{type}", caregiverId, type.name())
                            .header("Authorization", otherBearer))
                    .andExpect(status().isForbidden());
        }

        assertThat(storedDocs).hasSize(4);
    }
}
