package com.carenest.backend;

import com.carenest.backend.ai.*;
import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.*;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AdminStatus;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackSenderType;
import com.carenest.backend.enums.FeedbackStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.MaintenanceStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ServerModule;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.*;
import com.carenest.backend.service.JobHistoryService.ManagedReview;
import com.carenest.backend.service.impl.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(OutputCaptureExtension.class)
@WebMvcTest(properties = {
        "carenest.jwt.secret=dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Q=",
        "carenest.jwt.expiration-ms=1800000"
})
@Import({SecurityConfig.class, JwtTokenProvider.class, ApiAuthenticationEntryPoint.class, ApiAccessDeniedHandler.class,
        CustomUserDetailsService.class, UserDataAccess.class, AuthServiceImpl.class, AdminServiceImpl.class, CareLocationStore.class,
        com.carenest.backend.integration.ManagedApiKeyResolver.class,
        StaffServiceImpl.class, MonitoringShiftServiceImpl.class, ManagerServiceImpl.class, FamilyMemberServiceImpl.class,
        ElderServiceImpl.class, ElderMedicalDocumentStorage.class, MedicalRecordParserService.class,
        MedicalSheetExportService.class, ElderMedicalRecordServiceImpl.class,
        SmartwatchServiceImpl.class,
        DevicePackageServiceImpl.class, DeviceReturnInspectionServiceImpl.class, VitalRecordServiceImpl.class,
        HospitalMonitoringConfigServiceImpl.class, VitalDigestServiceImpl.class,
        AlertStreamServiceImpl.class, EmergencyAlertServiceImpl.class, ProblemSolvingServiceImpl.class,
        VerificationTemplateServiceImpl.class, ShiftHandoverServiceImpl.class, VoiceSupportServiceImpl.class,
        CaregiverServiceImpl.class, CaregiverProfileServiceImpl.class,
        CaregiverDocServiceImpl.class,
        ServiceRequestServiceImpl.class, ServerMaintenanceServiceImpl.class, DeviceRequestServiceImpl.class,
        FeedbackSheetArchiveService.class, FeedbackServiceImpl.class,
        CompanionSafetyClassifier.class, FewShotDatasetLoader.class, CompanionResponseGuardrail.class,
        VoiceCareRequestParser.class,
        CompanionServiceImpl.class, AdminAiConfigServiceImpl.class})
