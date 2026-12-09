package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.entity.*;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AdminStatus;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackSenderType;
import com.carenest.backend.enums.FeedbackStatus;
import com.carenest.backend.enums.MaintenanceStatus;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ServerModule;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.integration.gemini.GeminiClient;
import com.carenest.backend.integration.googlecloud.GoogleCloudSpeechClient;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.*;
import com.carenest.backend.service.impl.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(properties = {
        "carenest.jwt.secret=dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Q=",
        "carenest.jwt.expiration-ms=900000"
})
@Import({SecurityConfig.class, JwtTokenProvider.class, ApiAuthenticationEntryPoint.class, ApiAccessDeniedHandler.class,
        CustomUserDetailsService.class, UserDataAccess.class, AuthServiceImpl.class, AdminServiceImpl.class,
        StaffServiceImpl.class, MonitoringShiftServiceImpl.class, ManagerServiceImpl.class, FamilyMemberServiceImpl.class,
        ElderServiceImpl.class, CameraServiceImpl.class, SmartwatchServiceImpl.class, VitalRecordServiceImpl.class,
        AlertStreamServiceImpl.class, EmergencyAlertServiceImpl.class, ProblemSolvingServiceImpl.class,
        VerificationTemplateServiceImpl.class, ShiftHandoverServiceImpl.class,
        ReminderServiceImpl.class, CaregiverServiceImpl.class, CaregiverDocServiceImpl.class,
        ServiceRequestServiceImpl.class, ServerMaintenanceServiceImpl.class, FeedbackServiceImpl.class,
        CompanionServiceImpl.class, AdminAiConfigServiceImpl.class})
