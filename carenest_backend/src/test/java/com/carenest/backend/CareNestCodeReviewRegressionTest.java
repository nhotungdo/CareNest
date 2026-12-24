package com.carenest.backend;

import com.carenest.backend.dto.request.ShiftRequest;
import com.carenest.backend.dto.response.ShiftBriefingResponse;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.AlertSeverity;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.EmergencyAlertRepository;
import com.carenest.backend.repository.EmergencyDispatchLogRepository;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.ProblemSolvingRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.repository.ShiftHandoverRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverWalletService;
import com.carenest.backend.service.StaffAttendanceService;
import com.carenest.backend.service.impl.CaregiverWalletServiceImpl;
import com.carenest.backend.service.impl.MonitoringShiftServiceImpl;
import com.carenest.backend.service.impl.ShiftHandoverServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CareNestCodeReviewRegressionTest {

    @Mock JdbcTemplate jdbc;
    @Mock CaregiverRepository caregiverRepo;
    @Mock ServiceRequestRepository requestRepo;
    @Mock MonitoringShiftRepository shiftRepo;
    @Mock StaffRepository staffRepo;
    @Mock ElderRepository elderRepo;
    @Mock ShiftHandoverRepository handoverRepo;
    @Mock EmergencyAlertRepository alertRepo;
    @Mock ProblemSolvingRepository solvingRepo;
    @Mock EmergencyDispatchLogRepository dispatchRepo;
    @Mock SmartwatchRepository watchRepo;
    @Mock VitalRecordRepository vitalRepo;
    @Mock StaffAttendanceService attendanceService;

    @Test
    @SuppressWarnings("unchecked")
    void walletSettleUsesRowLockAndWithdrawBlocksExceedingAvailable() {
        var walletService = new CaregiverWalletServiceImpl(jdbc, caregiverRepo, requestRepo);
        var cg = new Caregiver();
        cg.setId("cg-1");
        cg.setFullName("Caregiver A");
        cg.setAccountStatus(AccountStatus.ACTIVE);
        cg.setRecruitmentStatus(RecruitmentStatus.APPROVED);
        cg.setWalletBalanceVnd(250_000L);

        when(caregiverRepo.findForUpdate("cg-1")).thenReturn(Optional.of(cg));
        when(jdbc.query(anyString(), any(RowMapper.class), any(), any()))
                .thenReturn(List.of(new CaregiverWalletService.CaregiverPolicyConfig(10, 100_000L, null)));

        // Withdraw 200k when balance is 250k and minWallet is 100k (available = 150k) -> BadRequest
        var actor = new CustomUserDetails("cg-1", "0900000001", UserRole.CAREGIVER, true, false, null);
        assertThatThrownBy(() -> walletService.withdraw(
                actor,
                new CaregiverWalletService.WalletWithdrawRequest(
                        CaregiverWalletService.WithdrawMode.AVAILABLE_ONLY, 200_000L)))
                .isInstanceOf(BadRequestException.class);

        // Settle job payout locks caregiver row and is idempotent on second call
        var req = new ServiceRequest();
        req.setId("req-1");
        req.setBookedPriceVnd(200_000L);
        long firstPayout = walletService.settleCompletedJob(cg, req, LocalDateTime.now());
        assertThat(firstPayout).isEqualTo(180_000L);
        assertThat(cg.getWalletBalanceVnd()).isEqualTo(430_000L);
        verify(caregiverRepo, org.mockito.Mockito.atLeastOnce()).findForUpdate("cg-1");

        long secondPayout = walletService.settleCompletedJob(cg, req, LocalDateTime.now());
        assertThat(secondPayout).isEqualTo(0L);
    }

    @Test
    void overnightShiftOverlapAcrossMidnightIsRejected() {
        var shiftService = new MonitoringShiftServiceImpl(shiftRepo, staffRepo, elderRepo);
        var staff = new Staff();
        staff.setId("stf-1");
        staff.setFullName("Staff Night");
        staff.setAccountStatus(AccountStatus.ACTIVE);
        staff.setMaxConcurrentElders(5);

        var elder = new Elder();
        elder.setId("eld-1");
        elder.setFullName("Elder 1");

        LocalDate day1 = LocalDate.now().plusDays(1);
        LocalDate day2 = day1.plusDays(1);

        var nightShift = new MonitoringShift();
        nightShift.setId("sh-night");
        nightShift.setStaff(staff);
        nightShift.setShiftDate(day1);
        nightShift.setWorkShift(WorkShift.NIGHT);
        nightShift.setShiftStart(LocalTime.of(23, 0));
        nightShift.setShiftEnd(LocalTime.of(7, 0));
        nightShift.setShiftStatus(ShiftStatus.SCHEDULED);

        when(staffRepo.findById("stf-1")).thenReturn(Optional.of(staff));
        when(elderRepo.findById("eld-1")).thenReturn(Optional.of(elder));
        when(shiftRepo.findByShiftDateAndShiftStatusNot(day1, ShiftStatus.CANCELLED)).thenReturn(List.of(nightShift));
        when(shiftRepo.findByShiftDateAndShiftStatusNot(day2, ShiftStatus.CANCELLED)).thenReturn(List.of());
        when(shiftRepo.findByShiftDateAndShiftStatusNot(day2.plusDays(1), ShiftStatus.CANCELLED)).thenReturn(List.of());

        var overlappingMorning = new ShiftRequest(
                "stf-1", day2, WorkShift.MORNING, LocalTime.of(6, 0), LocalTime.of(14, 0),
                List.of("eld-1"), ShiftStatus.SCHEDULED, null);

        assertThatThrownBy(() -> shiftService.create(overlappingMorning))
                .isInstanceOf(ConflictException.class);
        verify(shiftRepo, never()).save(any());
    }

    @Test
    void handoverBriefingScopesAlertsAndEldersToActiveShift() {
        var handoverService = new ShiftHandoverServiceImpl(
                handoverRepo, shiftRepo, staffRepo, elderRepo, alertRepo,
                solvingRepo, dispatchRepo, watchRepo, vitalRepo, new ObjectMapper());
        ReflectionTestUtils.setField(handoverService, "staffAttendanceService", attendanceService);

        var myElder = new Elder();
        myElder.setId("eld-mine");
        myElder.setFullName("My Elder");

        var otherElder = new Elder();
        otherElder.setId("eld-other");
        otherElder.setFullName("Other Elder");

        var myAlert = new EmergencyAlert();
        myAlert.setId("al-mine");
        myAlert.setElder(myElder);
        myAlert.setTriggerSource(AlertTriggerSource.WATCH_SOS);
        myAlert.setSeverity(AlertSeverity.HIGH);
        myAlert.setAlertStatus(AlertStatus.NEW);

        var otherAlert = new EmergencyAlert();
        otherAlert.setId("al-other");
        otherAlert.setElder(otherElder);
        otherAlert.setTriggerSource(AlertTriggerSource.WATCH_SOS);
        otherAlert.setSeverity(AlertSeverity.HIGH);
        otherAlert.setAlertStatus(AlertStatus.NEW);

        when(attendanceService.getActiveShiftElderIds("stf-1")).thenReturn(Set.of("eld-mine"));
        when(alertRepo.findByAlertStatusInOrderByLastTriggeredAtDesc(any())).thenReturn(List.of(myAlert, otherAlert));
        when(alertRepo.findByCreatedAtBetweenOrderByLastTriggeredAtDesc(any(), any())).thenReturn(List.of(myAlert, otherAlert));
        when(dispatchRepo.findByDispatchedAtBetweenOrderByDispatchedAtDesc(any(), any())).thenReturn(List.of());
        when(solvingRepo.findByRemeasureRequestedTrueAndSolvedAtBetweenOrderBySolvedAtDesc(any(), any())).thenReturn(List.of());
        when(solvingRepo.findFirstByAlert_IdOrderBySolvedAtDesc("al-mine")).thenReturn(Optional.empty());
        when(elderRepo.findById("eld-mine")).thenReturn(Optional.of(myElder));
        when(watchRepo.findByElder_Id("eld-mine")).thenReturn(Optional.empty());
        when(vitalRepo.findFirstByElder_IdOrderByMeasuredAtDesc("eld-mine")).thenReturn(Optional.empty());
        when(handoverRepo.findByShiftDateOrderByCreatedAtDesc(any())).thenReturn(List.of());

        var actor = new CustomUserDetails("stf-1", "0900000002", UserRole.STAFF, true, false, null);
        ShiftBriefingResponse res = handoverService.getBriefing(actor, LocalDate.now(), null);

        assertThat(res.openAlerts()).extracting(ShiftBriefingResponse.OpenAlertItem::id)
                .containsExactly("al-mine");
        assertThat(res.elderHealthList()).extracting(ShiftBriefingResponse.ElderHealthItem::elderId)
                .containsExactly("eld-mine");
    }
}
