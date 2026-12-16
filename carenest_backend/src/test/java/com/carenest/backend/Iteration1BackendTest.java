package com.carenest.backend;

import com.carenest.backend.config.SecurityConfig;
import com.carenest.backend.controller.EmergencyAlertController;
import com.carenest.backend.controller.MonitoringShiftController;
import com.carenest.backend.controller.StaffController;
import com.carenest.backend.dto.request.CreateStaffRequest;
import com.carenest.backend.dto.request.DutyStatusRequest;
import com.carenest.backend.dto.request.ShiftRequest;
import com.carenest.backend.dto.request.SosTriggerRequest;
import com.carenest.backend.entity.Camera;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.MonitoringShiftElder;
import com.carenest.backend.entity.ProblemSolving;
import com.carenest.backend.entity.Smartwatch;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.CameraStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ProblemSolvingStatus;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.GlobalExceptionHandler;
import com.carenest.backend.repository.*;
import com.carenest.backend.security.*;
import com.carenest.backend.service.EmergencyAlertService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.StaffService;
import com.carenest.backend.service.impl.AlertStreamServiceImpl;
import com.carenest.backend.service.impl.EmergencyAlertServiceImpl;
import com.carenest.backend.service.impl.MonitoringShiftServiceImpl;
import com.carenest.backend.service.impl.StaffServiceImpl;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        StaffController.class,
        MonitoringShiftController.class,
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
        StaffServiceImpl.class,
        MonitoringShiftServiceImpl.class,
        AlertStreamServiceImpl.class,
        EmergencyAlertServiceImpl.class
})
class Iteration1BackendTest {
    private static final String MANAGER_ID = "c0000000-0000-0000-0000-000000000001";
    private static final String STAFF1_ID = "b0000000-0000-0000-0000-000000000001";
    private static final String STAFF2_ID = "b0000000-0000-0000-0000-000000000002";
    private static final String FAMILY_ID = "d0000000-0000-0000-0000-000000000001";
    private static final String ELDER1_ID = "e0000000-0000-0000-0000-000000000001";
    private static final String ELDER2_ID = "e0000000-0000-0000-0000-000000000002";
    private static final String ALERT_ID = "90000000-0000-0000-0000-000000000001";
    private static final String SHIFT_ID = "80000000-0000-0000-0000-000000000001";

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokens;
    @Autowired StaffService staffService;
    @Autowired MonitoringShiftService shiftService;
    @Autowired EmergencyAlertService alertService;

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
    private Elder elder2;

