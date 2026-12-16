package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.controller.ShiftHandoverController;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.ShiftHandover;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.CameraStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.HandoverStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.GlobalExceptionHandler;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.*;
import com.carenest.backend.service.impl.ShiftHandoverServiceImpl;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ShiftHandoverController.class, properties = {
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
        ShiftHandoverServiceImpl.class
})
class ShiftHandoverBackendTest {
    private static final String MANAGER_ID = "c0000000-0000-0000-0000-000000000001";
    private static final String STAFF1_ID = "b0000000-0000-0000-0000-000000000001";
    private static final String STAFF2_ID = "b0000000-0000-0000-0000-000000000002";
    private static final String FAMILY_ID = "d0000000-0000-0000-0000-000000000001";
    private static final String ELDER_ID = "e0000000-0000-0000-0000-000000000001";
    private static final String HANDOVER_ID = "50000000-0000-0000-0000-000000000001";

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;

    @MockitoBean AdminRepository admins;
    @MockitoBean SystemConfigRepository systemConfigs;
    @MockitoBean AdminOperationRepository adminOperations;
    @MockitoBean StaffRepository staffs;
    @MockitoBean ManagerRepository managers;
    @MockitoBean FamilyMemberRepository families;
    @MockitoBean CaregiverRepository caregivers;
    @MockitoBean ElderRepository elders;
    @MockitoBean MonitoringShiftRepository shifts;
    @MockitoBean ShiftHandoverRepository handovers;
    @MockitoBean EmergencyAlertRepository alerts;
    @MockitoBean ProblemSolvingRepository problemSolvings;
    @MockitoBean EmergencyDispatchLogRepository dispatchLogs;
    @MockitoBean CameraRepository cameras;
    @MockitoBean SmartwatchRepository smartwatches;
    @MockitoBean VitalRecordRepository vitalRecords;

    private Staff staff1;
    private Staff staff2;
    private Manager manager;
    private Elder elder;

