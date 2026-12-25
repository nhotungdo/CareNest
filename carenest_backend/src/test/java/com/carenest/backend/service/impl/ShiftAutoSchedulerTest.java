package com.carenest.backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;

import com.carenest.backend.dto.request.AutoScheduleRequest;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShiftAutoSchedulerTest {

    private final ShiftAutoScheduler scheduler = new ShiftAutoScheduler();

    private Staff staff(String id, String code, WorkShift preferred, int maxElders) {
        Staff s = new Staff();
        s.setId(id);
        s.setStaffCode(code);
        s.setFullName("Staff " + code);
        s.setWorkShift(preferred);
        s.setMaxConcurrentElders(maxElders);
        s.setAccountStatus(AccountStatus.ACTIVE);
        return s;
    }

    private Elder elder(String id, String name) {
        Elder e = new Elder();
        e.setId(id);
        e.setFullName(name);
        e.setProfileStatus(ElderProfileStatus.ACTIVE);
        return e;
    }

    private MonitoringShift shift(
            String id, Staff s, LocalDate date, WorkShift ws, ShiftStatus status) {
        MonitoringShift sh = new MonitoringShift();
        sh.setId(id);
        sh.setStaff(s);
        sh.setShiftDate(date);
        sh.setWorkShift(ws);
        sh.setShiftStart(ShiftAutoScheduler.defaultStart(ws));
        sh.setShiftEnd(ShiftAutoScheduler.defaultEnd(ws));
        sh.setShiftStatus(status);
        return sh;
    }

    @Test
    void coversAllThreeShiftsUsingAtMostTwoDistinctStaffPerElderPerDay() {
        LocalDate day = LocalDate.now().plusDays(1);
        List<Staff> staffs = List.of(
                staff("s1", "ST-01", WorkShift.MORNING, 10),
                staff("s2", "ST-02", WorkShift.AFTERNOON, 10),
                staff("s3", "ST-03", WorkShift.NIGHT, 10),
                staff("s4", "ST-04", WorkShift.MORNING, 10));
        List<Elder> elders = List.of(
                elder("e1", "Bà An"),
                elder("e2", "Ông Bình"),
                elder("e3", "Bà Cúc"));

        var req = new AutoScheduleRequest(day, day, null, false, true);
        var plan = scheduler.buildPlan(req, staffs, elders, Map.of(), List.of(), Map.of());

        assertThat(plan.gaps()).isEmpty();
        assertThat(plan.elderCoverage()).hasSize(3);
        assertThat(plan.elderCoverage()).allSatisfy(c -> {
            assertThat(c.morningStaffNames()).hasSize(1);
            assertThat(c.afternoonStaffNames()).hasSize(1);
            assertThat(c.nightStaffNames()).hasSize(1);
            assertThat(c.assignedStaffNames()).hasSizeLessThanOrEqualTo(2);
            assertThat(c.distinctStaffInDay()).isEqualTo(2);
            assertThat(c.fullyCovered()).isTrue();
        });
    }

    @Test
    void rotatesPairAcrossSevenDaysWithoutNightToMorningViolation() {
        LocalDate start = LocalDate.now().plusDays(1);
        LocalDate end = start.plusDays(6);
        List<Staff> staffs = List.of(
                staff("s1", "ST-01", WorkShift.MORNING, 10),
                staff("s2", "ST-02", WorkShift.AFTERNOON, 10));
        List<Elder> elders = List.of(elder("e1", "Bà An"), elder("e2", "Ông Bình"));

        var req = new AutoScheduleRequest(start, end, null, false, true);
        var plan = scheduler.buildPlan(req, staffs, elders, Map.of(), List.of(), Map.of());

        assertThat(plan.gaps()).isEmpty();
        assertThat(plan.elderCoverage()).hasSize(14);
        assertThat(plan.elderCoverage()).allSatisfy(c -> {
            assertThat(c.distinctStaffInDay()).isLessThanOrEqualTo(2);
            assertThat(c.fullyCovered()).isTrue();
        });
        // Kiểm tra không có Staff nào trực NIGHT ngày d và MORNING ngày d+1
        for (var p : plan.plannedShifts()) {
            if (p.workShift() == WorkShift.NIGHT) {
                boolean hasNextMorning = plan.plannedShifts().stream().anyMatch(other ->
                        other.staffId().equals(p.staffId())
                                && other.shiftDate().equals(p.shiftDate().plusDays(1))
                                && other.workShift() == WorkShift.MORNING);
                assertThat(hasNextMorning).isFalse();
            }
        }
    }

    @Test
    void neverAddsThirdStaffWhenElderAlreadyHasTwoAssignedStaffs() {
        LocalDate day = LocalDate.now().plusDays(1);
        Staff s1 = staff("s1", "ST-01", WorkShift.MORNING, 10);
        Staff s2 = staff("s2", "ST-02", WorkShift.AFTERNOON, 10);
        Staff s3 = staff("s3", "ST-03", WorkShift.NIGHT, 10);
        Elder e1 = elder("e1", "Bà An");

        var req = new AutoScheduleRequest(day, day, null, false, true);
        var plan = scheduler.buildPlan(
                req,
                List.of(s1, s2, s3),
                List.of(e1),
                Map.of("s1", Set.of("e1"), "s2", Set.of("e1")),
                List.of(),
                Map.of());

        assertThat(plan.gaps()).isEmpty();
        assertThat(plan.newAssignmentsByStaffId()).isEmpty();
        assertThat(plan.plannedShifts())
                .extracting(p -> p.staffId())
                .doesNotContain("s3")
                .containsOnly("s1", "s2");
        assertThat(plan.elderCoverage().getFirst().distinctStaffInDay()).isEqualTo(2);
    }

    @Test
    void respectsExistingActiveShiftAndNeverExceedsTwoStaffInSameDay() {
        LocalDate day = LocalDate.now().plusDays(1);
        Staff s1 = staff("s1", "ST-01", WorkShift.MORNING, 10);
        Staff s2 = staff("s2", "ST-02", WorkShift.AFTERNOON, 10);
        Staff s3 = staff("s3", "ST-03", WorkShift.NIGHT, 10);
        Elder e1 = elder("e1", "Bà An");

        MonitoringShift activeMorning = shift("sh-active", s1, day, WorkShift.MORNING, ShiftStatus.ACTIVE);
        MonitoringShift scheduledAfternoon = shift("sh-sched", s2, day, WorkShift.AFTERNOON, ShiftStatus.SCHEDULED);

        var req = new AutoScheduleRequest(day, day, null, false, true);
        var plan = scheduler.buildPlan(
                req,
                List.of(s1, s2, s3),
                List.of(e1),
                Map.of("s1", Set.of("e1"), "s2", Set.of("e1")),
                List.of(activeMorning, scheduledAfternoon),
                Map.of("sh-active", List.of("e1"), "sh-sched", List.of("e1")));

        assertThat(plan.gaps()).isEmpty();
        assertThat(plan.elderCoverage().getFirst().distinctStaffInDay()).isEqualTo(2);
        assertThat(plan.plannedShifts())
                .extracting(p -> p.staffId())
                .doesNotContain("s3");
    }

    @Test
    void reportsCoverageGapsWhenNoStaffAvailableForElder() {
        LocalDate day = LocalDate.now().plusDays(1);
        Staff s1 = staff("s1", "ST-01", WorkShift.MORNING, 10);
        Elder e1 = elder("e1", "Bà An");

        // Tắt autoAssignMissingElders và chưa gán hộ cho ai -> báo 3 gaps (Sáng, Chiều, Đêm)
        var req = new AutoScheduleRequest(day, day, null, false, false);
        var plan = scheduler.buildPlan(req, List.of(s1), List.of(e1), Map.of(), List.of(), Map.of());

        assertThat(plan.createdCount()).isZero();
        assertThat(plan.gaps()).hasSize(3);
        assertThat(plan.elderCoverage().getFirst().fullyCovered()).isFalse();
    }

    @Test
    void overwriteScheduledReplacesScheduledShiftsButKeepsActiveShifts() {
        LocalDate day = LocalDate.now().plusDays(1);
        Staff s1 = staff("s1", "ST-01", WorkShift.MORNING, 10);
        Staff s2 = staff("s2", "ST-02", WorkShift.AFTERNOON, 10);
        Elder e1 = elder("e1", "Bà An");

        MonitoringShift activeMorning = shift("sh-active", s1, day, WorkShift.MORNING, ShiftStatus.ACTIVE);
        MonitoringShift scheduledAfternoon = shift("sh-sched", s2, day, WorkShift.AFTERNOON, ShiftStatus.SCHEDULED);

        var req = new AutoScheduleRequest(day, day, null, true, true);
        var plan = scheduler.buildPlan(
                req,
                List.of(s1, s2),
                List.of(e1),
                Map.of("s1", Set.of("e1"), "s2", Set.of("e1")),
                List.of(activeMorning, scheduledAfternoon),
                Map.of("sh-active", List.of("e1"), "sh-sched", List.of("e1")));

        assertThat(plan.shiftIdsToDelete()).containsExactly("sh-sched");
        assertThat(plan.shiftIdsToDelete()).doesNotContain("sh-active");
        assertThat(plan.elderCoverage().getFirst().fullyCovered()).isTrue();
        assertThat(plan.elderCoverage().getFirst().distinctStaffInDay()).isEqualTo(2);
    }
}