    @BeforeEach
    void setUp() {
        manager = new Manager();
        manager.setId(MANAGER_ID);
        manager.setFullName("Le Thu Quan Ly");
        manager.setPhone("0903000333");
        manager.setPasswordHash("$2a$10$dummy");
        manager.setAccountStatus(AccountStatus.ACTIVE);

        staff1 = makeStaff(STAFF1_ID, "Nguyen Minh Tuan", "0903445112", WorkShift.AFTERNOON, AccountStatus.ACTIVE);
        staff2 = makeStaff(STAFF2_ID, "Tran Thu Ha", "0918776230", WorkShift.NIGHT, AccountStatus.ACTIVE);

        family = new FamilyMember();
        family.setId(FAMILY_ID);
        family.setFullName("Minh Anh");
        family.setPhone("0912345678");
        family.setPasswordHash("$2a$10$dummy");
        family.setAccountStatus(AccountStatus.ACTIVE);

        elder1 = makeElder(ELDER1_ID, "Bac Nguyen Thi Lan", family, manager, staff1);
        elder2 = makeElder(ELDER2_ID, "Ong Le Van Hung", family, manager, staff2);

        when(managers.findByIdAndAccountStatus(MANAGER_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(manager));
        when(staffs.findByIdAndAccountStatus(STAFF1_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(staff1));
        when(staffs.findByIdAndAccountStatus(STAFF2_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(staff2));
        when(families.findByIdAndAccountStatus(FAMILY_ID, AccountStatus.ACTIVE)).thenReturn(Optional.of(family));

        when(staffs.findById(STAFF1_ID)).thenReturn(Optional.of(staff1));
        when(staffs.findById(STAFF2_ID)).thenReturn(Optional.of(staff2));
        when(elders.findById(ELDER1_ID)).thenReturn(Optional.of(elder1));
        when(elders.findById(ELDER2_ID)).thenReturn(Optional.of(elder2));
    }

    // --- UC-37: Staff CRUD & Security ---

    @Test
    void staffCannotListOrCreateStaffs() throws Exception {
        mvc.perform(get("/api/v1/staffs").header("Authorization", bearer(STAFF1_ID, UserRole.STAFF)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/staffs")
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"X","phone":"0911223344","workShift":"MORNING"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerCreatesStaffRejectsDuplicatesAndBlocksLockedDutyToggle() {
        when(staffs.existsByPhone("0911223445")).thenReturn(false);
        when(staffs.save(any(Staff.class))).thenAnswer(inv -> {
            Staff s = inv.getArgument(0);
            if (s.getId() == null) s.setId("b0000000-0000-0000-0000-000000000099");
            return s;
        });

        var actor = new CustomUserDetails(MANAGER_ID, manager.getPhone(), UserRole.MANAGER, true, false, null);
        var created = staffService.create(actor, new CreateStaffRequest(
                "STF-09", "Do Hoang Long", "0911223445", "0988777666", "Secret123", WorkShift.NIGHT,
                "Cum Camera Cau Giay", "So cap cuu dot quy, Dieu phoi 115", 8, "Truc dem khu vuc Cau Giay"));
        assertThat(created.staffCode()).isEqualTo("STF-09");
        assertThat(created.phone()).isEqualTo("0911223445");
        assertThat(created.backupPhone()).isEqualTo("0988777666");
        assertThat(created.monitoringZone()).isEqualTo("Cum Camera Cau Giay");
        assertThat(created.emergencySkills()).contains("115");
        assertThat(created.maxConcurrentElders()).isEqualTo(8);
        assertThat(created.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(created.isOnlineOnDuty()).isFalse();

        when(staffs.existsByPhone("0911223445")).thenReturn(true);
        assertThatThrownBy(() -> staffService.create(actor, new CreateStaffRequest(
                null, "Dup", "0911223445", null, null, WorkShift.MORNING, null, null, null, null)))
                .isInstanceOf(ConflictException.class);

        when(staffs.existsByPhone("0911223446")).thenReturn(false);
        when(staffs.existsByStaffCode("STF-09")).thenReturn(true);
        assertThatThrownBy(() -> staffService.create(actor, new CreateStaffRequest(
                "STF-09", "Dup Code", "0911223446", null, null, WorkShift.MORNING, null, null, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Staff code");

        staff2.setAccountStatus(AccountStatus.LOCKED);
        assertThatThrownBy(() -> staffService.updateDutyStatus(STAFF2_ID, new DutyStatusRequest(true)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("locked");
    }

    // --- UC-37: Shift Planner Overlap & Overnight Validation ---

    @Test
    void shiftPlannerRejectsStaffOverlapAndOvernightOverlapWhileAllowingSharedElders() {
        LocalDate today = LocalDate.now();
        MonitoringShift afternoon = makeShift(SHIFT_ID, staff1, today, WorkShift.AFTERNOON,
                LocalTime.of(14, 0), LocalTime.of(22, 0), ShiftStatus.ACTIVE, elder1);
        MonitoringShift night = makeShift("80000000-0000-0000-0000-000000000002", staff2, today, WorkShift.NIGHT,
                LocalTime.of(22, 0), LocalTime.of(6, 0), ShiftStatus.SCHEDULED, elder2);

        when(shifts.findByShiftDateAndShiftStatusNot(today, ShiftStatus.CANCELLED))
                .thenReturn(List.of(afternoon, night));

        // 1. Same staff overlapping afternoon -> 409 Conflict
        assertThatThrownBy(() -> shiftService.create(new ShiftRequest(
                STAFF1_ID, today, WorkShift.AFTERNOON, LocalTime.of(18, 0), LocalTime.of(23, 0),
                List.of(ELDER2_ID), ShiftStatus.SCHEDULED, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Staff schedule overlap");

        // 2. Same staff overnight overlap (23:00-03:00 overlaps 22:00-06:00) -> 409 Conflict
        assertThatThrownBy(() -> shiftService.create(new ShiftRequest(
                STAFF2_ID, today, WorkShift.NIGHT, LocalTime.of(23, 0), LocalTime.of(3, 0),
                List.of(ELDER1_ID), ShiftStatus.SCHEDULED, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Staff schedule overlap");

        // 3. Different staff assigned to the SAME elder in overlapping window -> ALLOWED (multiple staff monitor 1 elder)
        when(shifts.save(any(MonitoringShift.class))).thenAnswer(inv -> {
            MonitoringShift s = inv.getArgument(0);
            if (s.getId() == null) s.setId("80000000-0000-0000-0000-000000000003");
            return s;
        });
        var sharedSaved = shiftService.create(new ShiftRequest(
                STAFF2_ID, today, WorkShift.AFTERNOON, LocalTime.of(15, 0), LocalTime.of(20, 0),
                List.of(ELDER1_ID), ShiftStatus.SCHEDULED, "Cung giam sat"));
        assertThat(sharedSaved.elderIds()).containsExactly(ELDER1_ID);

        // 4. Non-overlapping morning shift succeeds
        var saved = shiftService.create(new ShiftRequest(
                STAFF1_ID, today, WorkShift.MORNING, LocalTime.of(6, 0), LocalTime.of(14, 0),
                List.of(ELDER1_ID), ShiftStatus.SCHEDULED, "Ca sang"));
        assertThat(saved.elderIds()).containsExactly(ELDER1_ID);

        // 5. Exceeding staff maxConcurrentElders limit -> 409 Conflict
        staff1.setMaxConcurrentElders(1);
        assertThatThrownBy(() -> shiftService.create(new ShiftRequest(
                STAFF1_ID, today, WorkShift.MORNING, LocalTime.of(6, 0), LocalTime.of(14, 0),
                List.of(ELDER1_ID, ELDER2_ID), ShiftStatus.SCHEDULED, "Qua tai")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("max concurrent elders");

        // 6. Past date creation rejected -> 400 Bad Request, future date scheduling succeeds
        staff1.setMaxConcurrentElders(10);
        LocalDate yesterday = today.minusDays(1);
        assertThatThrownBy(() -> shiftService.create(new ShiftRequest(
                STAFF1_ID, yesterday, WorkShift.MORNING, LocalTime.of(7, 0), LocalTime.of(15, 0),
                List.of(ELDER1_ID), ShiftStatus.SCHEDULED, "Ngay cu")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("past date");

        LocalDate tomorrow = today.plusDays(1);
        when(shifts.findByShiftDateAndShiftStatusNot(tomorrow, ShiftStatus.CANCELLED)).thenReturn(List.of());
        var futureSaved = shiftService.create(new ShiftRequest(
                STAFF1_ID, tomorrow, WorkShift.MORNING, LocalTime.of(7, 0), LocalTime.of(15, 0),
                List.of(ELDER1_ID), ShiftStatus.SCHEDULED, "Lich ngay mai"));
        assertThat(futureSaved.shiftDate()).isEqualTo(tomorrow);
    }

    @Test
    void staffReadsOwnAssignedEldersViaHttp() throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 8);
        MonitoringShift shift = makeShift(SHIFT_ID, staff1, today, WorkShift.AFTERNOON,
                LocalTime.of(14, 0), LocalTime.of(22, 0), ShiftStatus.ACTIVE, elder1);
        when(shifts.findByStaff_IdAndShiftStatusIn(eq(STAFF1_ID), any())).thenReturn(List.of(shift));

        mvc.perform(get("/api/v1/staffs/me/elders").header("Authorization", bearer(STAFF1_ID, UserRole.STAFF)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].elderId").value(ELDER1_ID))
                .andExpect(jsonPath("$.data[0].fullName").value("Bac Nguyen Thi Lan"));
    }

    // --- UC-15: SOS Trigger, Auto-Assignment & 120s Deduplication ---

    @Test
    void sosTriggerAutoAssignsStaffAndDeduplicatesWithin120Seconds() {
        LocalDate today = LocalDate.of(2026, 12, 8);
        MonitoringShift covering = makeShift(SHIFT_ID, staff1, today, WorkShift.AFTERNOON,
                LocalTime.of(14, 0), LocalTime.of(22, 0), ShiftStatus.ACTIVE, elder1);
        when(shifts.findCoveringElder(eq(ELDER1_ID), any())).thenReturn(List.of(covering));
        when(cameras.findFirstByElder_Id(ELDER1_ID)).thenReturn(Optional.empty());
        when(smartwatches.findByElder_Id(ELDER1_ID)).thenReturn(Optional.empty());
        when(alerts.findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                eq(ELDER1_ID), eq(AlertTriggerSource.WATCH_SOS), any(), any())).thenReturn(Optional.empty());
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(any())).thenReturn(Optional.empty());

        EmergencyAlert stored = new EmergencyAlert();
        when(alerts.save(any(EmergencyAlert.class))).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            if (a.getId() == null) a.setId(ALERT_ID);
            stored.setId(a.getId());
            stored.setElder(a.getElder());
            stored.setTriggerSource(a.getTriggerSource());
            stored.setSeverity(a.getSeverity());
            stored.setAlertStatus(a.getAlertStatus());
            stored.setAssignedStaff(a.getAssignedStaff());
            stored.setOccurrenceCount(a.getOccurrenceCount());
            stored.setLastTriggeredAt(a.getLastTriggeredAt());
            stored.setIsSimulated(a.getIsSimulated());
            return a;
        });

        var staffActor = new CustomUserDetails(STAFF1_ID, staff1.getPhone(), UserRole.STAFF, true, false, null);
        var first = alertService.triggerSos(staffActor, new SosTriggerRequest(
                ELDER1_ID, AlertTriggerSource.WATCH_SOS, true, false, false, "Simulated SOS"));
        assertThat(first.id()).isEqualTo(ALERT_ID);
        assertThat(first.assignedStaffId()).isEqualTo(STAFF1_ID);
        assertThat(first.occurrenceCount()).isEqualTo(1);
        assertThat(first.deduplicated()).isFalse();
        assertThat(first.isSimulated()).isTrue();

        when(alerts.findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                eq(ELDER1_ID), eq(AlertTriggerSource.WATCH_SOS), any(), any())).thenReturn(Optional.of(stored));

        var second = alertService.triggerSos(staffActor, new SosTriggerRequest(
                ELDER1_ID, AlertTriggerSource.WATCH_SOS, true, false, false, "Repeat SOS"));
        assertThat(second.id()).isEqualTo(ALERT_ID);
        assertThat(second.occurrenceCount()).isEqualTo(2);
        assertThat(second.deduplicated()).isTrue();
    }

    // --- UC-11: Camera Stroke Auto-Linkage & 120s Deduplication ---

    @Test
    void cameraStrokeAutoLinksCameraStaffAndDeduplicatesWithin120Seconds() {
        LocalDate today = LocalDate.of(2026, 12, 8);
        MonitoringShift covering = makeShift(SHIFT_ID, staff1, today, WorkShift.AFTERNOON,
                LocalTime.of(14, 0), LocalTime.of(22, 0), ShiftStatus.ACTIVE, elder1);
        var cam = new com.carenest.backend.entity.Camera();
        cam.setId("cam-uc11-1");
        cam.setElder(elder1);
        cam.setSerialNumber("CAM-AI-001");
        cam.setRoomName("Phòng khách");

        when(shifts.findCoveringElder(eq(ELDER1_ID), any())).thenReturn(List.of(covering));
        when(cameras.findFirstByElder_Id(ELDER1_ID)).thenReturn(Optional.of(cam));
        when(smartwatches.findByElder_Id(ELDER1_ID)).thenReturn(Optional.empty());
        when(alerts.findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                eq(ELDER1_ID), eq(AlertTriggerSource.CAMERA_STROKE), any(), any())).thenReturn(Optional.empty());
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(any())).thenReturn(Optional.empty());

        EmergencyAlert stored = new EmergencyAlert();
        when(alerts.save(any(EmergencyAlert.class))).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            if (a.getId() == null) a.setId("alert-cam-1");
            stored.setId(a.getId());
            stored.setElder(a.getElder());
            stored.setCamera(a.getCamera());
            stored.setTriggerSource(a.getTriggerSource());
            stored.setSeverity(a.getSeverity());
            stored.setAlertStatus(a.getAlertStatus());
            stored.setAssignedStaff(a.getAssignedStaff());
            stored.setOccurrenceCount(a.getOccurrenceCount());
            stored.setLastTriggeredAt(a.getLastTriggeredAt());
            stored.setIsSimulated(a.getIsSimulated());
            return a;
        });

        var staffActor = new CustomUserDetails(STAFF1_ID, staff1.getPhone(), UserRole.STAFF, true, false, null);
        var first = alertService.triggerSos(staffActor, new SosTriggerRequest(
                ELDER1_ID, AlertTriggerSource.CAMERA_STROKE, true, true, false,
                "[CAM-AI-001 · Phòng khách] Staff quan sát Camera: Phát hiện té ngã"));
        assertThat(first.id()).isEqualTo("alert-cam-1");
        assertThat(first.triggerSource()).isEqualTo(AlertTriggerSource.CAMERA_STROKE);
        assertThat(first.assignedStaffId()).isEqualTo(STAFF1_ID);
        assertThat(stored.getCamera()).isSameAs(cam);
        assertThat(first.occurrenceCount()).isEqualTo(1);
        assertThat(first.deduplicated()).isFalse();

        when(alerts.findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                eq(ELDER1_ID), eq(AlertTriggerSource.CAMERA_STROKE), any(), any())).thenReturn(Optional.of(stored));

        var second = alertService.triggerSos(staffActor, new SosTriggerRequest(
                ELDER1_ID, AlertTriggerSource.CAMERA_STROKE, true, true, false, "Repeat Camera Stroke"));
        assertThat(second.id()).isEqualTo("alert-cam-1");
        assertThat(second.occurrenceCount()).isEqualTo(2);
        assertThat(second.deduplicated()).isTrue();
    }

    // --- UC-16: Alert Detail (No RTSP Secret), Acknowledge Lock & Resolve ---

    @Test
    void alertDetailOmitsCameraStreamSecretAndAcknowledgePreventsDoubleClaim() throws Exception {
        EmergencyAlert alert = new EmergencyAlert();
        alert.setId(ALERT_ID);
        alert.setElder(elder1);
        alert.setTriggerSource(AlertTriggerSource.CAMERA_STROKE);
        alert.setAlertStatus(AlertStatus.NEW);
        alert.setOccurrenceCount(1);
        alert.setLastTriggeredAt(LocalDateTime.now());
        alert.setAssignedStaff(staff1);

        Camera cam = new Camera();
        cam.setId("f0000000-0000-0000-0000-000000000001");
        cam.setElder(elder1);
        cam.setSerialNumber("CAM-012");
        cam.setRoomName("Phong khach");
        cam.setStreamRtspOrWebrtcUrl("rtsp://secret-camera-url/live");
        cam.setStatus(CameraStatus.ONLINE);
        alert.setCamera(cam);

        Smartwatch watch = new Smartwatch();
        watch.setId("10000000-0000-0000-0000-000000000001");
        watch.setElder(elder1);
        watch.setBatteryPercent(78);
        watch.setIsConnected(true);
        alert.setSmartwatch(watch);

        VitalRecord vital = new VitalRecord();
        vital.setHeartRate(122);
        vital.setSpo2(90);
        vital.setIsViolated(true);
        vital.setMeasuredAt(LocalDateTime.now());

        when(alerts.findById(ALERT_ID)).thenReturn(Optional.of(alert));
        when(alerts.save(any(EmergencyAlert.class))).thenAnswer(inv -> inv.getArgument(0));
        when(vitalRecords.findFirstByElder_IdOrderByMeasuredAtDesc(ELDER1_ID)).thenReturn(Optional.of(vital));
        when(problemSolvings.findByAlert_IdOrderBySolvedAtDesc(ALERT_ID)).thenReturn(List.of());
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(ALERT_ID)).thenReturn(Optional.empty());

        // 1. Alert detail omits secret RTSP URL
        String detailJson = mvc.perform(get("/api/v1/emergency-alerts/{id}", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.elder.fullName").value("Bac Nguyen Thi Lan"))
                .andExpect(jsonPath("$.data.camera.serialNumber").value("CAM-012"))
                .andExpect(jsonPath("$.data.latestVitals.heartRate").value(122))
                .andReturn().getResponse().getContentAsString();
        assertThat(detailJson).doesNotContain("rtsp://");

        // 2. Staff 1 acknowledges -> 200 PROCESSING
        ProblemSolving lock = new ProblemSolving();
        lock.setId("70000000-0000-0000-0000-000000000001");
        lock.setAlert(alert);
        lock.setStaff(staff1);
        lock.setActionTaken(ProblemSolvingAction.VERIFYING);
        lock.setSolvingStatus(ProblemSolvingStatus.IN_PROGRESS);
        when(problemSolvings.save(any(ProblemSolving.class))).thenReturn(lock);

        mvc.perform(patch("/api/v1/emergency-alerts/{id}/acknowledge", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alertStatus").value("PROCESSING"))
                .andExpect(jsonPath("$.data.acknowledgedByStaffId").value(STAFF1_ID));

        // 3. Staff 2 tries to double-claim or resolve -> 409 Conflict
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(ALERT_ID)).thenReturn(Optional.of(lock));
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/acknowledge", ALERT_ID)
                        .header("Authorization", bearer(STAFF2_ID, UserRole.STAFF)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/resolve", ALERT_ID)
                        .header("Authorization", bearer(STAFF2_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"actionTaken":"FALSE_ALARM","resolutionNote":"Staff 2 thu dong"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false));

        // 4. Staff 1 resolves as FALSE_ALARM -> 200 RESOLVED with latestActionTaken=FALSE_ALARM
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/resolve", ALERT_ID)
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"actionTaken":"FALSE_ALARM","familyContacted":true,"resolutionNote":"Bac on dinh"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.alertStatus").value("RESOLVED"))
                .andExpect(jsonPath("$.data.latestActionTaken").value("FALSE_ALARM"));
    }

    @Test
    void sosHttpReturns201ForNewAnd200ForDeduplicatedAndStreamRequiresStaffOrManager() throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 8);
        MonitoringShift covering = makeShift(SHIFT_ID, staff1, today, WorkShift.AFTERNOON,
                LocalTime.of(14, 0), LocalTime.of(22, 0), ShiftStatus.ACTIVE, elder1);
        when(shifts.findCoveringElder(eq(ELDER1_ID), any())).thenReturn(List.of(covering));
        when(cameras.findFirstByElder_Id(ELDER1_ID)).thenReturn(Optional.empty());
        when(smartwatches.findByElder_Id(ELDER1_ID)).thenReturn(Optional.empty());
        when(problemSolvings.findFirstByAlert_IdOrderBySolvedAtDesc(any())).thenReturn(Optional.empty());

        EmergencyAlert stored = new EmergencyAlert();
        when(alerts.save(any(EmergencyAlert.class))).thenAnswer(inv -> {
            EmergencyAlert a = inv.getArgument(0);
            if (a.getId() == null) a.setId(ALERT_ID);
            stored.setId(a.getId());
            stored.setElder(a.getElder());
            stored.setTriggerSource(a.getTriggerSource());
            stored.setSeverity(a.getSeverity());
            stored.setAlertStatus(a.getAlertStatus());
            stored.setAssignedStaff(a.getAssignedStaff());
            stored.setOccurrenceCount(a.getOccurrenceCount());
            stored.setLastTriggeredAt(a.getLastTriggeredAt());
            stored.setIsSimulated(a.getIsSimulated());
            return a;
        });

        when(alerts.findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                eq(ELDER1_ID), eq(AlertTriggerSource.WATCH_SOS), any(), any())).thenReturn(Optional.empty());

        mvc.perform(post("/api/v1/emergency-alerts/sos")
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderId":"%s","triggerSource":"WATCH_SOS","isSimulated":true}
                                """.formatted(ELDER1_ID)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.deduplicated").value(false))
                .andExpect(jsonPath("$.data.occurrenceCount").value(1));

        when(alerts.findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
                eq(ELDER1_ID), eq(AlertTriggerSource.WATCH_SOS), any(), any())).thenReturn(Optional.of(stored));

        mvc.perform(post("/api/v1/emergency-alerts/sos")
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"elderId":"%s","triggerSource":"WATCH_SOS","isSimulated":true}
                                """.formatted(ELDER1_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deduplicated").value(true))
                .andExpect(jsonPath("$.data.occurrenceCount").value(2));

        // SSE stream requires valid bearer token
        mvc.perform(get("/api/v1/emergency-alerts/stream"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/emergency-alerts/stream")
                        .header("Authorization", bearer(STAFF1_ID, UserRole.STAFF)))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted());
    }

    @Test
    void familyCannotSubscribeToSseStreamOrAcknowledge() throws Exception {
        mvc.perform(get("/api/v1/emergency-alerts/stream")
                        .header("Authorization", bearer(FAMILY_ID, UserRole.FAMILY_MEMBER)))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/emergency-alerts/{id}/acknowledge", ALERT_ID)
                        .header("Authorization", bearer(FAMILY_ID, UserRole.FAMILY_MEMBER)))
                .andExpect(status().isForbidden());
    }

    private String bearer(String id, UserRole role) {
        return "Bearer " + tokens.issue(new CustomUserDetails(id, "test", role, true, false, null));
    }

    private Staff makeStaff(String id, String name, String phone, WorkShift shift, AccountStatus status) {
        Staff s = new Staff();
        s.setId(id);
        s.setFullName(name);
        s.setPhone(phone);
        s.setWorkShift(shift);
        s.setAccountStatus(status);
        s.setIsOnlineOnDuty(true);
        s.setPasswordHash("$2a$10$dummy");
        return s;
    }

    private Elder makeElder(String id, String name, FamilyMember fam, Manager mgr, Staff stf) {
        Elder e = new Elder();
        e.setId(id);
        e.setFullName(name);
        e.linkGuardian(fam, "Me ruot", true);
        e.setManagedByManager(mgr);
        e.setAssignedStaff(stf);
        e.setDateOfBirth(LocalDate.of(1955, 5, 10));
        e.setGender(Gender.FEMALE);
        e.setRelationshipWithFamily("Me ruot");
        e.setHomeAddress("124 Nguyen Trai, Q.1");
        e.setProfileStatus(ElderProfileStatus.ACTIVE);
        return e;
    }

    private MonitoringShift makeShift(
            String id, Staff staff, LocalDate date, WorkShift workShift,
            LocalTime start, LocalTime end, ShiftStatus status, Elder... elderArr) {
        MonitoringShift sh = new MonitoringShift();
        sh.setId(id);
        sh.setStaff(staff);
        sh.setShiftDate(date);
        sh.setWorkShift(workShift);
        sh.setShiftStart(start);
        sh.setShiftEnd(end);
        sh.setShiftStatus(status);
        for (Elder e : elderArr) {
            MonitoringShiftElder link = new MonitoringShiftElder();
            link.setShift(sh);
            link.setElder(e);
            sh.getShiftElders().add(link);
        }
        return sh;
    }
}
