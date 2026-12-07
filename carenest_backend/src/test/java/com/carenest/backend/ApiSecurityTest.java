package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.controller.AuthController;
import com.carenest.backend.controller.HealthRecordController;
import com.carenest.backend.controller.NotificationController;
import com.carenest.backend.controller.UserController;
import com.carenest.backend.entity.User;
import com.carenest.backend.enums.FamilyLinkStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.GlobalExceptionHandler;
import com.carenest.backend.repository.FamilyLinkRepository;
import com.carenest.backend.repository.HealthRecordRepository;
import com.carenest.backend.repository.NotificationRepository;
import com.carenest.backend.repository.UserRepository;
import com.carenest.backend.security.ApiAccessDeniedHandler;
import com.carenest.backend.security.ApiAuthenticationEntryPoint;
import com.carenest.backend.security.CustomUserDetailsService;
import com.carenest.backend.security.JwtTokenProvider;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.impl.AuthServiceImpl;
import com.carenest.backend.service.impl.HealthRecordServiceImpl;
import com.carenest.backend.service.impl.NotificationServiceImpl;
import com.carenest.backend.service.impl.UserServiceImpl;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {AuthController.class, UserController.class, HealthRecordController.class,
        NotificationController.class}, properties = {
        "carenest.jwt.secret=dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Q=",
        "carenest.jwt.expiration-ms=900000"
})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, JwtTokenProvider.class,
        ApiAuthenticationEntryPoint.class, ApiAccessDeniedHandler.class, CustomUserDetailsService.class,
        UserDataAccess.class, AuthServiceImpl.class, UserServiceImpl.class, HealthRecordServiceImpl.class,
        NotificationServiceImpl.class})
class ApiSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;
    @Autowired PasswordEncoder encoder;
    @MockitoBean UserRepository users;
    @MockitoBean FamilyLinkRepository familyLinks;
    @MockitoBean HealthRecordRepository healthRecords;
    @MockitoBean NotificationRepository notifications;

    private User relative;

    @BeforeEach
    void setUp() {
        relative = new User();
        relative.setId(10L);
        relative.setRole(UserRole.relative);
        relative.setPhone("0900000000");
        relative.setFullName("Test Relative");
        relative.setPasswordHash(encoder.encode("test-password"));
        relative.setResetPinHash("reset-hash");
        when(users.findById(10L)).thenReturn(Optional.of(relative));
    }

    @Test
    void privateDataRequiresBearerAuthentication() throws Exception {
        mvc.perform(get("/api/v1/health-records"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(healthRecords);
    }

    @Test
    void invalidAndInactiveTokensAreRejected() throws Exception {
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        relative.setIsActive(false);
        mvc.perform(get("/api/v1/users/me").header("Authorization", bearer()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginUsesBcryptAndReturnsToken() throws Exception {
        when(users.findByPhone(relative.getPhone())).thenReturn(Optional.of(relative));
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0900000000","password":"test-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"0900000000","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void currentUserResponseOmitsCredentialFields() throws Exception {
        mvc.perform(get("/api/v1/users/me").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(10))
                .andExpect(jsonPath("$.data.role").value("relative"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.resetPinHash").doesNotExist())
                .andExpect(jsonPath("$.data.resetPinExpiresAt").doesNotExist());
    }

    @Test
    void relativeNeedsAnActiveLinkToReadAnotherUsersHealthData() throws Exception {
        mvc.perform(get("/api/v1/health-records").param("userId", "20").header("Authorization", bearer()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(healthRecords);

        when(familyLinks.existsByElderlyUser_IdAndElderlyUser_RoleAndRelativeUser_IdAndStatus(
                20L, UserRole.elderly, 10L, FamilyLinkStatus.active)).thenReturn(true);
        when(healthRecords.findByUser_IdOrderByRecordedAtDescIdDesc(eq(20L), any())).thenReturn(Page.empty());
        mvc.perform(get("/api/v1/health-records").param("userId", "20").header("Authorization", bearer()))
                .andExpect(status().isOk());
    }

    @Test
    void caregiverNeedsAnImplementedAssignmentPolicyForHealthData() throws Exception {
        relative.setRole(UserRole.caregiver);
        mvc.perform(get("/api/v1/health-records").param("userId", "20").header("Authorization", bearer()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(familyLinks, healthRecords);
    }

    @Test
    void publicRegistrationRejectsAdminAndReportsPendingOperation() throws Exception {
        String body = """
                {"fullName":"New Account","phone":"0900000001","password":"test-password","role":"%s"}
                """;
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted("admin")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body.formatted("relative")))
                .andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void validationAndUnimplementedPrivateWritesHaveExplicitErrors() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.fieldErrors.phone").isNotEmpty())
                .andExpect(jsonPath("$.data.fieldErrors.password").isNotEmpty())
                .andExpect(jsonPath("$.timestamp").isNotEmpty());

        mvc.perform(put("/api/v1/users/me").header("Authorization", bearer()))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/v1/notifications/20/read").header("Authorization", bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Resource not found"));
    }

    private String bearer() {
        return "Bearer " + tokens.issue(10L);
    }
}