class ApiSecurityTest {
    private static final String ACCOUNT_ID = "96c79a18-9ced-4a6f-8826-d45a923dcfac";
    private static final String ELDER_ID = "ff1ebae2-935a-46ae-89eb-1918ac0868a4";
    private static final String SESSION_ID = "aa1ebae2-935a-46ae-89eb-1918ac0868a4";
    private static final String TEMPLATE_ID = "40000000-0000-0000-0000-000000000001";
    private static final String VOICE_ID = "50000000-0000-0000-0000-000000000001";
    private static final String PHONE = "0900000000";

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;
    @Autowired PasswordEncoder encoder;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    @MockitoBean AdminRepository admins;
    @MockitoBean StaffRepository staff;
    @MockitoBean MonitoringShiftRepository monitoringShifts;
    @MockitoBean ShiftHandoverRepository shiftHandovers;
    @MockitoBean ManagerRepository managers;
    @MockitoBean FamilyMemberRepository families;
    @MockitoBean CaregiverRepository caregivers;
    @MockitoBean ElderRepository elders;
    @MockitoBean CameraRepository cameras;
    @MockitoBean SmartwatchRepository smartwatches;
    @MockitoBean VitalRecordRepository vitalRecords;
    @MockitoBean EmergencyAlertRepository alerts;
    @MockitoBean ProblemSolvingRepository problemSolvings;
    @MockitoBean VerificationQuestionTemplateRepository verificationTemplates;
    @MockitoBean EmergencyDispatchLogRepository dispatchLogs;
    @MockitoBean ServiceRequestRepository serviceRequests;
    @MockitoBean FeedbackRepository feedbacks;
    @MockitoBean ServerMaintenanceRepository serverMaintenances;
    @MockitoBean AiVoiceProfileRepository voiceProfiles;
    @MockitoBean AiPromptTemplateRepository promptTemplates;
    @MockitoBean AiCompanionSettingRepository companionSettings;
    @MockitoBean AiCompanionSessionRepository companionSessions;
    @MockitoBean AiConversationTurnRepository conversationTurns;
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
                "/auth/login", "/auth/register",
                "/admins/accounts", "/admins/accounts/{accountType}/{id}/status", "/admins/{id}",
                "/staffs", "/staffs/me/elders", "/staffs/{id}", "/staffs/{id}/duty-status", "/staffs/{id}/account-status",
                "/shifts", "/shifts/{id}",
                "/shift-handovers", "/shift-handovers/briefing", "/shift-handovers/{id}/acknowledge",
                "/verification-templates", "/verification-templates/{id}",
                "/verification-templates/{id}/reorder", "/verification-templates/{id}/toggle",
                "/managers/{id}", "/family-members/{id}", "/elders",
                "/cameras", "/cameras/{id}", "/cameras/{id}/status",
                "/smartwatches", "/smartwatches/{id}", "/smartwatches/{id}/status", "/smartwatches/{id}/thresholds",
                "/vital-records", "/vital-records/sync",
                "/emergency-alerts", "/emergency-alerts/stream",
                "/emergency-alerts/watch/pending-verification", "/emergency-alerts/{id}",
                "/emergency-alerts/sos", "/emergency-alerts/{id}/acknowledge",
                "/emergency-alerts/{id}/verify-voice", "/emergency-alerts/{id}/verify-reply",
                "/emergency-alerts/{id}/dispatch", "/emergency-alerts/{id}/resolve",
                "/problem-solvings/{id}", "/reminders/{id}", "/reminders",
                "/caregivers", "/caregivers/{id}", "/caregivers/{id}/recruitment",
                "/caregiver-docs/{id}", "/service-requests",
                "/server-maintenances", "/server-maintenances/{id}",
                "/feedbacks", "/feedbacks/{id}/acknowledge", "/feedbacks/{id}",
                "/companion/elders/{elderId}/options",
                "/companion/elders/{elderId}/settings",
                "/companion/elders/{elderId}/settings/preview",
                "/companion/elders/{elderId}/sessions",
                "/watch/companion/bootstrap",
                "/watch/companion/sessions",
                "/watch/companion/sessions/{sessionId}/turns/voice",
                "/watch/companion/sessions/{sessionId}/end",
                "/admin/ai/voices",
                "/admin/ai/prompts",
                "/admin/ai/prompts/{id}");
    }

    @Test
    void loginUsesTheSelectedAccountTableAndIssuesTypedUuidToken() throws Exception {
        FamilyMember family = family();
        when(families.findByPhone(PHONE)).thenReturn(List.of(family));
        String body = mvc.perform(login(PHONE, "test-password", "FAMILY_MEMBER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        String token = com.jayway.jsonpath.JsonPath.read(body, "$.data.accessToken");
        assertThat(tokens.identity(token)).isEqualTo(new JwtTokenProvider.AccountIdentity(ACCOUNT_ID, UserRole.FAMILY_MEMBER));

        mvc.perform(login(PHONE, "test-password", "CAREGIVER")).andExpect(status().isUnauthorized());
        verifyNoInteractions(admins, staff, managers);
    }

    @Test
    void lockedAccountsAndAmbiguousIdentifiersAreRejected() throws Exception {
        FamilyMember family = family();
        family.setAccountStatus(AccountStatus.LOCKED);
        when(families.findByPhone(PHONE)).thenReturn(List.of(family));
        mvc.perform(login(PHONE, "test-password", "FAMILY_MEMBER")).andExpect(status().isUnauthorized());

        family.setAccountStatus(AccountStatus.ACTIVE);
        when(families.findByPhone(PHONE)).thenReturn(List.of(family, new FamilyMember()));
        mvc.perform(login(PHONE, "test-password", "FAMILY_MEMBER")).andExpect(status().isUnauthorized());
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
    void familyNeedsOwnershipAndAValidUuidToReadVitalRecords() throws Exception {
        activeFamily();
        mvc.perform(get("/api/v1/vital-records").param("elderId", "123").header("Authorization", bearer()))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/v1/vital-records").param("elderId", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(vitalRecords);

        when(elders.existsByIdAndFamilyMember_Id(ELDER_ID, ACCOUNT_ID)).thenReturn(true);
        when(vitalRecords.findByElder_IdAndSmartwatch_Elder_IdOrderByMeasuredAtDesc(eq(ELDER_ID), eq(ELDER_ID), any()))
                .thenReturn(Page.empty());
        mvc.perform(get("/api/v1/vital-records").param("elderId", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray());
    }

    @Test
    void profileOmitsSecretsAndRejectsOtherAccounts() throws Exception {
        FamilyMember family = activeFamily();
        family.setMobilePushToken("private-token");
        when(families.findById(ACCOUNT_ID)).thenReturn(Optional.of(family));
        mvc.perform(get("/api/v1/family-members/{id}", ACCOUNT_ID).header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(ACCOUNT_ID))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.mobilePushToken").doesNotExist());

        mvc.perform(get("/api/v1/family-members/{id}", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isForbidden());

        var otherElder = new Elder();
        otherElder.setId(ELDER_ID);
        var otherCamera = new Camera();
        otherCamera.setId(ELDER_ID);
        otherCamera.setElder(otherElder);
        when(cameras.findById(ELDER_ID)).thenReturn(Optional.of(otherCamera));
        mvc.perform(get("/api/v1/cameras/{id}", ELDER_ID).header("Authorization", bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void privilegedRegistrationIsDeniedAndFamilyRegistrationIsPending() throws Exception {
        for (String type : List.of("ADMIN", "STAFF", "MANAGER", "FAMILY_MEMBER", "CAREGIVER")) {
            int expected = type.equals("FAMILY_MEMBER") || type.equals("CAREGIVER") ? 501 : 403;
            mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"fullName":"Test","phone":"0900000000","password":"test-password","accountType":"%s"}
                                    """.formatted(type)))
                    .andExpect(status().is(expected))
                    .andExpect(jsonPath("$.success").value(false));
        }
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
    void companionSettingsAndWatchTurnsRequireOwnershipAndEscalateDistress() throws Exception {
        activeFamily();
        mvc.perform(get("/api/v1/companion/elders/{elderId}/settings", ELDER_ID))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/companion/elders/{elderId}/settings", ELDER_ID)
                        .header("Authorization", bearer()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/admin/ai/prompts").header("Authorization", bearer()))
                .andExpect(status().isForbidden());

        when(elders.existsByIdAndFamilyMember_Id(ELDER_ID, ACCOUNT_ID)).thenReturn(true);
        var setting = new AiCompanionSetting();
        setting.setId("30000000-0000-0000-0000-000000000001");
        setting.setElderId(ELDER_ID);
        setting.setPromptTemplateId(TEMPLATE_ID);
        setting.setVoiceProfileId(VOICE_ID);
        when(companionSettings.findByElderId(ELDER_ID)).thenReturn(Optional.of(setting));

        mvc.perform(get("/api/v1/companion/elders/{elderId}/settings", ELDER_ID)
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
                        .param("textOverride", "Tôi khó chịu")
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
        adminAccount.setUsername("sysadmin");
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
        family.setPasswordHash(encoder.encode("test-password"));
        return family;
    }

    private FamilyMember activeFamily() {
        var family = family();
        when(families.findByIdAndAccountStatus(ACCOUNT_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(family));
        return family;
    }

    private String bearer() {
        return bearerFor(ACCOUNT_ID, PHONE, UserRole.FAMILY_MEMBER);
    }

    private String bearerFor(String id, String username, UserRole role) {
        return "Bearer " + tokens.issue(new CustomUserDetails(id, username, role, true, false, null));
    }
}