class ApiSecurityTest {
    private static final String ACCOUNT_ID = "96c79a18-9ced-4a6f-8826-d45a923dcfac";
    private static final String CAREGIVER_ID = "44444444-4444-4444-8444-444444444444";
    private static final String ADMIN_ID = "11111111-1111-4111-8111-111111111111";
    private static final String MANAGER_ID = "22222222-2222-4222-8222-222222222222";
    private static final String STAFF_ID = "33333333-3333-4333-8333-333333333333";
    private static final String ELDER_ID = "ff1ebae2-935a-46ae-89eb-1918ac0868a4";
    private static final String SESSION_ID = "aa1ebae2-935a-46ae-89eb-1918ac0868a4";
    private static final String TEMPLATE_ID = "40000000-0000-0000-0000-000000000001";
    private static final String VOICE_ID = "50000000-0000-0000-0000-000000000001";
    private static final String PHONE = "0900000000";
    private static final Pattern TERMINAL_OTP_PATTERN =
            Pattern.compile("MA OTP NGAU NHIEN \\(6 SO\\):\\s*(\\d{6})");

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;
    @Autowired PasswordEncoder encoder;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    @MockitoBean AdminRepository admins;
    @MockitoBean SystemConfigRepository systemConfigs;
    @MockitoBean AdminOperationRepository adminOperations;
    @MockitoBean StaffElderAssignmentRepository staffElderAssignments;
    @MockitoBean AuthTokenRevocationRepository authTokenRevocations;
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
    @MockitoBean ElderGuardianRepository elderGuardians;
    @MockitoBean ElderMedicalRecordRepository elderMedicalRecords;
    @MockitoBean ElderMedicalAttachmentRepository elderMedicalAttachments;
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
    @MockitoBean FeedbackRepository feedbacks;
    @MockitoBean FeedbackArchiveStorage feedbackArchiveStorage;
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
    void allNewControllerRoutesAreWiredWithoutLegacyRoutes() {
        var paths = mappings.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream())
                .filter(path -> path.startsWith("/api/v1/"))
                .map(path -> path.substring("/api/v1".length()))
                .distinct()
                .toList();
        assertThat(paths).containsExactlyInAnyOrder(
                "/auth/login", "/auth/auto-login", "/auth/watch-login",
                "/auth/login/send-otp", "/auth/login/verify-otp",
                "/auth/send-otp", "/auth/verify-otp",
                "/auth/register", "/auth/medical-record/preview",
                "/auth/forgot-password/send-otp",
                "/auth/forgot-password/verify-otp", "/auth/forgot-password/reset",
                "/auth/ping", "/auth/me", "/auth/permissions", "/auth/logout",
                "/admins/accounts", "/admins/accounts/{role}/{id}",
                "/admins/accounts/{role}/{id}/status", "/admins/roles-permissions",
                "/admins/roles-permissions/{role}", "/admins/api-keys",
                "/admins/api-keys/runtime-status", "/admins/api-keys/runtime-test",
                "/admins/api-keys/{id}", "/admins/api-keys/{id}/revoke",
                "/admins/api-keys/{id}/rotate", "/admins/api-keys/{id}/test",
                "/admins/audit-logs", "/admins/website-settings",
                "/admins/system-updates", "/admins/system-updates/{id}/deploy",
                "/admins/system-updates/{id}/rollback", "/admins/{id}",
                "/staffs", "/staffs/me/elders", "/staffs/{id}", "/staffs/{id}/assigned-elders",
                "/staffs/{id}/duty-status", "/staffs/{id}/account-status",
                "/shifts", "/shifts/me", "/shifts/{id}",
                "/staff-attendance", "/staff-attendance/me/current",
                "/staff-attendance/check-in", "/staff-attendance/check-out",
                "/shift-handovers", "/shift-handovers/briefing", "/shift-handovers/{id}/acknowledge",
                "/verification-templates", "/verification-templates/{id}",
                "/verification-templates/{id}/reorder", "/verification-templates/{id}/toggle",
                "/managers/{id}", "/family-members/{id}",
                "/elders", "/elders/{id}", "/elders/{id}/management",
                "/elders/{id}/guardians", "/elders/{id}/guardians/{guardianId}",
                "/elders/{elderId}/medical-records", "/elders/{elderId}/medical-records/{recordId}",
                "/elders/{elderId}/medical-records/latest-sheet-metrics",
                "/elders/{elderId}/medical-records/{recordId}/file",
                "/elders/{elderId}/medical-records/{recordId}/sheet",
                "/elders/medical-records/{recordId}/file",
                "/smartwatches", "/smartwatches/{id}", "/smartwatches/{id}/status", "/smartwatches/{id}/thresholds",
                "/device-inventory", "/device-inventory/export", "/device-inventory/import", "/device-inventory/{id}",
                "/device-returns", "/device-returns/{id}/inspect", "/device-returns/{id}/refund",
                "/device-packages/purchase", "/device-packages/{elderId}",
                "/device-packages/depreciation-preview", "/device-packages/policy",
                "/manager/revenue", "/manager/revenue/caregivers", "/manager/revenue/caregiver-policy",
                "/manager/revenue/transactions", "/manager/revenue/transactions/{id}/status",
                "/transactions/my",
                "/notifications/my", "/notifications/read-all",
                "/package-cancel-requests", "/package-cancel-requests/my", "/package-cancel-requests/{id}/resolve",
                "/vital-records", "/vital-records/sync", "/vital-records/batch", "/vital-records/digest",
                "/monitoring-config/hospitals", "/monitoring-config/hospitals/{hospitalCode}",
                "/monitoring-config/elders/{elderId}",
                "/emergency-alerts", "/emergency-alerts/stream",
                "/emergency-alerts/watch/pending-verification", "/emergency-alerts/{id}",
                "/emergency-alerts/sos", "/emergency-alerts/{id}/acknowledge",
                "/emergency-alerts/{id}/verify-voice", "/emergency-alerts/{id}/verify-reply",
                "/emergency-alerts/{id}/dispatch", "/emergency-alerts/{id}/resolve",
                "/voice-support", "/voice-support/watch/active", "/voice-support/{id}",
                "/voice-support/request", "/voice-support/{id}/accept",
                "/voice-support/{id}/messages", "/voice-support/{id}/voice",
                "/voice-support/messages/{messageId}/audio", "/voice-support/{id}/end",
                "/voice-support/{id}/escalate",
"/problem-solvings/{id}", "/watch/config",
                "/caregivers", "/caregivers/{id}", "/caregivers/{id}/recruitment",
                "/caregiver-profiles/me", "/caregiver-profiles/{id}", "/caregiver-profiles/pending",
                "/caregiver-profiles/me/documents/{type}", "/caregiver-profiles/{id}/documents/{type}",
                "/caregiver-profiles/me/submit", "/caregiver-profiles/{id}/review",
                "/caregiver-work-settings/me/availability", "/caregiver-work-settings/me/availability/{id}",
                "/caregiver-work-settings/me/preferred-jobs",
                "/caregiver-work-settings/me/wallet", "/caregiver-work-settings/me/wallet/topup",
                "/caregiver-work-settings/me/wallet/withdraw",
                "/caregiver-work-settings/me/assignment-offers", "/caregiver-work-settings/me/assignment-offers/{id}/response",
                "/manager/service-coordination/jobs/{id}/matching",
                "/manager/service-coordination/catalog", "/manager/service-coordination/catalog/{id}",
                "/manager/service-coordination/catalog/{id}/status",
                "/manager/service-coordination/jobs", "/manager/service-coordination/jobs/{id}/candidates",
                "/manager/service-coordination/jobs/{id}/assignment",
                "/caregiver-docs/{id}", "/service-requests", "/service-requests/{id}",
                "/service-requests/{id}/decision", "/service-requests/watch/rejections",
                "/service-requests/watch/rejections/{id}/ack",
                "/service-requests/booking-catalog", "/service-requests/booking", "/service-requests/{id}/booking",
                "/service-requests/{id}/booking/payment-attempts",
                "/service-requests/{id}/booking/payment-attempts/{attemptId}/demo-result",
                "/server-maintenances", "/server-maintenances/health",
                "/server-maintenances/backups", "/server-maintenances/backups/{id}/restore",
                "/server-maintenances/{id}",
                "/feedbacks", "/feedbacks/archive-sheet", "/feedbacks/{id}/acknowledge", "/feedbacks/{id}",
                "/device-requests", "/device-requests/{id}",
                "/companion/elders/{elderId}/sessions",
                "/watch/companion/bootstrap",
                "/watch/companion/sessions",
                "/watch/companion/sessions/{sessionId}/turns/voice",
                "/watch/companion/transcribe",
                "/watch/companion/sessions/{sessionId}/end",
                "/admin/ai/voices",
                "/admin/ai/prompts",
                "/admin/ai/prompts/{id}",
                "/caregiver-profiles/me/work-area",
                "/caregiver-reviews/{id}",
                "/manager/caregiver-reviews",
                "/manager/caregiver-reviews/{id}/handled",
                "/caregiver-work-settings/me/jobs",
                "/caregiver-work-settings/me/jobs/offers/{id}",
                "/caregiver-work-settings/me/jobs/offers/{id}/response",
                "/caregiver-work-settings/me/jobs/{id}/care",
                "/caregiver-work-settings/me/jobs/{id}/care/check-in",
                "/caregiver-work-settings/me/jobs/{id}/care/check-out",
                "/caregiver-work-settings/me/jobs/{id}/care/confirm-payment",
                "/caregiver-work-settings/me/jobs/{id}/care/progress",
                "/job-history",
                "/service-requests/matching-notices",
                "/service-requests/{id}/booking/review",
                "/reports/operational");
    }

    @Test
    void approvedCaregiverCanUpdateOwnWorkArea() throws Exception {
        activeFamily();
        var caregiver = new Caregiver();
        caregiver.setId(CAREGIVER_ID);
        caregiver.setPhone(PHONE);
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        caregiver.setRecruitmentStatus(RecruitmentStatus.APPROVED);
        when(caregivers.findByIdAndAccountStatus(CAREGIVER_ID, AccountStatus.ACTIVE))
                .thenReturn(Optional.of(caregiver));
        when(caregivers.findForUpdate(CAREGIVER_ID)).thenReturn(Optional.of(caregiver));

        var path = "/api/v1/caregiver-profiles/me/work-area";
        var body = """
                {"preferredWorkArea":"Ward, City","workAddressDetail":"20 Main Street",
                 "workPoint":{"latitude":21.0,"longitude":105.5}}
                """;
        mvc.perform(put(path).header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(put(path).header("Authorization", bearerFor(CAREGIVER_ID, UserRole.CAREGIVER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.preferredWorkArea").value("Ward, City"));
        assertThat(caregiver.getRegistrationWorkAddress()).isEqualTo("20 Main Street, Ward, City");
    }

    @Test
    void elderAndFamilyCanAccessBookingPaymentEndpointsWhileCaregiverIsBlocked() throws Exception {
        activeFamily();
        var elder = new Elder();
        elder.setId(ELDER_ID);
        elder.setPhone(PHONE);
        elder.setAccountStatus(AccountStatus.ACTIVE);
        when(elders.findByIdAndAccountStatus(ELDER_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(elder));
        var caregiver = new Caregiver();
        caregiver.setId(CAREGIVER_ID);
        caregiver.setPhone(PHONE);
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        when(caregivers.findByIdAndAccountStatus(CAREGIVER_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(caregiver));
        when(careBookingService.catalog(any())).thenReturn(List.of());

        mvc.perform(get("/api/v1/service-requests/booking-catalog")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/service-requests/booking-catalog")
                        .header("Authorization", bearerFor(ELDER_ID, UserRole.ELDER)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/service-requests/booking-catalog")
                        .header("Authorization", bearerFor(CAREGIVER_ID, UserRole.CAREGIVER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void onlyManagersCanReadBookingReviewCommentsFromManagerEndpoint() throws Exception {
        activeManager();
        var caregiver = new Caregiver();
        caregiver.setId(CAREGIVER_ID);
        caregiver.setPhone(PHONE);
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        when(caregivers.findByIdAndAccountStatus(CAREGIVER_ID, AccountStatus.ACTIVE))
                .thenReturn(Optional.of(caregiver));
        when(jobHistoryService.managedReviews(any(), eq(true), eq(0), eq(20))).thenReturn(new PageResponse<>(
                List.of(new ManagedReview("booking", "Service", "Caregiver", "0900000150", 2, "Private feedback", null,
                        LocalDateTime.of(2026, 12, 17, 9, 20), "LATE", "Traffic",
                        LocalDateTime.of(2026, 12, 17, 10, 0), "ON_TIME", null)),
                0, 20, 1, 1));

        for (String id : List.of("me", CAREGIVER_ID)) {
            mvc.perform(get("/api/v1/caregiver-reviews/{id}", id)
                            .header("Authorization", bearerFor(CAREGIVER_ID, UserRole.CAREGIVER)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/manager/caregiver-reviews")
                        .header("Authorization", bearerFor(CAREGIVER_ID, UserRole.CAREGIVER)))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/manager/caregiver-reviews/booking/handled")
                        .header("Authorization", bearerFor(CAREGIVER_ID, UserRole.CAREGIVER)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(jobHistoryService);

        mvc.perform(get("/api/v1/manager/caregiver-reviews")
                        .param("needsReview", "true")
                        .header("Authorization", bearerFor(MANAGER_ID, UserRole.MANAGER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].comment").value("Private feedback"))
                .andExpect(jsonPath("$.data.items[0].caregiverPhone").value("0900000150"))
                .andExpect(jsonPath("$.data.items[0].stars").value(2))
                .andExpect(jsonPath("$.data.items[0].checkedInAt").isNotEmpty())
                .andExpect(jsonPath("$.data.items[0].checkInCategory").value("LATE"))
                .andExpect(jsonPath("$.data.items[0].lateCheckInReason").value("Traffic"))
                .andExpect(jsonPath("$.data.items[0].checkedOutAt").isNotEmpty())
                .andExpect(jsonPath("$.data.items[0].checkOutCategory").value("ON_TIME"));
        mvc.perform(put("/api/v1/manager/caregiver-reviews/booking/handled")
                        .header("Authorization", bearerFor(MANAGER_ID, UserRole.MANAGER)))
                .andExpect(status().isNoContent());
        verify(jobHistoryService).handleReview(any(), eq("booking"));
    }

    @Test
    void loginUsesTheSelectedAccountTableEnforcesPhoneVsEmailAndSetsSecurityHeaders() throws Exception {
        FamilyMember family = family();
        when(families.findByPhone(PHONE)).thenReturn(Optional.of(family));
        String body = mvc.perform(login(PHONE, "test-password", "FAMILY_MEMBER"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Cache-Control", "no-cache, no-store, max-age=0, must-revalidate"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.role").value("FAMILY_MEMBER"))
                .andExpect(jsonPath("$.data.expiresInMs").value(1800000))
                .andReturn().getResponse().getContentAsString();
        String token = com.jayway.jsonpath.JsonPath.read(body, "$.data.accessToken");
        assertThat(tokens.identity(token)).isEqualTo(new JwtTokenProvider.AccountIdentity(ACCOUNT_ID, UserRole.FAMILY_MEMBER));

        // Entering an email while loginMethod = PHONE MUST be rejected with 400 Bad Request
        mvc.perform(post("/api/v1/auth/auto-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"admin@carenest.vn","password":"test-password","channel":"WEB","loginMethod":"PHONE"}
                                """))
                .andExpect(status().isBadRequest());

        // Entering a phone while loginMethod = EMAIL MUST be rejected with 400 Bad Request
        mvc.perform(post("/api/v1/auth/auto-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0900000000","password":"test-password","channel":"WEB","loginMethod":"EMAIL"}
                                """))
                .andExpect(status().isBadRequest());

        mvc.perform(login("8490000000", "test-password", "FAMILY_MEMBER")).andExpect(status().isBadRequest());
        mvc.perform(login("09000000001", "test-password", "FAMILY_MEMBER")).andExpect(status().isBadRequest());
        mvc.perform(login("admin", "test-password", "ADMIN")).andExpect(status().isBadRequest());

        mvc.perform(login(PHONE, "test-password", "CAREGIVER")).andExpect(status().isUnauthorized());
        verifyNoInteractions(admins, staff, managers);
    }

    @Test
    void loginOtpFlowPrintsUserLabelForFamilyMembersAndSupportsRememberMe(CapturedOutput output) throws Exception {
        // 1. Family Member login OTP prints "Vai tro : User"
        FamilyMember family = activeFamily();
        family.setPhone("0918889999");
        family.setFullName("Nguyễn Minh Anh");
        when(families.findByPhone("0918889999")).thenReturn(Optional.of(family));
        when(families.findById(ACCOUNT_ID)).thenReturn(Optional.of(family));

        mvc.perform(post("/api/v1/auth/login/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0918889999","password":"test-password","channel":"MOBILE","loginMethod":"PHONE"}
                                """))
                .andExpect(status().isOk());
        assertThat(output.getOut()).contains("Vai tro                 : User");
        String familyOtp = extractLatestTerminalOtp(output.getOut());

        String familyBody = mvc.perform(post("/api/v1/auth/login/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0918889999","otpCode":"%s","channel":"MOBILE","loginMethod":"PHONE","rememberMe":true}
                                """.formatted(familyOtp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("FAMILY_MEMBER"))
                .andExpect(jsonPath("$.data.fullName").value("Nguyễn Minh Anh"))
                .andReturn().getResponse().getContentAsString();
        String familyToken = com.jayway.jsonpath.JsonPath.read(familyBody, "$.data.accessToken");

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + familyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("FAMILY_MEMBER"))
                .andExpect(jsonPath("$.data.phone").value("0918889999"));

        // 2. Web Manager Login OTP (Phone-Only)
        Manager manager = activeManager();
        when(managers.findByPhone("0911111111")).thenReturn(Optional.of(manager));
        when(managers.findById(MANAGER_ID)).thenReturn(Optional.of(manager));

        mvc.perform(post("/api/v1/auth/login/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0911111111","password":"test-password","channel":"WEB","loginMethod":"PHONE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.debugOtp").doesNotExist());

        String webOtp = extractLatestTerminalOtp(output.getOut());

        String body = mvc.perform(post("/api/v1/auth/login/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0911111111","otpCode":"%s","channel":"WEB","loginMethod":"PHONE","rememberMe":false}
                                """.formatted(webOtp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("MANAGER"))
                .andExpect(jsonPath("$.data.expiresInMs").value(1800000))
                .andReturn().getResponse().getContentAsString();
        String token = com.jayway.jsonpath.JsonPath.read(body, "$.data.accessToken");

        mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void bruteForceProtectionLocksOutIdentifierAfterFiveConsecutiveFailures() throws Exception {
        String brutePhone = "0977777777";
        when(families.findByPhone(brutePhone)).thenReturn(Optional.of(family()));

        for (int i = 0; i < 5; i++) {
            mvc.perform(login(brutePhone, "wrong-password", "FAMILY_MEMBER"))
                    .andExpect(status().isUnauthorized());
        }

        mvc.perform(login(brutePhone, "test-password", "FAMILY_MEMBER"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void lockedAccountsAreRejected() throws Exception {
        String lockedPhone = "0900000001";
        FamilyMember family = family();
        family.setPhone(lockedPhone);
        family.setAccountStatus(AccountStatus.LOCKED);
        when(families.findByPhone(lockedPhone)).thenReturn(Optional.of(family));
        mvc.perform(login(lockedPhone, "test-password", "FAMILY_MEMBER")).andExpect(status().isUnauthorized());
    }

    @Test
    void missingInactiveAndInvalidTokensAreRejected() throws Exception {
        mvc.perform(get("/api/v1/vital-records").param("elderId", ELDER_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        mvc.perform(get("/api/v1/vital-records").param("elderId", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/vital-records").param("elderId", ELDER_ID)
                        .header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(vitalRecords);
    }

    @Test
    void familyAndSoloElderCanReadOwnVitalRecords() throws Exception {
        activeFamily();
        mvc.perform(get("/api/v1/vital-records").param("elderId", "123").header("Authorization", bearer()))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/vital-records").param("elderId", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(vitalRecords);

        when(elders.existsByIdAndGuardianId(ELDER_ID, ACCOUNT_ID)).thenReturn(true);
        when(vitalRecords.findByElder_IdAndSmartwatch_Elder_IdOrderByMeasuredAtDesc(eq(ELDER_ID), eq(ELDER_ID), any()))
                .thenReturn(Page.empty());
        mvc.perform(get("/api/v1/vital-records").param("elderId", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray());
    }

    @Test
    void profileOmitsEmailAndSecretsForFamilyMemberAndRejectsOtherAccounts() throws Exception {
        FamilyMember family = activeFamily();
        family.setMobilePushToken("private-token");
        when(families.findById(ACCOUNT_ID)).thenReturn(Optional.of(family));
        mvc.perform(get("/api/v1/family-members/{id}", ACCOUNT_ID).header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(ACCOUNT_ID))
                .andExpect(jsonPath("$.data.email").doesNotExist())
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.mobilePushToken").doesNotExist());

        mvc.perform(get("/api/v1/family-members/{id}", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isForbidden());
        var otherElder = new Elder();
        otherElder.setId(ELDER_ID);
        var otherWatch = new Smartwatch();
        otherWatch.setId(ELDER_ID);
        otherWatch.setElder(otherElder);
        when(smartwatches.findById(ELDER_ID)).thenReturn(Optional.of(otherWatch));
        mvc.perform(get("/api/v1/smartwatches/{id}", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void familyRegisterSavesFamilyAndOptionalLinkedElderWithHonorific(
            CapturedOutput output) throws Exception {
        for (String type : List.of("ADMIN", "STAFF", "MANAGER")) {
            mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"fullName":"Test","phone":"0900000000","password":"test-password","accountType":"%s","otpCode":"123456"}
                                    """.formatted(type)))
                    .andExpect(status().isForbidden());
        }

        // 1. Family Member Registration with linked Elder:
        //    - OTP log prints "Vai tro : User"
        //    - Saves Guardian's phone to `guardian`, linked `Elder` with auto-prefixed "Bà "
        when(families.existsByPhone("0905556666")).thenReturn(false);
        mvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0905556666","accountType":"FAMILY_MEMBER"}
                                """))
                .andExpect(status().isOk());
        assertThat(output.getOut()).contains("Vai tro                 : User");
        String familyOtp = extractLatestTerminalOtp(output.getOut());

        when(families.save(any(FamilyMember.class))).thenAnswer(inv -> {
            FamilyMember saved = inv.getArgument(0);
            saved.setId(ACCOUNT_ID);
            return saved;
        });
        when(elders.save(any(Elder.class))).thenAnswer(inv -> {
            Elder e = inv.getArgument(0);
            e.setId(ELDER_ID);
            return e;
        });

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Nguyễn Minh Anh",
                                  "phone":"0905556666",
                                  "password":"test-password",
                                  "accountType":"FAMILY_MEMBER",
                                  "otpCode":"%s",
                                  "elderFullName":"Nguyễn Thị Lan",
                                  "elderAge":74,
                                  "elderGender":"FEMALE",
                                  "elderHomeAddress":"128 Võ Văn Tần, Quận 3",
                                  "familyMemberName":"Nguyễn Minh Anh",
                                  "familyMemberPhone":"0905556666",
                                  "relationshipWithFamily":"Con gái"
                                }
                                """.formatted(familyOtp)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("FAMILY_MEMBER"))
                .andExpect(jsonPath("$.data.fullName").value("Nguyễn Minh Anh"));

        ArgumentCaptor<Elder> elderCaptor = ArgumentCaptor.forClass(Elder.class);
        verify(elders).save(elderCaptor.capture());
        Elder savedElder = elderCaptor.getValue();
        assertThat(savedElder.getFullName()).isEqualTo("Bà Nguyễn Thị Lan");
        assertThat(savedElder.primaryGuardian().getId()).isEqualTo(ACCOUNT_ID);
        assertThat(savedElder.getRelationshipWithFamily()).isEqualTo("Con gái");

        // 2. Caregiver ("Người chăm sóc") Step 1 Registration
        when(caregivers.existsByPhone("0903334444")).thenReturn(false);
        mvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0903334444","accountType":"CAREGIVER"}
                                """))
                .andExpect(status().isOk());
        String caregiverOtp = extractLatestTerminalOtp(output.getOut());

        when(caregivers.save(any(Caregiver.class))).thenAnswer(inv -> {
            Caregiver saved = inv.getArgument(0);
            saved.setId(CAREGIVER_ID);
            return saved;
        });

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Trần Thị Mai",
                                  "phone":"0903334444",
                                  "password":"test-password",
                                  "accountType":"CAREGIVER",
                                  "otpCode":"%s"
                                }
                                """.formatted(caregiverOtp)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("CAREGIVER"));
    }

    @Test
    void adminManagesAccountsWithoutUsernameAndPermissionsUseNguoiChamSoc() throws Exception {
        activeFamily();
        mvc.perform(get("/api/v1/admins/accounts").header("Authorization", bearer()))
                .andExpect(status().isForbidden());

        Admin admin = activeAdmin();
        when(admins.findAll()).thenReturn(List.of(admin));
        when(managers.findAll()).thenReturn(List.of());
        when(staff.findAll()).thenReturn(List.of());
        when(families.findAll()).thenReturn(List.of());
        when(elders.findAll()).thenReturn(List.of());
        when(caregivers.findAll()).thenReturn(List.of());

        mvc.perform(get("/api/v1/admins/accounts").header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.items[0].username").doesNotExist())
                .andExpect(jsonPath("$.data.items[0].passwordHash").doesNotExist());

        String matrixBody = mvc.perform(get("/api/v1/admins/roles-permissions")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(5))
                .andReturn().getResponse().getContentAsString();
        assertThat(matrixBody.toLowerCase()).doesNotContain("hộ lý");
        assertThat(matrixBody).contains("Người chăm sóc");

        // UC-43: Admin creates Staff, switches Staff -> Manager, and edits fixed page-bound Role Permissions
        when(staff.existsByPhone("0904445555")).thenReturn(false);
        when(staff.save(any(Staff.class))).thenAnswer(inv -> {
            Staff saved = inv.getArgument(0);
            saved.setId(STAFF_ID);
            return saved;
        });
        mvc.perform(post("/api/v1/admins/accounts")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "role":"STAFF",
                                  "fullName":"Đỗ Hoàng Long",
                                  "phone":"0904445555",
                                  "password":"test-password",
                                  "workShift":"AFTERNOON"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("STAFF"));

        Staff existingStaff = new Staff();
        existingStaff.setId(STAFF_ID);
        existingStaff.setFullName("Đỗ Hoàng Long");
        existingStaff.setPhone("0904445555");
        existingStaff.setPasswordHash(encoder.encode("test-password"));
        existingStaff.setAccountStatus(AccountStatus.ACTIVE);
        when(staff.findById(STAFF_ID)).thenReturn(Optional.of(existingStaff));
        when(managers.existsByPhone("0904445555")).thenReturn(false);
        when(managers.save(any(Manager.class))).thenAnswer(inv -> {
            Manager saved = inv.getArgument(0);
            saved.setId(MANAGER_ID);
            return saved;
        });

        mvc.perform(put("/api/v1/admins/accounts/STAFF/{id}", STAFF_ID)
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Đỗ Hoàng Long",
                                  "phone":"0904445555",
                                  "newRole":"MANAGER"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("MANAGER"));

        when(rolePermissions.save(any(RolePermission.class))).thenAnswer(inv -> inv.getArgument(0));
        mvc.perform(put("/api/v1/admins/roles-permissions/MANAGER")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName":"Manager · Điều phối & Hồ sơ",
                                  "portal":"Web Portal",
                                  "summary":"Quản lý hồ sơ Người cao tuổi, Staff và thiết bị.",
                                  "allowedPermissions":["MANAGER_ELDERS","MANAGER_SHIFTS"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("Manager · Điều phối & Hồ sơ"))
                .andExpect(jsonPath("$.data.allowedPermissions.length()").value(2));

        // Adding a custom permission not tied to a fixed page MUST fail with 400
        mvc.perform(put("/api/v1/admins/roles-permissions/MANAGER")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName":"Manager",
                                  "summary":"Invalid custom perm",
                                  "allowedPermissions":["CUSTOM_NEW_PERMISSION"]
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Editing User (FAMILY_MEMBER) or ADMIN permissions MUST fail with 400
        mvc.perform(put("/api/v1/admins/roles-permissions/FAMILY_MEMBER")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName":"User",
                                  "summary":"Cannot edit user",
                                  "allowedPermissions":[]
                                }
                                """))
                .andExpect(status().isBadRequest());

        mvc.perform(put("/api/v1/admins/roles-permissions/ADMIN")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName":"Admin",
                                  "summary":"Invalid edit",
                                  "allowedPermissions":["Some perm"],
                                  "restrictedPermissions":[]
                                }
                                """))
                .andExpect(status().isBadRequest());

        // Staff defaults to all 3 page permissions when not customized yet
        activeStaff();
        mvc.perform(get("/api/v1/auth/permissions")
                        .header("Authorization", bearerFor(STAFF_ID, UserRole.STAFF)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("STAFF"))
                .andExpect(jsonPath("$.data.allowedPermissions.length()").value(3))
                .andExpect(jsonPath("$.data.pageCatalog.length()").value(3));
    }

    @Test
    void familyCreatesAndEditsEldersWithHonorificWhileManagerUpdatesEmergencyContact() throws Exception {
        FamilyMember family = activeFamily();
        when(families.findById(ACCOUNT_ID)).thenReturn(Optional.of(family));
        when(elders.save(any(Elder.class))).thenAnswer(inv -> {
            Elder e = inv.getArgument(0);
            e.setId(ELDER_ID);
            return e;
        });

        String upsertPayload = """
                {
                  "fullName":"Nguyễn Thị Lan",
                  "dateOfBirth":"1950-05-10",
                  "gender":"FEMALE",
                  "relationshipWithFamily":"Mẹ ruột",
                  "homeAddress":"128 Nguyễn Thị Minh Khai, Quận 3",
                  "medicalHistoryNotes":"Tăng huyết áp nhẹ",
                  "localEmergencyPhone":"0912345678"
                }
                """;

        mvc.perform(post("/api/v1/elders")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(upsertPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fullName").value("Bà Nguyễn Thị Lan"))
                .andExpect(jsonPath("$.data.localEmergencyPhone").value("0912345678"));

        Manager manager = activeManager();
        Staff monitoringStaff = activeStaff();

        Elder existing = new Elder();
        existing.setId(ELDER_ID);
        existing.linkGuardian(family, "Mẹ ruột", true);
        existing.setFullName("Bà Nguyễn Thị Lan");
        existing.setDateOfBirth(LocalDate.of(1950, 5, 10));
        existing.setGender(Gender.FEMALE);
        existing.setRelationshipWithFamily("Mẹ ruột");
        existing.setHomeAddress("128 Nguyễn Thị Minh Khai, Quận 3");
        existing.setProfileStatus(ElderProfileStatus.ACTIVE);
        when(managers.findById(MANAGER_ID)).thenReturn(Optional.of(manager));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(existing));
        when(staff.findById(STAFF_ID)).thenReturn(Optional.of(monitoringStaff));

        mvc.perform(patch("/api/v1/elders/{id}/management", ELDER_ID)
                        .header("Authorization", bearerFor(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"localEmergencyPhone":"0988777666","assignedStaffId":"%s"}
                                """.formatted(STAFF_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.localEmergencyPhone").value("0988777666"))
                .andExpect(jsonPath("$.data.assignedStaffId").value(STAFF_ID));

        // UC-05: Manager edits full elder profile and multi-entry emergency contacts via PUT /elders/{id}
        mvc.perform(put("/api/v1/elders/{id}", ELDER_ID)
                        .header("Authorization", bearerFor(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Nguyễn Thị Lan",
                                  "dateOfBirth":"1950-05-10",
                                  "gender":"FEMALE",
                                  "relationshipWithFamily":"Mẹ ruột",
                                  "homeAddress":"128 Võ Văn Tần, Quận 3",
                                  "medicalHistoryNotes":"Tăng huyết áp, cần theo dõi sáng",
                                  "assignedStaffId":"%s",
                                  "emergencyContacts":[
                                    {"name":"Nguyễn Minh Anh","relationship":"Con gái","phone":"0919888777","isPrimary":true,"note":"Gọi đầu tiên"},
                                    {"name":"Trạm Y tế Quận 3","relationship":"Y tế khu vực","phone":"0283930115","isPrimary":false}
                                  ]
                                }
                                """.formatted(STAFF_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Bà Nguyễn Thị Lan"))
                .andExpect(jsonPath("$.data.localEmergencyPhone").value("0919888777"))
                .andExpect(jsonPath("$.data.emergencyContacts.length()").value(2));

        // STAFF cannot edit elder profiles via PUT /elders/{id}
        activeStaff();
        mvc.perform(put("/api/v1/elders/{id}", ELDER_ID)
                        .header("Authorization", bearerFor(STAFF_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(upsertPayload))
                .andExpect(status().isForbidden());
    }

    @Test
    void legacyLoginPayloadDoesNotSilentlyPickAnAccountType() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0900000000","password":"test-password"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.fieldErrors.identifier").exists())
                .andExpect(jsonPath("$.data.fieldErrors.accountType").exists());
    }

    @Test
    void watchBootstrapAndTurnsRequireOwnershipAndEscalateDistress() throws Exception {
        activeFamily();
        mvc.perform(get("/api/v1/watch/companion/bootstrap?elderId={elderId}", ELDER_ID))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/watch/companion/bootstrap?elderId={elderId}", ELDER_ID)
                        .header("Authorization", bearer()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/admin/ai/prompts").header("Authorization", bearer()))
                .andExpect(status().isForbidden());

        when(elders.existsByIdAndGuardianId(ELDER_ID, ACCOUNT_ID)).thenReturn(true);
        var setting = new AiCompanionSetting();
        setting.setId("30000000-0000-0000-0000-000000000001");
        setting.setElderId(ELDER_ID);
        setting.setPromptTemplateId(TEMPLATE_ID);
        setting.setVoiceProfileId(VOICE_ID);
        when(companionSettings.findByElderId(ELDER_ID)).thenReturn(Optional.of(setting));

        mvc.perform(get("/api/v1/watch/companion/bootstrap?elderId={elderId}", ELDER_ID)
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.companionName").value("An Nhiên"));

        var session = new AiCompanionSession();
        session.setId(SESSION_ID);
        session.setElderId(ELDER_ID);
        var template = new AiPromptTemplate();
        template.setId(TEMPLATE_ID);
        template.setSystemPrompt("Hi {{companion_name}}");
        template.setSafetyGuardrails("Safe");
        var voice = new AiVoiceProfile();
        voice.setId(VOICE_ID);
        voice.setProviderVoiceId("vi-VN-Neural2-A");
        var elder = new Elder();
        elder.setId(ELDER_ID);
        when(companionSessions.findById(SESSION_ID)).thenReturn(Optional.of(session));
        when(promptTemplates.findById(TEMPLATE_ID)).thenReturn(Optional.of(template));
        when(voiceProfiles.findById(VOICE_ID)).thenReturn(Optional.of(voice));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(smartwatches.findByElder_Id(ELDER_ID)).thenReturn(Optional.empty());
        when(alerts.save(any())).thenAnswer(invocation -> {
            EmergencyAlert saved = invocation.getArgument(0);
            saved.setId("ee1ebae2-935a-46ae-89eb-1918ac0868a4");
            return saved;
        });
        when(speechClient.textToSpeechBase64(any(), any(), org.mockito.ArgumentMatchers.anyDouble())).thenReturn("");

        mvc.perform(multipart("/api/v1/watch/companion/sessions/{sessionId}/turns/voice", SESSION_ID)
                        .param("textOverride", "Tôi đau ngực khó thở quá")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.safetyEscalated").value(true))
                .andExpect(jsonPath("$.data.emergencyAlertId").value("ee1ebae2-935a-46ae-89eb-1918ac0868a4"));
    }

    @Test
    void webDashboardEndpointsEnforceRolesScopeAndPersistTransitions() throws Exception {
        String staffId = "11111111-1111-4111-8111-111111111111";
        String managerId = "22222222-2222-4222-8222-222222222222";
        String adminId = "33333333-3333-4333-8333-333333333333";
        String alertId = "44444444-4444-4444-8444-444444444444";
        String caregiverId = "55555555-5555-4555-8555-555555555555";
        String feedbackId = "66666666-6666-4666-8666-666666666666";

        var staffAccount = new Staff();
        staffAccount.setId(staffId);
        staffAccount.setFullName("Staff One");
        staffAccount.setPhone("0911111111");
        when(staff.findByIdAndAccountStatus(staffId, AccountStatus.ACTIVE)).thenReturn(Optional.of(staffAccount));
        when(staff.findById(staffId)).thenReturn(Optional.of(staffAccount));

        var managerAccount = new Manager();
        managerAccount.setId(managerId);
        managerAccount.setFullName("Manager One");
        managerAccount.setPhone("0922222222");
        when(managers.findByIdAndAccountStatus(managerId, AccountStatus.ACTIVE)).thenReturn(Optional.of(managerAccount));
        when(managers.findById(managerId)).thenReturn(Optional.of(managerAccount));

        var adminAccount = new Admin();
        adminAccount.setId(adminId);
        adminAccount.setPhone("0901000111");
        adminAccount.setFullName("Admin One");
        when(admins.findByIdAndStatus(adminId, AdminStatus.ACTIVE)).thenReturn(Optional.of(adminAccount));
        when(admins.findById(adminId)).thenReturn(Optional.of(adminAccount));

        String staffBearer = bearerFor(staffId, "0911111111", UserRole.STAFF);
        String managerBearer = bearerFor(managerId, "0922222222", UserRole.MANAGER);
        String adminBearer = bearerFor(adminId, "0901000111", UserRole.ADMIN);

        var elder = new Elder();
        elder.setId(ELDER_ID);
        var alert = new EmergencyAlert();
        alert.setId(alertId);
        alert.setElder(elder);
        alert.setTriggerSource(AlertTriggerSource.WATCH_SOS);
        alert.setAlertStatus(AlertStatus.NEW);
        when(alerts.findById(alertId)).thenReturn(Optional.of(alert));
        when(elders.existsByIdAndAssignedStaff_Id(ELDER_ID, staffId)).thenReturn(true);
        when(alerts.save(any())).thenAnswer(inv -> inv.getArgument(0));

        activeFamily();
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/resolve", alertId).header("Authorization", bearer()))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/resolve", alertId).header("Authorization", staffBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alertStatus").value("RESOLVED"));

        var caregiver = new Caregiver();
        caregiver.setId(caregiverId);
        caregiver.setPhone("0933333333");
        caregiver.setFullName("Caregiver One");
        when(caregivers.findById(caregiverId)).thenReturn(Optional.of(caregiver));
        when(caregivers.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(staff.findAll(any(org.springframework.data.domain.Pageable.class))).thenReturn(Page.empty());

        mvc.perform(get("/api/v1/staffs").header("Authorization", staffBearer))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/staffs").header("Authorization", managerBearer))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/v1/caregivers/{id}/recruitment", caregiverId)
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/caregivers/{id}/recruitment", caregiverId)
                        .header("Authorization", managerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recruitmentStatus").value("APPROVED"));

        var aiFeedback = new Feedback();
        aiFeedback.setId(feedbackId);
        aiFeedback.setCategory(FeedbackCategory.AI);
        aiFeedback.setSenderType(FeedbackSenderType.FAMILY_MEMBER);
        aiFeedback.setStatus(FeedbackStatus.NEW);
        aiFeedback.setContent("Good voice");
        when(feedbacks.findById(feedbackId)).thenReturn(Optional.of(aiFeedback));
        when(feedbacks.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(staff.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(serverMaintenances.save(any())).thenAnswer(inv -> {
            ServerMaintenance saved = inv.getArgument(0);
            saved.setId("77777777-7777-4777-8777-777777777777");
            return saved;
        });

        mvc.perform(patch("/api/v1/feedbacks/{id}/acknowledge", feedbackId).header("Authorization", managerBearer))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/feedbacks/{id}/acknowledge", feedbackId).header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVIEWED"));
        mvc.perform(get("/api/v1/feedbacks/{id}", feedbackId).header("Authorization", adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("Good voice"));
        mvc.perform(get("/api/v1/feedbacks/{id}", feedbackId).header("Authorization", managerBearer))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/feedbacks/{id}", feedbackId).header("Authorization", managerBearer))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/feedbacks/{id}", feedbackId).header("Authorization", adminBearer))
                .andExpect(status().isOk());
        org.mockito.InOrder archiveThenDelete = org.mockito.Mockito.inOrder(feedbackArchiveStorage, feedbacks);
        archiveThenDelete.verify(feedbackArchiveStorage).store(
                eq(FeedbackSheetArchiveService.ARCHIVE_OBJECT_KEY),
                eq(FeedbackSheetArchiveService.XLSX_CONTENT_TYPE),
                any(byte[].class));
        archiveThenDelete.verify(feedbacks).delete(aiFeedback);
        mvc.perform(get("/api/v1/feedbacks/archive-sheet").header("Authorization", adminBearer))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/feedbacks/archive-sheet").header("Authorization", bearer()))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/v1/admins/accounts/ADMIN/{id}/status", adminId)
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOCKED\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/admins/accounts/STAFF/{id}/status", staffId)
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"LOCKED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("LOCKED"));

        mvc.perform(post("/api/v1/server-maintenances")
                        .header("Authorization", adminBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"serverModule":"AI_ENGINE","actionTitle":"Health check","status":"COMPLETED","technicalLog":"OK"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serverModule").value(ServerModule.AI_ENGINE.name()))
                .andExpect(jsonPath("$.data.status").value(MaintenanceStatus.COMPLETED.name()));
    }

    private static String extractLatestTerminalOtp(String terminalOutput) {
        Matcher matcher = TERMINAL_OTP_PATTERN.matcher(terminalOutput);
        String latest = null;
        while (matcher.find()) {
            latest = matcher.group(1);
        }
        assertThat(latest).as("Expected 6-digit OTP printed to Backend Terminal").isNotNull();
        return latest;
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder login(
            String identifier, String password, String accountType) {
        return post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identifier":"%s","password":"%s","accountType":"%s"}
                        """.formatted(identifier, password, accountType));
    }

    private FamilyMember family() {
        var family = new FamilyMember();
        family.setId(ACCOUNT_ID);
        family.setPhone(PHONE);
        family.setFullName("Nguyễn Minh Anh");
        family.setPasswordHash(encoder.encode("test-password"));
        return family;
    }

    @Test
    void registerWithOptionalSecondaryGuardianLinksBothGuardiansToElder(CapturedOutput output) throws Exception {
        String primaryPhone = "0905112233";
        String secondaryPhone = "0905445566";
        String secondaryId = "96c79a18-9ced-4a6f-8826-d45a923dcfbd";

        when(families.existsByPhone(primaryPhone)).thenReturn(false);
        when(families.existsByPhone(secondaryPhone)).thenReturn(false);
        when(families.save(any(FamilyMember.class))).thenAnswer(inv -> {
            FamilyMember fm = inv.getArgument(0);
            if (primaryPhone.equals(fm.getPhone())) {
                fm.setId(ACCOUNT_ID);
            } else {
                fm.setId(secondaryId);
            }
            return fm;
        });
        when(elders.save(any(Elder.class))).thenAnswer(inv -> {
            Elder e = inv.getArgument(0);
            e.setId(ELDER_ID);
            return e;
        });

        mvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"%s","accountType":"FAMILY_MEMBER"}
                                """.formatted(primaryPhone)))
                .andExpect(status().isOk());

        String otp = extractLatestTerminalOtp(output.getOut());
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phone":"%s",
                                  "otpCode":"%s",
                                  "password":"Password123!",
                                  "accountType":"FAMILY_MEMBER",
                                  "fullName":"Nguyễn Minh Anh",
                                  "elderFullName":"Nguyễn Thị Lan",
                                  "elderAge":74,
                                  "elderGender":"FEMALE",
                                  "elderHomeAddress":"128 Võ Văn Tần, Quận 3",
                                  "elderHomePoint":{"latitude":10.77,"longitude":106.69},
                                  "relationshipWithFamily":"Con gái",
                                  "secondaryGuardianName":"Nguyễn Minh Tuấn",
                                  "secondaryGuardianPhone":"%s",
                                  "secondaryGuardianPassword":"Password123!",
                                  "secondaryGuardianRelationship":"Con trai"
                                }
                                """.formatted(primaryPhone, otp, secondaryPhone)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("FAMILY_MEMBER"));

        ArgumentCaptor<Elder> elderCaptor = ArgumentCaptor.forClass(Elder.class);
        verify(elders).save(elderCaptor.capture());
        Elder savedElder = elderCaptor.getValue();
        verify(systemConfigs).save(argThat(config ->
                CareLocationStore.HOME.equals(config.getConfigGroup())
                        && ELDER_ID.equals(config.getConfigKey())
                        && config.getPayloadJson().contains("\"latitude\":10.77")));
        assertThat(savedElder.getGuardians()).hasSize(2);
        assertThat(savedElder.getGuardians().get(0).getFamilyMember().getPhone()).isEqualTo(primaryPhone);
        assertThat(savedElder.getGuardians().get(0).isPrimary()).isTrue();
        assertThat(savedElder.getGuardians().get(1).getFamilyMember().getPhone()).isEqualTo(secondaryPhone);
        assertThat(savedElder.getGuardians().get(1).isPrimary()).isFalse();
        assertThat(savedElder.getGuardians().get(1).getRelationshipWithElder()).isEqualTo("Con trai");
    }

    @Test
    void guardianCreatesSecondElderLinkedToCoGuardianAndManagesGuardians() throws Exception {
        FamilyMember primary = activeFamily();
        String coId = "96c79a18-9ced-4a6f-8826-d45a923dcfff";
        FamilyMember coGuardian = new FamilyMember();
        coGuardian.setId(coId);
        coGuardian.setPhone("0909888777");
        coGuardian.setFullName("Trần Văn Hùng");
        coGuardian.setAccountStatus(AccountStatus.ACTIVE);

        when(families.findById(ACCOUNT_ID)).thenReturn(Optional.of(primary));
        when(families.findByPhone("0909888777")).thenReturn(Optional.of(coGuardian));
        when(elders.save(any(Elder.class))).thenAnswer(inv -> {
            Elder e = inv.getArgument(0);
            if (e.getId() == null) {
                e.setId(ELDER_ID);
            }
            return e;
        });

        mvc.perform(post("/api/v1/elders")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Trần Văn Nam",
                                  "dateOfBirth":"1949-08-20",
                                  "gender":"MALE",
                                  "relationshipWithFamily":"Con rể",
                                  "homeAddress":"45 Lê Lợi, Quận 1",
                                  "localEmergencyPhone":"0900000000",
                                  "coGuardianPhones":["0909888777"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.fullName").value("Ông Trần Văn Nam"))
                .andExpect(jsonPath("$.data.guardians.length()").value(2));

        Elder existing = new Elder();
        existing.setId(ELDER_ID);
        existing.linkGuardian(primary, "Con rể", true);
        existing.linkGuardian(coGuardian, "Con ruột", false);
        when(elders.existsByIdAndGuardianId(ELDER_ID, ACCOUNT_ID)).thenReturn(true);
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(existing));

        mvc.perform(delete("/api/v1/elders/{id}/guardians/{guardianId}", ELDER_ID, coId)
                        .header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.guardians.length()").value(1));

        mvc.perform(delete("/api/v1/elders/{id}/guardians/{guardianId}", ELDER_ID, ACCOUNT_ID)
                        .header("Authorization", bearer()))
                .andExpect(status().isBadRequest());
    }

    private FamilyMember activeFamily() {
        var family = family();
        when(families.findByIdAndAccountStatus(ACCOUNT_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(family));
        return family;
    }

    private Admin activeAdmin() {
        var admin = new Admin();
        admin.setId(ADMIN_ID);
        admin.setPhone("0909999999");
        admin.setFullName("Trần Quốc Việt");
        admin.setStatus(AdminStatus.ACTIVE);
        admin.setPasswordHash(encoder.encode("test-password"));
        when(admins.findByIdAndStatus(ADMIN_ID, AdminStatus.ACTIVE)).thenReturn(Optional.of(admin));
        return admin;
    }

    private Manager activeManager() {
        var manager = new Manager();
        manager.setId(MANAGER_ID);
        manager.setPhone("0911111111");
        manager.setFullName("Lê Thị Hương");
        manager.setAccountStatus(AccountStatus.ACTIVE);
        manager.setPasswordHash(encoder.encode("test-password"));
        when(managers.findByIdAndAccountStatus(MANAGER_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(manager));
        return manager;
    }

    private Staff activeStaff() {
        var s = new Staff();
        s.setId(STAFF_ID);
        s.setPhone("0922222222");
        s.setFullName("Nguyễn Minh Tuấn");
        s.setAccountStatus(AccountStatus.ACTIVE);
        s.setPasswordHash(encoder.encode("test-password"));
        when(staff.findByIdAndAccountStatus(STAFF_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(s));
        return s;
    }

    @Test
    void guardianSubmitsDeviceRequestAndAdminResolvesWithAddressForMap() throws Exception {
        FamilyMember guardian = activeFamily();
        Elder elder = new Elder();
        elder.setId(ELDER_ID);
        elder.setFullName("Ông Nguyễn Tuấn Hiệp");
        elder.setHomeAddress("Số 420 đường Trường Chinh, Hà Nội");
        elder.linkGuardian(guardian, "Con trai", true);

        String reqId = "88000000-0000-4000-8000-000000000001";
        DeviceRequest saved = new DeviceRequest();
        saved.setId(reqId);
        saved.setElder(elder);
        saved.setFamilyMember(guardian);
        saved.setDeviceType(com.carenest.backend.enums.DeviceRequestType.CAMERA);
        saved.setIssueSummary("Camera mất kết nối");
        saved.setDescription("Camera phòng khách nhấp nháy đỏ từ sáng");
        saved.setContactPhone(PHONE);
        saved.setElderAddress(elder.getHomeAddress());
        saved.setStatus(com.carenest.backend.enums.DeviceRequestStatus.PENDING);

        when(families.findById(ACCOUNT_ID)).thenReturn(Optional.of(guardian));
        when(elders.existsByIdAndGuardianId(ELDER_ID, ACCOUNT_ID)).thenReturn(true);
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(deviceRequests.save(any(DeviceRequest.class))).thenReturn(saved);

        mvc.perform(post("/api/v1/device-requests")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "elderId":"%s",
                                  "deviceType":"CAMERA",
                                  "issueSummary":"Camera mất kết nối",
                                  "description":"Camera phòng khách nhấp nháy đỏ từ sáng"
                                }
                                """.formatted(ELDER_ID)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.elderAddress").value("Số 420 đường Trường Chinh, Hà Nội"))
                .andExpect(jsonPath("$.data.deviceType").value("CAMERA"));

        activeAdmin();
        when(deviceRequests.findAllByOrderByCreatedAtDesc(any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(saved)));
        mvc.perform(get("/api/v1/device-requests")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].elderAddress").value("Số 420 đường Trường Chinh, Hà Nội"));

        when(deviceRequests.findById(reqId)).thenReturn(Optional.of(saved));
        mvc.perform(delete("/api/v1/device-requests/{id}", reqId)
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk());
        verify(deviceRequests).delete(saved);
    }

    @Test
    void adminManagesRotatesTestsAndRevokesOutboundApiKeys() throws Exception {
        activeManager();
        mvc.perform(get("/api/v1/admins/api-keys/runtime-status")
                        .header("Authorization", bearerFor(MANAGER_ID, UserRole.MANAGER)))
                .andExpect(status().isForbidden());

        activeAdmin();
        String oldId = "aaaaaaaa-1111-4111-8111-111111111111";
        String newId = "bbbbbbbb-2222-4222-8222-222222222222";
        java.util.Map<String, ApiKey> store = new java.util.LinkedHashMap<>();
        when(apiKeys.save(any(ApiKey.class))).thenAnswer(inv -> {
            ApiKey k = inv.getArgument(0);
            if (k.getId() == null) {
                k.setId(store.isEmpty() ? oldId : newId);
            }
            store.put(k.getId(), k);
            return k;
        });
        when(apiKeys.findById(oldId)).thenAnswer(inv -> Optional.ofNullable(store.get(oldId)));
        when(apiKeys.findById(newId)).thenAnswer(inv -> Optional.ofNullable(store.get(newId)));
        when(apiKeys.findAllByOrderByCreatedAtDesc()).thenAnswer(inv -> {
            var list = new java.util.ArrayList<>(store.values());
            java.util.Collections.reverse(list);
            return list;
        });
        when(apiKeys.findFirstByProviderAndStatusOrderByCreatedAtDesc("GEMINI", "ACTIVE"))
                .thenAnswer(inv -> {
                    var list = new java.util.ArrayList<>(store.values());
                    java.util.Collections.reverse(list);
                    return list.stream()
                            .filter(k -> "GEMINI".equals(k.getProvider()) && "ACTIVE".equals(k.getStatus()))
                            .findFirst();
                });
        when(apiKeys.existsByProvider("GEMINI"))
                .thenAnswer(inv -> store.values().stream().anyMatch(k -> "GEMINI".equals(k.getProvider())));

        // 1. Add GEMINI_API_KEY configuration (must reject blank secret for GEMINI)
        mvc.perform(post("/api/v1/admins/api-keys")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Gemini Primary","provider":"GEMINI","apiKeyValue":""}
                                """))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/admins/api-keys")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Gemini Key Cu","provider":"GEMINI","apiKeyValue":"AIzaSyOldSecretKey1234"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(oldId))
                .andExpect(jsonPath("$.data.provider").value("GEMINI"))
                .andExpect(jsonPath("$.data.scope").value("GEMINI_API_KEY"))
                .andExpect(jsonPath("$.data.inUse").value(true))
                .andExpect(jsonPath("$.data.keyMask").value("AIzaSyOldS••••••••1234"));

        // 2. Rotate key without revoking old key yet -> CareNest switches runtime to new key
        mvc.perform(post("/api/v1/admins/api-keys/{id}/rotate", oldId)
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"newApiKeyValue":"AIzaSyNewRotatedKey5678","name":"Gemini Key Moi","revokeOldKey":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(newId))
                .andExpect(jsonPath("$.data.provider").value("GEMINI"))
                .andExpect(jsonPath("$.data.inUse").value(true))
                .andExpect(jsonPath("$.data.keyMask").value("AIzaSyNewR••••••••5678"));

        // 3. Test connection on new key -> verifies decrypted secret sent to GeminiClient
        when(geminiClient.testConnection("AIzaSyNewRotatedKey5678"))
                .thenReturn(new GeminiClient.ProbeResult(true, 200, 95L, "Kết nối Gemini API thành công (HTTP 200 · 95ms)"));
        mvc.perform(post("/api/v1/admins/api-keys/{id}/test", newId)
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lastTestStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.lastTestMessage").value("Kết nối Gemini API thành công (HTTP 200 · 95ms)"));

        // 4. Revoke old leaked key while keeping new verified key active
        mvc.perform(patch("/api/v1/admins/api-keys/{id}/revoke", oldId)
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVOKED"));

        mvc.perform(get("/api/v1/admins/api-keys/runtime-status")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].provider").value("GEMINI"))
                .andExpect(jsonPath("$.data[0].source").value("DB_ACTIVE"))
                .andExpect(jsonPath("$.data[0].activeKeyId").value(newId))
                .andExpect(jsonPath("$.data[0].lastTestStatus").value("VERIFIED"));

        // 5. Revoke new key too -> runtime blocks fallback so leaked env key cannot be used
        mvc.perform(patch("/api/v1/admins/api-keys/{id}/revoke", newId)
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admins/api-keys/runtime-status")
                        .header("Authorization", bearerFor(ADMIN_ID, UserRole.ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].source").value("REVOKED_ALL"));
    }

    @Test
    void publicMedicalRecordPreviewExtractsNameDobGenderAndAddressDuringRegistration() throws Exception {
        java.nio.file.Path sample = java.nio.file.Path.of("..", "samples", "benh_an_lao_khoa", "BA01_Nguyen_Van_An_TimMach.pdf");
        if (java.nio.file.Files.exists(sample)) {
            org.springframework.mock.web.MockMultipartFile pdfFile = new org.springframework.mock.web.MockMultipartFile(
                    "file",
                    "BA01_Nguyen_Van_An_TimMach.pdf",
                    MediaType.APPLICATION_PDF_VALUE,
                    java.nio.file.Files.readAllBytes(sample));
            mvc.perform(multipart("/api/v1/auth/medical-record/preview").file(pdfFile))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.cleanPatientName").value("NGUYỄN VĂN AN"))
                    .andExpect(jsonPath("$.data.gender").value("MALE"))
                    .andExpect(jsonPath("$.data.dateOfBirth").value("1950-01-01"))
                    .andExpect(jsonPath("$.data.address").value("Số 18 Cầu Giấy, Phường Quan Hoa, Quận Cầu Giấy, Hà Nội"))
                    .andExpect(jsonPath("$.data.spo2").value(96.0))
                    .andExpect(jsonPath("$.data.averageHeartRate").value(76))
                    .andExpect(jsonPath("$.data.cardiovascularHistory").value(true));
        }
    }

    @Test
    void registerWithExistingElderNameAndDobLinksToExistingElderInsteadOfCreatingDuplicate(CapturedOutput output)
            throws Exception {
        FamilyMember existingGuardian = new FamilyMember();
        existingGuardian.setId(ACCOUNT_ID);
        existingGuardian.setFullName("Nguyễn Văn Hùng");
        existingGuardian.setPhone("0901112223");

        Elder existingElder = new Elder();
        existingElder.setId(ELDER_ID);
        existingElder.setFullName("Ông Nguyễn Văn An");
        existingElder.setDateOfBirth(LocalDate.of(1950, 1, 1));
        existingElder.setGender(Gender.MALE);
        existingElder.setHomeAddress("Số 18 Cầu Giấy, Hà Nội");
        existingElder.setLocalEmergencyPhone("0901112223");
        existingElder.setMedicalHistoryNotes("Tăng huyết áp");
        existingElder.setProfileStatus(ElderProfileStatus.ACTIVE);
        existingElder.linkGuardian(existingGuardian, "Con trai", true);

        String newPhone = "0911222333";
        org.mockito.Mockito.when(families.existsByPhone(newPhone)).thenReturn(false);
        org.mockito.Mockito.when(families.save(any(FamilyMember.class))).thenAnswer(inv -> {
            FamilyMember saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId("fm-new-002");
            }
            return saved;
        });
        org.mockito.Mockito.when(elders.findByDateOfBirth(LocalDate.of(1950, 1, 1)))
                .thenReturn(List.of(existingElder));
        org.mockito.Mockito.when(elders.save(any(Elder.class))).thenAnswer(inv -> inv.getArgument(0));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0911222333","accountType":"FAMILY_MEMBER"}
                                """))
                .andExpect(status().isOk());

        Matcher matcher = TERMINAL_OTP_PATTERN.matcher(output.getOut());
        String otp = null;
        while (matcher.find()) {
            otp = matcher.group(1);
        }
        assertThat(otp).isNotNull();

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Nguyễn Thị Bình",
                                  "phone": "0911222333",
                                  "password": "Password123!",
                                  "accountType": "FAMILY_MEMBER",
                                  "otpCode": "%s",
                                  "elderFullName": "NGUYỄN VĂN AN",
                                  "elderDateOfBirth": "1950-01-01",
                                  "elderGender": "MALE",
                                  "relationshipWithFamily": "Con gái",
                                  "elderHomeAddress": "Số 18 Cầu Giấy, Hà Nội"
                                }
                                """.formatted(otp)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accountId").value("fm-new-002"));

        ArgumentCaptor<Elder> elderCaptor = ArgumentCaptor.forClass(Elder.class);
        verify(elders).save(elderCaptor.capture());
        Elder savedElder = elderCaptor.getValue();
        assertThat(savedElder.getId()).isEqualTo(ELDER_ID);
        assertThat(savedElder.getFullName()).isEqualTo("Ông Nguyễn Văn An");
        assertThat(savedElder.getGuardians()).hasSize(2);
        assertThat(savedElder.getGuardians().get(0).isPrimary()).isTrue();
        assertThat(savedElder.getGuardians().get(1).isPrimary()).isFalse();
        assertThat(savedElder.getGuardians().get(1).getFamilyMember().getId()).isEqualTo("fm-new-002");
        assertThat(savedElder.getGuardians().get(1).getRelationshipWithElder()).isEqualTo("Con gái");
    }

    @Test
    void createElderWithExistingNameAndDobLinksGuardianToExistingElder() throws Exception {
        FamilyMember existingGuardian = new FamilyMember();
        existingGuardian.setId("fm-existing-001");
        existingGuardian.setFullName("Nguyễn Văn Hùng");
        existingGuardian.setPhone("0901112223");

        FamilyMember secondGuardian = new FamilyMember();
        secondGuardian.setId(ACCOUNT_ID);
        secondGuardian.setFullName("Trần Thị Lan");
        secondGuardian.setPhone(PHONE);

        Elder existingElder = new Elder();
        existingElder.setId(ELDER_ID);
        existingElder.setFullName("Ông Nguyễn Văn An");
        existingElder.setDateOfBirth(LocalDate.of(1950, 1, 1));
        existingElder.setGender(Gender.MALE);
        existingElder.setHomeAddress("Số 18 Cầu Giấy, Hà Nội");
        existingElder.setLocalEmergencyPhone("0901112223");
        existingElder.setProfileStatus(ElderProfileStatus.ACTIVE);
        existingElder.linkGuardian(existingGuardian, "Con trai", true);

        org.mockito.Mockito.when(families.findByIdAndAccountStatus(ACCOUNT_ID, AccountStatus.ACTIVE))
                .thenReturn(Optional.of(secondGuardian));
        org.mockito.Mockito.when(families.findById(ACCOUNT_ID)).thenReturn(Optional.of(secondGuardian));
        org.mockito.Mockito.when(elders.findByDateOfBirth(LocalDate.of(1950, 1, 1)))
                .thenReturn(List.of(existingElder));
        org.mockito.Mockito.when(elders.save(any(Elder.class))).thenAnswer(inv -> inv.getArgument(0));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/elders")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "ông   nguyễn  văn  an",
                                  "dateOfBirth": "1950-01-01",
                                  "gender": "MALE",
                                  "relationshipWithFamily": "Con dâu",
                                  "homeAddress": "Địa chỉ mới"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(ELDER_ID))
                .andExpect(jsonPath("$.data.fullName").value("Ông Nguyễn Văn An"))
                .andExpect(jsonPath("$.data.guardians.length()").value(2));

        ArgumentCaptor<Elder> elderCaptor = ArgumentCaptor.forClass(Elder.class);
        verify(elders).save(elderCaptor.capture());
        assertThat(elderCaptor.getValue().getId()).isEqualTo(ELDER_ID);
        assertThat(elderCaptor.getValue().getGuardians()).hasSize(2);
    }

    @Test
    void watchLoginUsesElderPhoneFirstAndFallsBackToGuardianOrEmergencyPhone() throws Exception {
        Elder directElder = new Elder();
        directElder.setId(ELDER_ID);
        directElder.setFullName("Ông Trần Văn Bình");
        directElder.setPhone("0918800001");
        directElder.setAccountStatus(AccountStatus.ACTIVE);
        when(elders.findByPhone("0918800001")).thenReturn(Optional.of(directElder));

        mvc.perform(post("/api/v1/auth/watch-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0918800001"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountId").value(ELDER_ID))
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andExpect(jsonPath("$.data.identifier").value("0918800001"));

        // Fallback via guardian.phone when elder.phone is NULL (and subsequent JWT call still works)
        FamilyMember guardian = activeFamily();
        guardian.setPhone("0325634701");
        Elder linkedElderWithoutPhone = new Elder();
        linkedElderWithoutPhone.setId("e1111111-1111-1111-1111-111111111111");
        linkedElderWithoutPhone.setFullName("Bà Phạm Thị Hồng Giang");
        linkedElderWithoutPhone.setLocalEmergencyPhone("0325634701");
        linkedElderWithoutPhone.setAccountStatus(AccountStatus.ACTIVE);

        when(elders.findByPhone("0325634701")).thenReturn(Optional.empty());
        when(families.findByPhone("0325634701")).thenReturn(Optional.of(guardian));
        when(elders.findAllByGuardianId(ACCOUNT_ID)).thenReturn(List.of(linkedElderWithoutPhone));
        when(elders.findByIdAndAccountStatus(linkedElderWithoutPhone.getId(), AccountStatus.ACTIVE))
                .thenReturn(Optional.of(linkedElderWithoutPhone));

        String responseBody = mvc.perform(post("/api/v1/auth/watch-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0325634701"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountId").value(linkedElderWithoutPhone.getId()))
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andExpect(jsonPath("$.data.identifier").value("0325634701"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String watchToken = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(responseBody).path("data").path("accessToken").asText();
        when(vitalRecords.findByElder_IdAndSmartwatch_Elder_IdOrderByMeasuredAtDesc(
                eq(linkedElderWithoutPhone.getId()), eq(linkedElderWithoutPhone.getId()), any()))
                .thenReturn(Page.empty());

        mvc.perform(get("/api/v1/vital-records")
                        .param("elderId", linkedElderWithoutPhone.getId())
                        .header("Authorization", "Bearer " + watchToken))
                .andExpect(status().isOk());

        // Fallback via local_emergency_phone when no guardian matches
        Elder emergencyElder = new Elder();
        emergencyElder.setId("e2222222-2222-2222-2222-222222222222");
        emergencyElder.setFullName("Bà Lê Thị Mai");
        emergencyElder.setLocalEmergencyPhone("0908887777");
        emergencyElder.setAccountStatus(AccountStatus.ACTIVE);
        when(elders.findByPhone("0908887777")).thenReturn(Optional.empty());
        when(families.findByPhone("0908887777")).thenReturn(Optional.empty());
        when(elders.findAllByLocalEmergencyPhoneOrderByCreatedAtDesc("0908887777"))
                .thenReturn(List.of(emergencyElder));

        mvc.perform(post("/api/v1/auth/watch-login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0908887777"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountId").value(emergencyElder.getId()));
    }

    @Test
    void createElderPersistsOptionalElderPhone() throws Exception {
        FamilyMember guardian = activeFamily();
        when(families.findById(ACCOUNT_ID)).thenReturn(Optional.of(guardian));
        when(elders.findByDateOfBirth(LocalDate.of(1952, 5, 10))).thenReturn(List.of());
        when(elders.findByPhone("0918800002")).thenReturn(Optional.empty());
        when(elders.save(any(Elder.class))).thenAnswer(inv -> {
            Elder e = inv.getArgument(0);
            if (e.getId() == null) {
                e.setId(ELDER_ID);
            }
            return e;
        });

        mvc.perform(post("/api/v1/elders")
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Nguyễn Thị Lan",
                                  "dateOfBirth": "1952-05-10",
                                  "gender": "FEMALE",
                                  "relationshipWithFamily": "Mẹ ruột",
                                  "homeAddress": "128 Võ Văn Tần, Quận 3",
                                  "localEmergencyPhone": "0912345678",
                                  "phone": "0918800002"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.phone").value("0918800002"));
    }

    @Test
    void standaloneElderCanSelfRegisterLoginViaOtpAndUseCustomerEndpoints(CapturedOutput output) throws Exception {
        String elderPhone = "0916667788";
        Manager defaultManager = activeManager();
        when(elders.existsByPhone(elderPhone)).thenReturn(false);
        when(families.existsByPhone(elderPhone)).thenReturn(false);
        when(elders.findByPhone(elderPhone)).thenReturn(Optional.empty());
        when(elders.findByDateOfBirth(LocalDate.of(1951, 4, 20))).thenReturn(List.of());
        when(managers.findAll()).thenReturn(List.of(defaultManager));

        Elder[] savedHolder = new Elder[1];
        when(elders.save(any(Elder.class))).thenAnswer(inv -> {
            Elder e = inv.getArgument(0);
            if (e.getId() == null) {
                e.setId(ELDER_ID);
            }
            savedHolder[0] = e;
            return e;
        });

        // 1. Send registration OTP for standalone ELDER
        mvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0916667788","accountType":"ELDER"}
                                """))
                .andExpect(status().isOk());
        String regOtp = extractLatestTerminalOtp(output.getOut());

        // 2. Complete standalone ELDER registration without any family member
        String registerBody = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Trần Văn Minh",
                                  "phone": "0916667788",
                                  "password": "test-password",
                                  "accountType": "ELDER",
                                  "otpCode": "%s",
                                  "elderFullName": "Trần Văn Minh",
                                  "elderDateOfBirth": "1951-04-20",
                                  "elderGender": "MALE",
                                  "elderHomeAddress": "45 Lê Lợi, Quận 1, TP.HCM"
                                }
                                """.formatted(regOtp)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andExpect(jsonPath("$.data.fullName").value("Ông Trần Văn Minh"))
                .andReturn().getResponse().getContentAsString();

        assertThat(savedHolder[0]).isNotNull();
        assertThat(savedHolder[0].getPhone()).isEqualTo(elderPhone);
        assertThat(savedHolder[0].getFamilyMember()).isNull();
        assertThat(savedHolder[0].getRelationshipWithFamily()).isNull();
        verify(families, never()).save(any());

        // 3. Login via Mobile OTP resolves the standalone ELDER account
        when(elders.findByPhone(elderPhone)).thenReturn(Optional.of(savedHolder[0]));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(savedHolder[0]));
        when(elders.findByIdAndAccountStatus(ELDER_ID, AccountStatus.ACTIVE))
                .thenReturn(Optional.of(savedHolder[0]));
        when(families.findByPhone(elderPhone)).thenReturn(Optional.empty());
        when(caregivers.findByPhone(elderPhone)).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/auth/login/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0916667788","password":"test-password","channel":"MOBILE","loginMethod":"PHONE"}
                                """))
                .andExpect(status().isOk());
        String loginOtp = extractLatestTerminalOtp(output.getOut());

        String loginBody = mvc.perform(post("/api/v1/auth/login/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0916667788","otpCode":"%s","channel":"MOBILE","loginMethod":"PHONE","rememberMe":true}
                                """.formatted(loginOtp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andExpect(jsonPath("$.data.accountId").value(ELDER_ID))
                .andReturn().getResponse().getContentAsString();
        String elderToken = com.jayway.jsonpath.JsonPath.read(loginBody, "$.data.accessToken");

        // 4. Standalone ELDER can access own profile, booking catalog, job history, feedbacks, and device requests
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(savedHolder[0]));
        when(careBookingService.catalog(any())).thenReturn(List.of());
        when(jobHistoryService.history(any(), eq(0), eq(20)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(feedbacks.save(any(Feedback.class))).thenAnswer(inv -> {
            Feedback f = inv.getArgument(0);
            f.setId("fb-elder-1");
            return f;
        });

        mvc.perform(get("/api/v1/elders").header("Authorization", "Bearer " + elderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].id").value(ELDER_ID));
        mvc.perform(get("/api/v1/service-requests/booking-catalog").header("Authorization", "Bearer " + elderToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/job-history").header("Authorization", "Bearer " + elderToken))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/feedbacks")
                        .header("Authorization", "Bearer " + elderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"SYSTEM","content":"Đồng hồ hiển thị rất rõ"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.senderType").value("ELDER"));
    }

    private String bearer() {
        return bearerFor(ACCOUNT_ID, PHONE, UserRole.FAMILY_MEMBER);
    }

    private String bearerFor(String id, UserRole role) {
        return bearerFor(id, PHONE, role);
    }

    private String bearerFor(String id, String username, UserRole role) {
        return "Bearer " + tokens.issue(new CustomUserDetails(id, username, role, true, false, null));
    }
}
