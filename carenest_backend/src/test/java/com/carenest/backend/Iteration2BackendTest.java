package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.controller.EmergencyAlertController;
import com.carenest.backend.controller.VerificationTemplateController;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.EmergencyDispatchLog;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.ProblemSolving;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VerificationQuestionTemplate;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ProblemSolvingStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.VerificationStatus;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.GlobalExceptionHandler;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.*;
import com.carenest.backend.service.impl.AlertStreamServiceImpl;
import com.carenest.backend.service.impl.EmergencyAlertServiceImpl;
import com.carenest.backend.service.impl.MonitoringShiftServiceImpl;
import com.carenest.backend.service.impl.VerificationTemplateServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        VerificationTemplateController.class,
        EmergencyAlertController.class
}, properties = {
        "carenest.jwt.secret=dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Q=",
        "carenest.jwt.expiration-ms=900000"
})
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        JwtTokenProvider.class,
        ApiAuthenticationEntryPoint.class,
        ApiAccessDeniedHandler.class,
        CustomUserDetailsService.class,
        UserDataAccess.class,
        MonitoringShiftServiceImpl.class,
        AlertStreamServiceImpl.class,
        VerificationTemplateServiceImpl.class,
        EmergencyAlertServiceImpl.class
})
class Iteration2BackendTest {
    private static final String MANAGER_ID = "c0000000-0000-0000-0000-000000000001";
    private static final String STAFF1_ID = "b0000000-0000-0000-0000-000000000001";
    private static final String STAFF2_ID = "b0000000-0000-0000-0000-000000000002";
    private static final String FAMILY_ID = "d0000000-0000-0000-0000-000000000001";
    private static final String ELDER1_ID = "e0000000-0000-0000-0000-000000000001";
    private static final String ALERT_ID = "90000000-0000-0000-0000-000000000010";
    private static final String TPL1_ID = "f1000000-0000-0000-0000-000000000001";
    private static final String TPL2_ID = "f1000000-0000-0000-0000-000000000002";
    private static final String PS_ID = "70000000-0000-0000-0000-000000000010";
    private static final String DISPATCH_ID = "60000000-0000-0000-0000-000000000010";

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;
    @Autowired ObjectMapper mapper;

    @MockitoBean AdminRepository admins;
    @MockitoBean SystemConfigRepository systemConfigs;
    @MockitoBean AdminOperationRepository adminOperations;
    @MockitoBean StaffRepository staffs;
    @MockitoBean ManagerRepository managers;
    @MockitoBean FamilyMemberRepository families;
    @MockitoBean CaregiverRepository caregivers;
    @MockitoBean ElderRepository elders;
    @MockitoBean MonitoringShiftRepository shifts;
    @MockitoBean CameraRepository cameras;
    @MockitoBean SmartwatchRepository smartwatches;
    @MockitoBean VitalRecordRepository vitalRecords;
    @MockitoBean EmergencyAlertRepository alerts;
    @MockitoBean ProblemSolvingRepository problemSolvings;
    @MockitoBean VerificationQuestionTemplateRepository verificationTemplates;
    @MockitoBean EmergencyDispatchLogRepository dispatchLogs;

    private Manager manager;
    private Staff staff1;
    private Staff staff2;
    private FamilyMember family;
    private Elder elder1;