    @BeforeEach
    void setUp() {
        manager = new Manager();
        manager.setId(MANAGER_ID);
        manager.setFullName("Le Thu Quan Ly");
        manager.setPhone("0903000333");
        manager.setPasswordHash("$2a$10$dummy");
        manager.setAccountStatus(AccountStatus.ACTIVE);

        staff1 = makeStaff(STAFF1_ID, "STF-01", "Tran Minh Truc", "0902000222");
        staff2 = makeStaff(STAFF2_ID, "STF-02", "Nguyen Thu Ha", "0902000223");

        FamilyMember guardian = new FamilyMember();
        guardian.setId(FAMILY_ID);
        guardian.setFullName("Nguyen Quoc Hung");
        guardian.setPhone("0912345678");
        guardian.setPasswordHash("$2a$10$dummy");
        guardian.setAccountStatus(AccountStatus.ACTIVE);

        elder = new Elder();
        elder.setId(ELDER_ID);
        elder.setFullName("Nguyen Van An");
        elder.linkGuardian(guardian, "Bo ruot", true);
        elder.setHomeAddress("18 Cau Giay, Ha Noi");
        elder.setDateOfBirth(LocalDate.of(1948, 5, 15));
        elder.setGender(Gender.MALE);
        elder.setRelationshipWithFamily("Bo ruot");
        elder.setProfileStatus(ElderProfileStatus.ACTIVE);

        when(managers.findByIdAndAccountStatus(MANAGER_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(manager));
        when(staffs.findByIdAndAccountStatus(STAFF1_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(staff1));
        when(staffs.findByIdAndAccountStatus(STAFF2_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(staff2));
        when(staffs.findById(STAFF1_ID)).thenReturn(Optional.of(staff1));
        when(staffs.findById(STAFF2_ID)).thenReturn(Optional.of(staff2));
        when(families.findByIdAndAccountStatus(FAMILY_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(guardian));
    }

    @Test
    void briefingAggregatesOpenAlertsDeviceHealthAndHandoverWorkflow() throws Exception {
        LocalDate today = LocalDate.now();
        EmergencyAlert openAlert = new EmergencyAlert();
        openAlert.setId("90000000-0000-0000-0000-000000000020");
        openAlert.setElder(elder);
        openAlert.setTriggerSource(AlertTriggerSource.WATCH_SOS);
        openAlert.setAlertStatus(AlertStatus.NEW);
        openAlert.setOccurrenceCount(1);
        openAlert.setLastTriggeredAt(LocalDateTime.now());

        Camera cam = new Camera();
        cam.setSerialNumber("CAM-AI-HN-001");
        cam.setRoomName("Phong khach");
        cam.setStatus(CameraStatus.OFFLINE);

        Smartwatch watch = new Smartwatch();
        watch.setBatteryPercent(18);
        watch.setIsConnected(true);

        VitalRecord vital = new VitalRecord();
        vital.setHeartRate(118);
        vital.setSpo2(92);
        vital.setIsViolated(true);

        when(alerts.findByAlertStatusInOrderByLastTriggeredAtDesc(any())).thenReturn(List.of(openAlert));
        when(alerts.findByCreatedAtBetweenOrderByLastTriggeredAtDesc(any(), any())).thenReturn(List.of(openAlert));
        when(dispatchLogs.findByDispatchedAtBetweenOrderByDispatchedAtDesc(any(), any())).thenReturn(List.of());
        when(problemSolvings.findByRemeasureRequestedTrueAndSolvedAtBetweenOrderBySolvedAtDesc(any(), any()))
                .thenReturn(List.of());
        when(shifts.findByShiftDateAndShiftStatusNot(any(), any())).thenReturn(List.of());
        when(elders.findAll()).thenReturn(List.of(elder));
        when(cameras.findFirstByElder_Id(ELDER_ID)).thenReturn(Optional.of(cam));
        when(smartwatches.findByElder_Id(ELDER_ID)).thenReturn(Optional.of(watch));
        when(vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(ELDER_ID)).thenReturn(Optional.of(vital));
        when(handovers.findByShiftDateOrderByCreatedAtDesc(today)).thenReturn(List.of());

        // 1. Briefing endpoint returns real aggregated KPIs & elder health for Staff and Manager
        mvc.perform(get("/api/v1/shift-handovers/briefing")
                        .param("date", today.toString())
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kpi.openAlertsCount").value(1))
                .andExpect(jsonPath("$.data.kpi.deviceAttentionCount").value(1))
                .andExpect(jsonPath("$.data.openAlerts[0].elderFullName").value("Nguyen Van An"))
                .andExpect(jsonPath("$.data.elderHealthList[0].needsAttention").value(true))
                .andExpect(jsonPath("$.data.elderHealthList[0].watchBatteryPercent").value(18));

        // Family cannot read briefing -> 403
        mvc.perform(get("/api/v1/shift-handovers/briefing")
                        .header("Authorization", bearer(FAMILY_ID, UserRole.FAMILY_MEMBER)))
                .andExpect(status().isForbidden());

        // Manager cannot access shift-handovers -> 403
        mvc.perform(get("/api/v1/shift-handovers/briefing")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/shift-handovers")
                        .header("Authorization", bearer(MANAGER_ID, UserRole.MANAGER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shiftDate":"%s","workShift":"MORNING","summaryNote":"Manager thu tao"}
                                """.formatted(today)))
                .andExpect(status().isForbidden());

        // 2. Staff1 creates handover -> 201 Created
        ShiftHandover stored = new ShiftHandover();
        when(handovers.save(any(ShiftHandover.class))).thenAnswer(inv -> {
            ShiftHandover h = inv.getArgument(0);
            if (h.getId() == null) h.setId(HANDOVER_ID);
            stored.setId(h.getId());
            stored.setShiftDate(h.getShiftDate());
            stored.setWorkShift(h.getWorkShift());
            stored.setHandedOverByStaff(h.getHandedOverByStaff());
            stored.setReceivedByStaff(h.getReceivedByStaff());
            stored.setHandoverStatus(h.getHandoverStatus());
            stored.setOpenAlertsSnapshot(h.getOpenAlertsSnapshot());
            stored.setDispatched115Snapshot(h.getDispatched115Snapshot());
            stored.setSummaryNote(h.getSummaryNote());
            stored.setChecklistJson(h.getChecklistJson());
            return h;
        });

        mvc.perform(post("/api/v1/shift-handovers")
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shiftDate":"%s",
                                  "workShift":"MORNING",
                                  "summaryNote":"Ca sang on dinh, con 1 SOS cua bac An can theo sat.",
                                  "urgentCasesNote":"Bac Nguyen Van An pin dong ho 18%%",
                                  "checklist":[{"label":"Da kiem tra hang doi SOS","checked":true}]
                                }
                                """.formatted(today)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(HANDOVER_ID))
                .andExpect(jsonPath("$.data.handoverStatus").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.openAlertsSnapshot").value(1));

        // 3. Staff1 cannot acknowledge own handover -> 409 Conflict
        when(handovers.findById(HANDOVER_ID)).thenReturn(Optional.of(stored));
        mvc.perform(patch("/api/v1/shift-handovers/{id}/acknowledge", HANDOVER_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF)))
                .andExpect(status().isConflict());

        // 4. Staff2 acknowledges handover -> 200 ACKNOWLEDGED
        mvc.perform(patch("/api/v1/shift-handovers/{id}/acknowledge", HANDOVER_ID)
                        .header("Authorization", bearer(STAFF2_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"receiverNote":"Da nhan ca chieu va tiep quan bac An."}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.handoverStatus").value("ACKNOWLEDGED"))
                .andExpect(jsonPath("$.data.receivedByStaffName").value("Nguyen Thu Ha"));

        // 5. Duplicate acknowledge -> 409 Conflict
        stored.setHandoverStatus(HandoverStatus.ACKNOWLEDGED);
        mvc.perform(patch("/api/v1/shift-handovers/{id}/acknowledge", HANDOVER_ID)
                        .header("Authorization", bearer(STAFF2_ID, UserRole.STAFF)))
                .andExpect(status().isConflict());
    }

    private String bearer(String id, UserRole role) {
        return "Bearer " + tokens.issue(new CustomUserDetails(id, "test", role, true, false, null));
    }

    private Staff makeStaff(String id, String code, String name, String phone) {
        Staff s = new Staff();
        s.setId(id);
        s.setStaffCode(code);
        s.setFullName(name);
        s.setPhone(phone);
        s.setWorkShift(WorkShift.MORNING);
        s.setAccountStatus(AccountStatus.ACTIVE);
        s.setIsOnlineOnDuty(true);
        s.setPasswordHash("$2a$10$dummy");
        return s;
    }
}
