package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.UserRole;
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
        ServiceRequestServiceImpl.class, ServerMaintenanceServiceImpl.class, FeedbackServiceImpl.class})
class ApiSecurityTest {
    private static final String ACCOUNT_ID = "96c79a18-9ced-4a6f-8826-d45a923dcfac";
    private static final String ELDER_ID = "ff1ebae2-935a-46ae-89eb-1918ac0868a4";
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

    @Test
    void allNewControllerRoutesAreWiredWithoutLegacyRoutes() {
        var paths = mappings.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream())
                .filter(path -> path.startsWith("/api/v1/"))
                .map(path -> path.substring("/api/v1".length()))
                .distinct()
                .toList();
        assertThat(paths).containsExactlyInAnyOrder(
                "/auth/login", "/auth/register", "/admins/{id}",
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
                "/caregivers/{id}", "/caregiver-docs/{id}", "/service-requests",
                "/server-maintenances/{id}", "/feedbacks/{id}");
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
        return "Bearer " + tokens.issue(new CustomUserDetails(ACCOUNT_ID, PHONE, UserRole.FAMILY_MEMBER,
                true, false, null));
    }
}