    @BeforeEach
    void setUp() {
        manager = new Manager();
        manager.setId(MANAGER_ID);
        manager.setFullName("Le Thu Quan Ly");
        manager.setPhone("0903000333");
        manager.setPasswordHash("$2a$10$dummy");
        manager.setAccountStatus(AccountStatus.ACTIVE);

        staff1 = makeStaff(STAFF1_ID, "Tran Minh Truc", "0902000222");
        staff2 = makeStaff(STAFF2_ID, "Nguyen Thu Ha", "0902000223");

        family = new FamilyMember();
        family.setId(FAMILY_ID);
        family.setFullName("Nguyen Gia Bao");
        family.setPhone("0912345678");
        family.setPasswordHash("$2a$10$dummy");
        family.setAccountStatus(AccountStatus.ACTIVE);

        elder1 = new Elder();
        elder1.setId(ELDER1_ID);
        elder1.setFullName("Nguyen Van An");
        elder1.linkGuardian(family, "Bo ruot", true);
        elder1.setManagedByManager(manager);
        elder1.setAssignedStaff(staff1);
        elder1.setDateOfBirth(LocalDate.of(1950, 3, 15));
        elder1.setGender(Gender.MALE);
        elder1.setRelationshipWithFamily("Bo ruot");
        elder1.setHomeAddress("120 Tran Duy Hung, Cau Giay, Ha Noi");
        elder1.setLocalEmergencyPhone("115");
        elder1.setProfileStatus(ElderProfileStatus.ACTIVE);

        when(managers.findByIdAndAccountStatus(MANAGER_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(manager));
        when(managers.findById(MANAGER_ID)).thenReturn(Optional.of(manager));
        when(staffs.findByIdAndAccountStatus(STAFF1_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(staff1));
        when(staffs.findByIdAndAccountStatus(STAFF2_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(staff2));
        when(staffs.findById(STAFF1_ID)).thenReturn(Optional.of(staff1));
        when(staffs.findById(STAFF2_ID)).thenReturn(Optional.of(staff2));
        when(families.findByIdAndAccountStatus(FAMILY_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(family));
        when(elders.findById(ELDER1_ID)).thenReturn(Optional.of(elder1));
        when(elders.existsByIdAndGuardianId(ELDER1_ID, FAMILY_ID)).thenReturn(true);
    }

    // --- UC-38: Verification Question Templates CRUD, Reorder & RBAC ---

    @Test
    void verificationTemplateCrudReorderAndRbacWork() throws Exception {
        VerificationQuestionTemplate tpl1 = makeTemplate(TPL1_ID, "WATCH_SOS", "Xac minh SOS 1", 1,
                List.of("Bac co bi te nga khong?", "Bac co can goi 115 khong?"));
        VerificationQuestionTemplate tpl2 = makeTemplate(TPL2_ID, "CAMERA_STROKE", "Xac minh Camera", 2,
                List.of("Bac co dau nguc khong?"));

        when(verificationTemplates.findByTriggerSourceAndIsActiveTrueOrderBySortOrderAscCreatedAtAsc("WATCH_SOS"))
                .thenReturn(List.of(tpl1));
        when(verificationTemplates.findAllByOrderBySortOrderAscCreatedAtAsc())
                .thenReturn(List.of(tpl1, tpl2));
        when(verificationTemplates.findById(TPL2_ID)).thenReturn(Optional.of(tpl2));
        when(verificationTemplates.save(any(VerificationQuestionTemplate.class))).thenAnswer(inv -> {
            VerificationQuestionTemplate saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId("f1000000-0000-0000-0000-000000000099");
            }
            return saved;
        });

        // Staff can GET templates, but cannot POST/DELETE
        mvc.perform(get("/api/v1/verification-templates")
                        .param("triggerSource", "WATCH_SOS")
                        .param("activeOnly", "true")
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Xac minh SOS 1"))
                .andExpect(jsonPath("$.data[0].questions[0]").value("Bac co bi te nga khong?"));

        mvc.perform(post("/api/v1/verification-templates")
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"triggerSource":"WATCH_SOS","title":"Staff thu tao","questions":["Cau 1"]}
                                """))
                .andExpect(status().isForbidden());

        // Manager creates template with custom alert situation text -> 201 Created
        mvc.perform(post("/api/v1/verification-templates")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"triggerSource":"Phat hien nga trong phong tam","title":"Mau moi","questions":["Bac co on khong?"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.triggerSource").value("Phat hien nga trong phong tam"))
                .andExpect(jsonPath("$.data.title").value("Mau moi"))
                .andExpect(jsonPath("$.data.sortOrder").value(3));

        // Manager reorders tpl2 UP -> swaps sortOrder globally with tpl1
        mvc.perform(patch("/api/v1/verification-templates/{id}/reorder", TPL2_ID)
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"direction":"UP"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sortOrder").value(1));
        assertThat(tpl1.getSortOrder()).isEqualTo(2);
    }

    // --- UC-17: Confirm 1x via Watch Voice + Duplicate 409 + Watch Reply ---

    @Test
    void voiceVerificationConfirm1xEnforcesSingleSendAndAcceptsWatchReply() throws Exception {
        EmergencyAlert alert = makeAlert(ALERT_ID, AlertStatus.PROCESSING);
        ProblemSolving ps = makeLock(PS_ID, alert, staff1);
        VerificationQuestionTemplate tpl = makeTemplate(TPL1_ID, "WATCH_SOS", "Xac minh SOS", 1,
                List.of("Bac co bi nga khong?", "Bac co can ho tro ngay khong?"));

        when(alerts.findById(ALERT_ID)).thenReturn(Optional.of(alert));
        when(alerts.save(any(EmergencyAlert.class))).thenAnswer(inv -> inv.getArgument(0));
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(ALERT_ID)).thenReturn(Optional.of(ps));
        when(problemSolvings.save(any(ProblemSolving.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verificationTemplates.findById(TPL1_ID)).thenReturn(Optional.of(tpl));

        // 1. Staff1 sends verification 1x -> 200 PENDING
        mvc.perform(post("/api/v1/emergency-alerts/{id}/verify-voice", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"templateId":"%s"}
                                """.formatted(TPL1_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.questions[0]").value("Bac co bi nga khong?"));

        // 2. Staff1 tries to send verification a 2nd time -> 409 Conflict (Confirm 1x rule)
        mvc.perform(post("/api/v1/emergency-alerts/{id}/verify-voice", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"templateId":"%s"}
                                """.formatted(TPL1_ID)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        // 3. Watch / Family polls pending verification -> receives the questions
        when(problemSolvings.findFirstByAlert_Elder_IdAndVerificationStatusOrderByVerificationSentAtDesc(
                ELDER1_ID, VerificationStatus.PENDING)).thenReturn(Optional.of(ps));
        mvc.perform(get("/api/v1/emergency-alerts/watch/pending-verification")
                        .param("elderId", ELDER1_ID)
                        .header("Authorization", bearer(FAMILY_ID, UserRole.FAMILY_MEMBER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alertId").value(ALERT_ID))
                .andExpect(jsonPath("$.data.verificationStatus").value("PENDING"));

        // 4. Watch replies NEED_HELP -> 200 REPLIED_NEED_HELP
        mvc.perform(post("/api/v1/emergency-alerts/{id}/verify-reply", ALERT_ID)
                        .header("Authorization", bearer(FAMILY_ID, UserRole.FAMILY_MEMBER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"outcome":"NEED_HELP","replyText":"Toi bi nga, can goi cap cuu"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("REPLIED_NEED_HELP"))
                .andExpect(jsonPath("$.data.elderConfirmReply").value("Toi bi nga, can goi cap cuu"));
        assertThat(alert.getElderRespondedOnWatch()).isTrue();
    }

    // --- UC-18: Direct Emergency 115 & Contact Guardian ---

    @Test
    void dispatchEmergencyCreatesStructuredLogAndRejectsOtherStaff() throws Exception {
        EmergencyAlert alert = makeAlert(ALERT_ID, AlertStatus.PROCESSING);
        ProblemSolving ps = makeLock(PS_ID, alert, staff1);

        when(alerts.findById(ALERT_ID)).thenReturn(Optional.of(alert));
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(ALERT_ID)).thenReturn(Optional.of(ps));
        when(problemSolvings.save(any(ProblemSolving.class))).thenAnswer(inv -> inv.getArgument(0));
        when(dispatchLogs.save(any(EmergencyDispatchLog.class))).thenAnswer(inv -> {
            EmergencyDispatchLog l = inv.getArgument(0);
            l.setId(DISPATCH_ID);
            return l;
        });

        // Staff2 locked out -> 409 Conflict
        mvc.perform(post("/api/v1/emergency-alerts/{id}/dispatch", ALERT_ID)
                        .header("Authorization", bearer(STAFF2_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dispatchHotline":"115","dispatchUnit":"Tram Cap cuu Cau Giay"}
                                """))
                .andExpect(status().isConflict());

        // Staff1 dispatches 115 -> 201 Created with elder address & guardian snapshot
        mvc.perform(post("/api/v1/emergency-alerts/{id}/dispatch", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "dispatchHotline":"115",
                                  "dispatchUnit":"Trung tam Cap cuu 115 Cau Giay",
                                  "symptomsNote":"Bac nga o phong khach, dau chan trai",
                                  "guardianNotified":true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(DISPATCH_ID))
                .andExpect(jsonPath("$.data.dispatchHotline").value("115"))
                .andExpect(jsonPath("$.data.elderAddressSnapshot").value("120 Tran Duy Hung, Cau Giay, Ha Noi"))
                .andExpect(jsonPath("$.data.guardianName").value("Nguyen Gia Bao"))
                .andExpect(jsonPath("$.data.guardianPhone").value("0912345678"))
                .andExpect(jsonPath("$.data.guardianNotified").value(true));
        assertThat(ps.getEmergencyDispatched()).isTrue();
        assertThat(ps.getFamilyContacted()).isTrue();
        assertThat(ps.getActionTaken()).isEqualTo(ProblemSolvingAction.DISPATCH_AMBULANCE);
    }

    // --- UC-19: False Alarm Mandatory Reason & Remeasure Flag ---

    @Test
    void resolveFalseAlarmRequiresReasonOrNoteAndSavesRemeasureFlag() throws Exception {
        EmergencyAlert alert = makeAlert(ALERT_ID, AlertStatus.PROCESSING);
        ProblemSolving ps = makeLock(PS_ID, alert, staff1);

        when(alerts.findById(ALERT_ID)).thenReturn(Optional.of(alert));
        when(alerts.save(any(EmergencyAlert.class))).thenAnswer(inv -> inv.getArgument(0));
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(ALERT_ID)).thenReturn(Optional.of(ps));
        when(problemSolvings.save(any(ProblemSolving.class))).thenAnswer(inv -> inv.getArgument(0));

        // 1. Missing both falseAlarmReason and resolutionNote -> 400 Bad Request
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/resolve", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"actionTaken":"FALSE_ALARM"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        // 2. Providing falseAlarmReason + remeasureRequested -> 200 RESOLVED
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/resolve", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "actionTaken":"FALSE_ALARM",
                                  "falseAlarmReason":"DEVICE_WEAR_ERROR",
                                  "remeasureRequested":true,
                                  "resolutionNote":"Bac deo dong ho hoi long, da huong dan deo lai"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alertStatus").value("RESOLVED"))
                .andExpect(jsonPath("$.data.latestActionTaken").value("FALSE_ALARM"));
        assertThat(ps.getFalseAlarmReason()).isEqualTo("DEVICE_WEAR_ERROR");
        assertThat(ps.getRemeasureRequested()).isTrue();

        // 3. Double close -> 409 Conflict
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/resolve", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"actionTaken":"FALSE_ALARM","falseAlarmReason":"ACCIDENTAL_PRESS"}
                                """))
                .andExpect(status().isConflict());
    }

    private String bearer(String id, UserRole role) {
        return "Bearer " + tokens.issue(new CustomUserDetails(id, "test", role, true, false, null));
    }

    private Staff makeStaff(String id, String name, String phone) {
        Staff s = new Staff();
        s.setId(id);
        s.setFullName(name);
        s.setPhone(phone);
        s.setWorkShift(WorkShift.MORNING);
        s.setAccountStatus(AccountStatus.ACTIVE);
        s.setIsOnlineOnDuty(true);
        s.setPasswordHash("$2a$10$dummy");
        return s;
    }

    private EmergencyAlert makeAlert(String id, AlertStatus status) {
        EmergencyAlert a = new EmergencyAlert();
        a.setId(id);
        a.setElder(elder1);
        a.setTriggerSource(AlertTriggerSource.WATCH_SOS);
        a.setAlertStatus(status);
        a.setOccurrenceCount(1);
        a.setLastTriggeredAt(LocalDateTime.now());
        a.setAssignedStaff(staff1);
        return a;
    }

    private ProblemSolving makeLock(String id, EmergencyAlert alert, Staff staff) {
        ProblemSolving ps = new ProblemSolving();
        ps.setId(id);
        ps.setAlert(alert);
        ps.setStaff(staff);
        ps.setActionTaken(ProblemSolvingAction.VERIFYING);
        ps.setSolvingStatus(ProblemSolvingStatus.IN_PROGRESS);
        ps.setSolvedAt(LocalDateTime.now());
        return ps;
    }

    private VerificationQuestionTemplate makeTemplate(
            String id, String source, String title, int order, List<String> questions) {
        VerificationQuestionTemplate t = new VerificationQuestionTemplate();
        t.setId(id);
        t.setTriggerSource(source);
        t.setTitle(title);
        t.setQuestionsJson(mapper.valueToTree(questions));
        t.setSortOrder(order);
        t.setIsActive(true);
        return t;
    }
}
