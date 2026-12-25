package com.carenest.backend;

import com.carenest.backend.dto.request.ResolveAlertRequest;
import com.carenest.backend.dto.request.SosTriggerRequest;
import com.carenest.backend.dto.request.StaffAttendanceActionRequest;
import com.carenest.backend.dto.response.EmergencyAlertDetailResponse;
import com.carenest.backend.dto.response.StaffAttendanceResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.ProblemSolving;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.entity.StaffAttendanceLog;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.AttendanceStatus;
import com.carenest.backend.enums.ProblemSolvingAction;
import com.carenest.backend.enums.ProblemSolvingStatus;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.VerificationStatus;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.EmergencyDispatchLogRepository;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.ProblemSolvingRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffAttendanceLogRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VerificationQuestionTemplateRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.MonitoringShiftService;
import com.carenest.backend.service.impl.EmergencyAlertServiceImpl;
import com.carenest.backend.service.impl.StaffAttendanceServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffAttendanceAndAlertResolutionTest {
    private static final String STAFF_ID = "11111111-1111-1111-1111-111111111111";
    private static final String ELDER_ID = "22222222-2222-2222-2222-222222222222";
    private static final String ALERT_ID = "33333333-3333-3333-3333-333333333333";
    private static final String SHIFT_ID = "44444444-4444-4444-4444-444444444444";

    @Mock private EmergencyAlertRepository alertRepo;
    @Mock private ElderRepository elderRepo;
    @Mock private StaffRepository staffRepo;
    @Mock private SmartwatchRepository smartwatchRepo;
    @Mock private VitalRecordRepository vitalRepo;
    @Mock private ProblemSolvingRepository psRepo;
    @Mock private VerificationQuestionTemplateRepository templateRepo;
    @Mock private EmergencyDispatchLogRepository dispatchRepo;
    @Mock private UserDataAccess access;
    @Mock private MonitoringShiftService shiftService;
    @Mock private AlertStreamService streamService;

    @Mock private StaffAttendanceLogRepository attendanceRepo;
    @Mock private MonitoringShiftRepository shiftRepo;

    private EmergencyAlertServiceImpl alertService;
    private StaffAttendanceServiceImpl attendanceService;

    private CustomUserDetails staffActor;
    private Staff staff;
    private Elder elder;

    @BeforeEach
    void setUp() {
        alertService = new EmergencyAlertServiceImpl(
                alertRepo, elderRepo, staffRepo, smartwatchRepo, vitalRepo,
                psRepo, templateRepo, dispatchRepo, access, shiftService, streamService, new ObjectMapper());
        attendanceService = new StaffAttendanceServiceImpl(attendanceRepo, staffRepo, shiftRepo);

        staffActor = new CustomUserDetails(STAFF_ID, "0901112222", UserRole.STAFF, true, false, null, "Trần Minh Trực");

        staff = new Staff();
        staff.setId(STAFF_ID);
        staff.setStaffCode("STF-01");
        staff.setFullName("Trần Minh Trực");
        staff.setPhone("0901112222");
        staff.setWorkShift(WorkShift.MORNING);
        staff.setAccountStatus(AccountStatus.ACTIVE);
        staff.setIsOnlineOnDuty(false);

        elder = new Elder();
        elder.setId(ELDER_ID);
        elder.setFullName("Bà Bùi Thị Lan");
        elder.setHomeAddress("Hà Nội");
    }

    @Test
    void triggerSosAlwaysInitializesElderRespondedOnWatchAsFalse() {
        when(elderRepo.findById(ELDER_ID)).thenReturn(Optional.of(elder));
        when(smartwatchRepo.findByElder_Id(ELDER_ID)).thenReturn(Optional.empty());
        when(shiftService.findResponsibleStaffForElder(ELDER_ID)).thenReturn(Optional.empty());
        when(alertRepo.save(any(EmergencyAlert.class))).thenAnswer(inv -> {
            EmergencyAlert saved = inv.getArgument(0);
            saved.setId(ALERT_ID);
            return saved;
        });

        alertService.triggerSos(staffActor, new SosTriggerRequest(
                ELDER_ID, AlertTriggerSource.WATCH_SOS, false, false, true, "SOS giọng nói"));

        ArgumentCaptor<EmergencyAlert> captor = ArgumentCaptor.forClass(EmergencyAlert.class);
        verify(alertRepo).save(captor.capture());
        assertThat(captor.getValue().getElderRespondedOnWatch()).isFalse();
    }

    @Test
    void resolveDangerousIncidentRequiresNoteAndPersistsDangerousActionInDetail() {
        EmergencyAlert alert = new EmergencyAlert();
        alert.setId(ALERT_ID);
        alert.setElder(elder);
        alert.setTriggerSource(AlertTriggerSource.WATCH_SOS);
        alert.setSeverity(AlertSeverity.CRITICAL);
        alert.setAlertStatus(AlertStatus.PROCESSING);
        alert.setElderRespondedOnWatch(false);

        ProblemSolving lock = new ProblemSolving();
        lock.setId("ps-1");
        lock.setAlert(alert);
        lock.setStaff(staff);
        lock.setActionTaken(ProblemSolvingAction.VERIFYING);
        lock.setSolvingStatus(ProblemSolvingStatus.IN_PROGRESS);

        when(alertRepo.findById(ALERT_ID)).thenReturn(Optional.of(alert));
        when(psRepo.findFirstByAlert_IdOrderBySolvedAtDesc(ALERT_ID)).thenReturn(Optional.of(lock));

        // Bắt buộc ghi chú khi kết luận trường hợp nguy hiểm (DANGEROUS_CONFIRMED / FIRST_AID_GUIDE)
        assertThatThrownBy(() -> alertService.resolve(
                staffActor,
                ALERT_ID,
                new ResolveAlertRequest(ProblemSolvingAction.DANGEROUS_CONFIRMED, true, false, "   ", null, false)))
                .isInstanceOf(BadRequestException.class);

        when(alertRepo.save(any(EmergencyAlert.class))).thenAnswer(inv -> inv.getArgument(0));
        when(psRepo.save(any(ProblemSolving.class))).thenAnswer(inv -> inv.getArgument(0));

        var resolved = alertService.resolve(
                staffActor,
                ALERT_ID,
                new ResolveAlertRequest(
                        ProblemSolvingAction.DANGEROUS_CONFIRMED,
                        true,
                        false,
                        "Bác có triệu chứng đột quỵ, gia đình đã đưa đi bệnh viện ngay.",
                        null,
                        true));

        assertThat(resolved.alertStatus()).isEqualTo(AlertStatus.RESOLVED);
        assertThat(resolved.latestActionTaken()).isEqualTo(ProblemSolvingAction.DANGEROUS_CONFIRMED);
        assertThat(lock.getActionTaken()).isEqualTo(ProblemSolvingAction.DANGEROUS_CONFIRMED);

        when(psRepo.findByAlert_IdOrderBySolvedAtDesc(ALERT_ID)).thenReturn(List.of(lock));
        when(smartwatchRepo.findByElder_Id(ELDER_ID)).thenReturn(Optional.empty());
        when(vitalRepo.findFirstByElder_IdOrderByMeasuredAtDesc(ELDER_ID)).thenReturn(Optional.empty());
        when(dispatchRepo.findByAlert_IdOrderByDispatchedAtDesc(ALERT_ID)).thenReturn(List.of());

        EmergencyAlertDetailResponse detail = alertService.getDetail(staffActor, ALERT_ID);
        assertThat(detail.latestActionTaken()).isEqualTo(ProblemSolvingAction.DANGEROUS_CONFIRMED);
        assertThat(detail.elderRespondedOnWatch()).isFalse();
    }

    @Test
    void staffLoginCheckInAndLogoutCheckOutTrackShiftTimestamps() {
        MonitoringShift todayShift = new MonitoringShift();
        todayShift.setId(SHIFT_ID);
        todayShift.setStaff(staff);
        todayShift.setShiftDate(LocalDate.now());
        todayShift.setWorkShift(WorkShift.MORNING);
        todayShift.setShiftStart(LocalTime.of(0, 0));
        todayShift.setShiftEnd(LocalTime.of(23, 59));
        todayShift.setShiftStatus(ShiftStatus.SCHEDULED);

        when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(staff));
        when(attendanceRepo.findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(
                STAFF_ID, AttendanceStatus.CHECKED_IN)).thenReturn(Optional.empty());
        when(attendanceRepo.findFirstByStaff_IdAndShift_IdOrderByCheckInAtAsc(STAFF_ID, SHIFT_ID))
                .thenReturn(Optional.empty());
        when(shiftRepo.findByStaff_IdAndShiftStatusIn(eq(STAFF_ID), any())).thenReturn(List.of(todayShift));
        when(shiftRepo.save(any(MonitoringShift.class))).thenAnswer(inv -> inv.getArgument(0));
        when(staffRepo.save(any(Staff.class))).thenAnswer(inv -> inv.getArgument(0));
        when(attendanceRepo.save(any(StaffAttendanceLog.class))).thenAnswer(inv -> {
            StaffAttendanceLog log = inv.getArgument(0);
            if (log.getId() == null) {
                log.setId("att-1");
            }
            return log;
        });

        // 1. Lần đăng nhập đầu tiên trong ca -> tạo Check-in
        StaffAttendanceResponse checkedIn = attendanceService.recordLoginCheckIn(STAFF_ID);
        assertThat(checkedIn).isNotNull();
        assertThat(checkedIn.attendanceStatus()).isEqualTo(AttendanceStatus.CHECKED_IN);
        assertThat(checkedIn.checkInSource()).isEqualTo("LOGIN");
        assertThat(checkedIn.shiftId()).isEqualTo(SHIFT_ID);
        assertThat(staff.getIsOnlineOnDuty()).isTrue();
        assertThat(todayShift.getShiftStatus()).isEqualTo(ShiftStatus.ACTIVE);
        assertThat(todayShift.getCheckInAt()).isNotNull();

        LocalDateTime firstCheckInTime = LocalDateTime.now().minusMinutes(90);
        StaffAttendanceLog openLog = new StaffAttendanceLog();
        openLog.setId("att-1");
        openLog.setStaff(staff);
        openLog.setShift(todayShift);
        openLog.setWorkDate(LocalDate.now());
        openLog.setWorkShift(WorkShift.MORNING);
        openLog.setCheckInAt(firstCheckInTime);
        openLog.setAttendanceStatus(AttendanceStatus.CHECKED_IN);
        openLog.setCheckInSource("LOGIN");

        // 2. Đăng xuất KHÔNG đóng Check-out (chỉ đặt offline tạm thời)
        assertThat(attendanceService.recordLogoutCheckOut(STAFF_ID)).isNull();
        assertThat(staff.getIsOnlineOnDuty()).isFalse();
        assertThat(openLog.getAttendanceStatus()).isEqualTo(AttendanceStatus.CHECKED_IN);
        assertThat(openLog.getCheckOutAt()).isNull();

        // 3. Đăng nhập lại trong cùng ca -> giữ nguyên mốc Check-in lần đầu, không tạo bản ghi mới
        when(attendanceRepo.findFirstByStaff_IdAndAttendanceStatusOrderByCheckInAtDesc(
                STAFF_ID, AttendanceStatus.CHECKED_IN)).thenReturn(Optional.of(openLog));
        when(attendanceRepo.findFirstByStaff_IdAndShift_IdOrderByCheckInAtAsc(STAFF_ID, SHIFT_ID))
                .thenReturn(Optional.of(openLog));
        StaffAttendanceResponse reLogin = attendanceService.recordLoginCheckIn(STAFF_ID);
        assertThat(reLogin).isNotNull();
        assertThat(reLogin.checkInAt()).isEqualTo(firstCheckInTime);
        assertThat(reLogin.attendanceStatus()).isEqualTo(AttendanceStatus.CHECKED_IN);
        assertThat(staff.getIsOnlineOnDuty()).isTrue();

        // 4. Chỉ khi bấm Check-out kết ca mới chốt CHECKED_OUT
        StaffAttendanceResponse checkedOut = attendanceService.manualCheckOut(
                staffActor, new StaffAttendanceActionRequest(null, "Xong ca"));
        assertThat(checkedOut).isNotNull();
        assertThat(checkedOut.attendanceStatus()).isEqualTo(AttendanceStatus.CHECKED_OUT);
        assertThat(checkedOut.checkOutSource()).isEqualTo("MANUAL");
        assertThat(checkedOut.checkOutAt()).isNotNull();
        assertThat(checkedOut.durationMinutes()).isGreaterThanOrEqualTo(89L);
        assertThat(staff.getIsOnlineOnDuty()).isFalse();
        assertThat(todayShift.getCheckOutAt()).isNotNull();

        // 5. Phiên cũ quá giờ ca mà chưa Check-out -> tự động note "Quên Check-out"
        MonitoringShift endedShift = new MonitoringShift();
        endedShift.setId("shift-ended");
        endedShift.setStaff(staff);
        endedShift.setShiftDate(LocalDate.now().minusDays(1));
        endedShift.setWorkShift(WorkShift.MORNING);
        endedShift.setShiftStart(LocalTime.of(7, 0));
        endedShift.setShiftEnd(LocalTime.of(15, 0));
        endedShift.setShiftStatus(ShiftStatus.ACTIVE);

        StaffAttendanceLog forgotLog = new StaffAttendanceLog();
        forgotLog.setId("att-forgot");
        forgotLog.setStaff(staff);
        forgotLog.setShift(endedShift);
        forgotLog.setWorkDate(LocalDate.now().minusDays(1));
        forgotLog.setWorkShift(WorkShift.MORNING);
        forgotLog.setCheckInAt(LocalDate.now().minusDays(1).atTime(7, 5));
        forgotLog.setAttendanceStatus(AttendanceStatus.CHECKED_IN);
        forgotLog.setCheckInSource("LOGIN");

        when(attendanceRepo.searchLogs(any(), any(), any(), any(), any(), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(forgotLog)));
        var mgrPage = attendanceService.list(null, null, null, null, null, 0, 20);
        assertThat(mgrPage.items()).hasSize(1);
        assertThat(mgrPage.items().getFirst().checkOutSource()).isEqualTo("FORGOT_CHECKOUT");
        assertThat(mgrPage.items().getFirst().checkOutAt()).isNull();
        assertThat(mgrPage.items().getFirst().note()).contains("Quên Check-out");
    }

    @Test
    void staffOutsideShiftWindowOrUnassignedElderIsRejected() {
        MonitoringShift expiredShift = new MonitoringShift();
        expiredShift.setId(SHIFT_ID);
        expiredShift.setStaff(staff);
        expiredShift.setShiftDate(LocalDate.now().minusDays(2));
        expiredShift.setWorkShift(WorkShift.MORNING);
        expiredShift.setShiftStart(LocalTime.of(7, 0));
        expiredShift.setShiftEnd(LocalTime.of(15, 0));
        expiredShift.setShiftStatus(ShiftStatus.SCHEDULED);
        expiredShift.setElderIdsJson("[\"elder-1\"]");

        when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(staff));
        when(shiftRepo.findByStaff_IdAndShiftStatusIn(eq(STAFF_ID), any())).thenReturn(List.of(expiredShift));

        assertThat(attendanceService.recordLoginCheckIn(STAFF_ID)).isNull();
        assertThat(attendanceService.hasActiveShiftNow(STAFF_ID)).isFalse();
        assertThatThrownBy(() -> attendanceService.requireActiveShiftForElder(staffActor, "elder-1"))
                .isInstanceOf(com.carenest.backend.exception.ForbiddenException.class);

        // Active shift in window, but Elder not in shift's elderIdsJson
        MonitoringShift activeShift = new MonitoringShift();
        activeShift.setId(SHIFT_ID);
        activeShift.setStaff(staff);
        activeShift.setShiftDate(LocalDate.now());
        activeShift.setWorkShift(WorkShift.AFTERNOON);
        activeShift.setShiftStart(LocalTime.of(0, 0));
        activeShift.setShiftEnd(LocalTime.of(23, 59));
        activeShift.setShiftStatus(ShiftStatus.ACTIVE);
        activeShift.setElderIdsJson("[\"elder-1\"]");
        when(shiftRepo.findByStaff_IdAndShiftStatusIn(eq(STAFF_ID), any())).thenReturn(List.of(activeShift));

        assertThat(attendanceService.hasActiveShiftNow(STAFF_ID)).isTrue();
        attendanceService.requireActiveShiftForElder(staffActor, "elder-1");
        assertThatThrownBy(() -> attendanceService.requireActiveShiftForElder(staffActor, "elder-other"))
                .isInstanceOf(com.carenest.backend.exception.ForbiddenException.class);
    }

    @Test
    void shiftWindowSupportsEarlyGraceAndOvernightNightShift() {
        LocalDate day = LocalDate.of(2026, 12, 26);

        // Ca sáng 07:00–15:00: cho phép vào sớm 15 phút (06:50 OK, 06:40 chưa tới giờ)
        MonitoringShift morning = new MonitoringShift();
        morning.setShiftDate(day);
        morning.setWorkShift(WorkShift.MORNING);
        morning.setShiftStart(LocalTime.of(7, 0));
        morning.setShiftEnd(LocalTime.of(15, 0));
        assertThat(StaffAttendanceServiceImpl.isWithinShiftWindow(morning, day.atTime(6, 50))).isTrue();
        assertThat(StaffAttendanceServiceImpl.isWithinShiftWindow(morning, day.atTime(6, 40))).isFalse();

        // Ca đêm 23:00–07:00 của ngày hôm qua (25/12) tại 00:20 ngày 26/12 -> hợp lệ
        MonitoringShift nightYesterday = new MonitoringShift();
        nightYesterday.setShiftDate(day.minusDays(1));
        nightYesterday.setWorkShift(WorkShift.NIGHT);
        nightYesterday.setShiftStart(LocalTime.of(23, 0));
        nightYesterday.setShiftEnd(LocalTime.of(7, 0));
        assertThat(StaffAttendanceServiceImpl.isWithinShiftWindow(nightYesterday, day.atTime(0, 20))).isTrue();
        assertThat(StaffAttendanceServiceImpl.isWithinShiftWindow(nightYesterday, day.atTime(7, 1))).isFalse();

        // Ca đêm 23:00–07:00 được giao cho "Hôm nay" (26/12) khi đăng nhập rạng sáng 00:20 cùng ngày -> hợp lệ
        MonitoringShift nightToday = new MonitoringShift();
        nightToday.setShiftDate(day);
        nightToday.setWorkShift(WorkShift.NIGHT);
        nightToday.setShiftStart(LocalTime.of(23, 0));
        nightToday.setShiftEnd(LocalTime.of(7, 0));
        assertThat(StaffAttendanceServiceImpl.isWithinShiftWindow(nightToday, day.atTime(0, 20))).isTrue();
        assertThat(StaffAttendanceServiceImpl.isWithinShiftWindow(nightToday, day.atTime(7, 1))).isFalse();
        assertThat(StaffAttendanceServiceImpl.isWithinShiftWindow(nightToday, day.atTime(22, 45))).isTrue();
    }

    @Test
    void getMyCurrentExposesNextUpcomingShiftWhenNotInActiveWindow() {
        LocalDate tomorrow = LocalDate.now(StaffAttendanceServiceImpl.WORK_ZONE).plusDays(1);
        MonitoringShift upcoming = new MonitoringShift();
        upcoming.setId("shift-tomorrow");
        upcoming.setStaff(staff);
        upcoming.setShiftDate(tomorrow);
        upcoming.setWorkShift(WorkShift.MORNING);
        upcoming.setShiftStart(LocalTime.of(7, 0));
        upcoming.setShiftEnd(LocalTime.of(15, 0));
        upcoming.setShiftStatus(ShiftStatus.SCHEDULED);

        when(staffRepo.findById(STAFF_ID)).thenReturn(Optional.of(staff));
        when(shiftRepo.findByStaff_IdAndShiftStatusIn(eq(STAFF_ID), any())).thenReturn(List.of(upcoming));
        when(attendanceRepo.findByStaff_IdAndWorkDateOrderByCheckInAtDesc(eq(STAFF_ID), any())).thenReturn(List.of());

        var res = attendanceService.getMyCurrent(staffActor);
        assertThat(res.hasActiveShiftNow()).isFalse();
        assertThat(res.nextShiftDate()).isEqualTo(tomorrow.toString());
        assertThat(res.nextShiftStart()).isEqualTo("07:00");
        assertThat(res.nextShiftEnd()).isEqualTo("15:00");
        assertThat(res.nextWorkShift()).isEqualTo("MORNING");
    }

    @Test
    void expireTimedOutVerificationsMarksPendingOlderThan15SecondsAsNoReply() {
        EmergencyAlert alert = new EmergencyAlert();
        alert.setId(ALERT_ID);
        alert.setElder(elder);
        alert.setTriggerSource(AlertTriggerSource.WATCH_SOS);
        alert.setSeverity(AlertSeverity.CRITICAL);
        alert.setAlertStatus(AlertStatus.PROCESSING);
        alert.setElderRespondedOnWatch(false);

        ProblemSolving pendingPs = new ProblemSolving();
        pendingPs.setId("ps-timeout");
        pendingPs.setAlert(alert);
        pendingPs.setStaff(staff);
        pendingPs.setVerificationStatus(VerificationStatus.PENDING);
        pendingPs.setVerificationSentAt(LocalDateTime.now().minusSeconds(16));

        when(psRepo.findByVerificationStatusAndVerificationSentAtBefore(eq(VerificationStatus.PENDING), any()))
                .thenReturn(List.of(pendingPs));
        when(psRepo.save(any(ProblemSolving.class))).thenAnswer(inv -> inv.getArgument(0));
        when(alertRepo.save(any(EmergencyAlert.class))).thenAnswer(inv -> inv.getArgument(0));

        alertService.expireTimedOutVerifications();

        assertThat(pendingPs.getVerificationStatus()).isEqualTo(VerificationStatus.NO_REPLY);
        assertThat(pendingPs.getVerificationRepliedAt()).isNotNull();
        assertThat(pendingPs.getElderConfirmReply()).contains("15 giây");
        assertThat(alert.getElderRespondedOnWatch()).isFalse();
        verify(streamService).broadcastEvent(eq("alert.verified"), any(), any());
    }
}
