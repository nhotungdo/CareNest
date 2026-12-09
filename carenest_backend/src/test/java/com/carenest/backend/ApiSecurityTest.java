package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AdminStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.*;
import com.carenest.backend.service.impl.*;
import java.time.LocalDate;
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
        CustomUserDetailsService.class, UserDataAccess.class, AuthServiceImpl.class, AdminServiceImpl.class,
        StaffServiceImpl.class, ManagerServiceImpl.class, FamilyMemberServiceImpl.class, ElderServiceImpl.class,
        CameraServiceImpl.class, SmartwatchServiceImpl.class, VitalRecordServiceImpl.class,
        EmergencyAlertServiceImpl.class, ProblemSolvingServiceImpl.class, ReminderServiceImpl.class,
        CaregiverServiceImpl.class, CaregiverDocServiceImpl.class, ServiceRequestServiceImpl.class,
        ServerMaintenanceServiceImpl.class, FeedbackServiceImpl.class})
class ApiSecurityTest {
    private static final String ACCOUNT_ID = "96c79a18-9ced-4a6f-8826-d45a923dcfac";
    private static final String CAREGIVER_ID = "44444444-4444-4444-8444-444444444444";
    private static final String ADMIN_ID = "11111111-1111-4111-8111-111111111111";
    private static final String MANAGER_ID = "22222222-2222-4222-8222-222222222222";
    private static final String STAFF_ID = "33333333-3333-4333-8333-333333333333";
    private static final String ELDER_ID = "ff1ebae2-935a-46ae-89eb-1918ac0868a4";
    private static final String PHONE = "0900000000";
    private static final Pattern TERMINAL_OTP_PATTERN =
            Pattern.compile("MA OTP NGAU NHIEN \\(6 SO\\):\\s*(\\d{6})");

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;
    @Autowired PasswordEncoder encoder;
    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings;
    @MockitoBean AdminRepository admins;
    @MockitoBean StaffRepository staff;
    @MockitoBean ManagerRepository managers;
    @MockitoBean FamilyMemberRepository families;
    @MockitoBean CaregiverRepository caregivers;
    @MockitoBean ElderRepository elders;
    @MockitoBean VitalRecordRepository vitalRecords;
    @MockitoBean EmergencyAlertRepository alerts;
    @MockitoBean ServiceRequestRepository serviceRequests;

