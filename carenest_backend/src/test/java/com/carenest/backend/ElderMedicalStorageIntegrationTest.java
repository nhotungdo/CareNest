package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.ElderMedicalAttachment;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.enums.AccountStatus;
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
        CaregiverDocServiceImpl.class, ServiceRequestServiceImpl.class, ServerMaintenanceServiceImpl.class,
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
    @MockitoBean ElderMedicalRecordRepository elderMedicalRecords;
    @MockitoBean ElderMedicalAttachmentRepository elderMedicalAttachments;
    @MockitoBean CameraRepository cameras;
    @MockitoBean SmartwatchRepository smartwatches;
    @MockitoBean VitalRecordRepository vitalRecords;
    @MockitoBean EmergencyAlertRepository alerts;
    @MockitoBean ProblemSolvingRepository problemSolvings;
    @MockitoBean VerificationQuestionTemplateRepository verificationTemplates;
    @MockitoBean EmergencyDispatchLogRepository dispatchLogs;
    @MockitoBean ServiceRequestRepository serviceRequests;
    @MockitoBean CatalogServiceRepository catalogServices;
    @MockitoBean com.carenest.backend.service.CareBookingService careBookingService;
    @MockitoBean FeedbackRepository feedbacks;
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
        elderA.setFamilyMember(familyA);
        elderA.setFullName("Bà Nguyễn Thị Lan");

        when(families.findByIdAndAccountStatus(FAMILY_A_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(familyA));
        when(families.findByIdAndAccountStatus(FAMILY_B_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(familyB));
        when(elders.existsByIdAndFamilyMember_Id(ELDER_A_ID, FAMILY_A_ID)).thenReturn(true);
        when(elders.existsByIdAndFamilyMember_Id(ELDER_A_ID, FAMILY_B_ID)).thenReturn(false);
        when(elders.existsByIdAndFamilyMember_Id(ELDER_B_ID, FAMILY_B_ID)).thenReturn(true);
        when(elders.findById(ELDER_A_ID)).thenReturn(Optional.of(elderA));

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

        // 1. Family A uploads sample medical PDF -> stored in bucket carenest-elder-medical-local with key elders/{elderId}/medical-records/{uuid}
        mvc.perform(multipart("/api/v1/elders/{elderId}/medical-records", ELDER_A_ID)
                        .file(multipartFile)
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

        assertThat(BUCKETS).contains("carenest-elder-medical-local");
        ElderMedicalAttachment storedMeta = savedAttachments.get(ATT_A_ID);
        assertThat(storedMeta).isNotNull();
        assertThat(OBJECTS).containsKey("carenest-elder-medical-local/" + storedMeta.getStorageObjectKey());
        assertThat(OBJECTS).containsKey("carenest-elder-medical-local/" + storedMeta.getSheetObjectKey());
        if (Files.exists(samplePdf)) {
            assertThat(storedMeta.getExtractedPulse()).isEqualTo(70);
            assertThat(storedMeta.getExtractedHeartRate()).isEqualTo(66);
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
}