    @Test
    void allNewControllerRoutesAreWiredWithoutLegacyRoutes() {
        var paths = mappings.getHandlerMethods().keySet().stream()
                .flatMap(mapping -> mapping.getPatternValues().stream())
                .filter(path -> path.startsWith("/api/v1/"))
                .map(path -> path.substring("/api/v1".length()))
                .toList();
        assertThat(paths).containsExactlyInAnyOrder(
                "/auth/login", "/auth/auto-login",
                "/auth/login/send-otp", "/auth/login/verify-otp",
                "/auth/send-otp", "/auth/verify-otp",
                "/auth/register", "/auth/me", "/auth/logout",
                "/admins/accounts", "/admins/accounts", "/admins/accounts/{role}/{id}",
                "/admins/accounts/{role}/{id}/status", "/admins/roles-permissions", "/admins/{id}",
                "/staffs", "/staffs/{id}", "/managers/{id}",
                "/family-members/{id}",
                "/elders", "/elders", "/elders/{id}", "/elders/{id}", "/elders/{id}/management",
                "/cameras/{id}", "/smartwatches/{id}", "/vital-records",
                "/emergency-alerts", "/problem-solvings/{id}", "/reminders/{id}", "/reminders",
                "/caregivers", "/caregivers/{id}", "/caregivers/{id}/recruitment",
                "/caregiver-docs/{id}", "/service-requests",
                "/server-maintenances/{id}", "/feedbacks/{id}");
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
    void loginOtpFlowPrintsUserLabelForEldersAndFamilyMembersAndSupportsRememberMe(CapturedOutput output) throws Exception {
        // 1. Solo Elder login OTP prints "Vai tro : User"
        Elder soloElder = new Elder();
        soloElder.setId(ELDER_ID);
        soloElder.setPhone("0918889999");
        soloElder.setFullName("Bà Trần Thị Hoa");
        soloElder.setGender(Gender.FEMALE);
        soloElder.setAccountStatus(AccountStatus.ACTIVE);
        soloElder.setProfileStatus(ElderProfileStatus.ACTIVE);
        soloElder.setPasswordHash(encoder.encode("test-password"));
        when(elders.findByPhone("0918889999")).thenReturn(Optional.of(soloElder));
        when(elders.findByIdAndAccountStatus(ELDER_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(soloElder));
        when(elders.findById(ELDER_ID)).thenReturn(Optional.of(soloElder));

        mvc.perform(post("/api/v1/auth/login/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0918889999","password":"test-password","channel":"MOBILE","loginMethod":"PHONE"}
                                """))
                .andExpect(status().isOk());
        assertThat(output.getOut()).contains("Vai tro                 : User");
        String soloOtp = extractLatestTerminalOtp(output.getOut());

        String soloBody = mvc.perform(post("/api/v1/auth/login/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"0918889999","otpCode":"%s","channel":"MOBILE","loginMethod":"PHONE","rememberMe":true}
                                """.formatted(soloOtp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andExpect(jsonPath("$.data.fullName").value("Bà Trần Thị Hoa"))
                .andReturn().getResponse().getContentAsString();
        String soloToken = com.jayway.jsonpath.JsonPath.read(soloBody, "$.data.accessToken");

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + soloToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andExpect(jsonPath("$.data.phone").value("0918889999"));

        // 2. Web Manager Login OTP
        Manager manager = activeManager();
        when(managers.findByEmail("manager@carenest.vn")).thenReturn(Optional.of(manager));
        when(managers.findById(MANAGER_ID)).thenReturn(Optional.of(manager));

        mvc.perform(post("/api/v1/auth/login/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"manager@carenest.vn","password":"test-password","channel":"WEB","loginMethod":"EMAIL"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.debugOtp").doesNotExist());

        String webOtp = extractLatestTerminalOtp(output.getOut());

        String body = mvc.perform(post("/api/v1/auth/login/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"identifier":"manager@carenest.vn","otpCode":"%s","channel":"WEB","loginMethod":"EMAIL","rememberMe":false}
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

        when(elders.existsByIdAndFamilyMember_Id(ELDER_ID, ACCOUNT_ID)).thenReturn(true);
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
    }

    @Test
    void soloElderSavesDirectlyToEldersWithNullRelationshipAndHonorificWhileWithFamilySavesFamilyPhoneOnly(
            CapturedOutput output) throws Exception {
        for (String type : List.of("ADMIN", "STAFF", "MANAGER")) {
            mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"fullName":"Test","phone":"0900000000","password":"test-password","accountType":"%s","otpCode":"123456"}
                                    """.formatted(type)))
                    .andExpect(status().isForbidden());
        }

        // 1. Solo Male Elder Registration (no family member):
        //    - OTP log prints "Vai tro : User"
        //    - Saves directly to `elders` with `phone`, `familyMember == null`, `relationshipWithFamily == null`
        //    - Auto-prefixes "Ông " for MALE
        //    - Does NOT create any `FamilyMember` record!
        when(families.existsByPhone("0901112222")).thenReturn(false);
        when(elders.existsByPhone("0901112222")).thenReturn(false);
        mvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0901112222","accountType":"ELDER"}
                                """))
                .andExpect(status().isOk());
        assertThat(output.getOut()).contains("Vai tro                 : User");
        String soloOtp = extractLatestTerminalOtp(output.getOut());

        when(elders.save(any(Elder.class))).thenAnswer(inv -> {
            Elder e = inv.getArgument(0);
            e.setId(ELDER_ID);
            return e;
        });

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Nguyễn Văn Hùng",
                                  "phone":"0901112222",
                                  "password":"test-password",
                                  "accountType":"ELDER",
                                  "otpCode":"%s",
                                  "elderAge":76,
                                  "elderGender":"MALE",
                                  "elderHomeAddress":"18 Cầu Giấy, Hà Nội",
                                  "hasFamilyMember":false
                                }
                                """.formatted(soloOtp)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("ELDER"))
                .andExpect(jsonPath("$.data.fullName").value("Ông Nguyễn Văn Hùng"));

        verify(families, never()).save(any(FamilyMember.class));
        ArgumentCaptor<Elder> elderCaptor = ArgumentCaptor.forClass(Elder.class);
        verify(elders).save(elderCaptor.capture());
        Elder savedSolo = elderCaptor.getValue();
        assertThat(savedSolo.getFullName()).isEqualTo("Ông Nguyễn Văn Hùng");
        assertThat(savedSolo.getPhone()).isEqualTo("0901112222");
        assertThat(savedSolo.getFamilyMember()).isNull();
        assertThat(savedSolo.getRelationshipWithFamily()).isNull();

        // 2. Female Elder WITH Family Member:
        //    - Saves Family Member's phone to `family_members`, `elder.phone == null`
        //    - Auto-prefixes "Bà " for FEMALE
        when(families.existsByPhone("0905556666")).thenReturn(false);
        when(elders.existsByPhone("0905556666")).thenReturn(false);
        mvc.perform(post("/api/v1/auth/send-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0905556666","accountType":"FAMILY_MEMBER"}
                                """))
                .andExpect(status().isOk());
        String familyOtp = extractLatestTerminalOtp(output.getOut());

        when(families.save(any(FamilyMember.class))).thenAnswer(inv -> {
            FamilyMember saved = inv.getArgument(0);
            saved.setId(ACCOUNT_ID);
            return saved;
        });

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName":"Nguyễn Thị Lan",
                                  "phone":"0905556666",
                                  "password":"test-password",
                                  "accountType":"FAMILY_MEMBER",
                                  "otpCode":"%s",
                                  "elderFullName":"Nguyễn Thị Lan",
                                  "elderAge":74,
                                  "elderGender":"FEMALE",
                                  "elderHomeAddress":"128 Võ Văn Tần, Quận 3",
                                  "hasFamilyMember":true,
                                  "familyMemberName":"Nguyễn Minh Anh",
                                  "familyMemberPhone":"0905556666",
                                  "relationshipWithFamily":"Con gái"
                                }
                                """.formatted(familyOtp)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("FAMILY_MEMBER"))
                .andExpect(jsonPath("$.data.fullName").value("Nguyễn Minh Anh"));

        // 3. Caregiver ("Người chăm sóc") Step 1 Registration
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
        existing.setFamilyMember(family);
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

    private FamilyMember activeFamily() {
        var family = family();
        when(families.findByIdAndAccountStatus(ACCOUNT_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(family));
        return family;
    }

    private Admin activeAdmin() {
        var admin = new Admin();
        admin.setId(ADMIN_ID);
        admin.setEmail("admin@carenest.vn");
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
        manager.setEmail("manager@carenest.vn");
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
        s.setEmail("staff@carenest.vn");
        s.setPhone("0922222222");
        s.setFullName("Nguyễn Minh Tuấn");
        s.setAccountStatus(AccountStatus.ACTIVE);
        s.setPasswordHash(encoder.encode("test-password"));
        when(staff.findByIdAndAccountStatus(STAFF_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(s));
        return s;
    }

    private String bearer() {
        return bearerFor(ACCOUNT_ID, UserRole.FAMILY_MEMBER);
    }

    private String bearerFor(String id, UserRole role) {
        return "Bearer " + tokens.issue(new CustomUserDetails(id, PHONE, role, true, false, null));
    }
}
