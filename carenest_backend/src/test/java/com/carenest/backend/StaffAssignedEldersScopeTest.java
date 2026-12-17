package com.carenest.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.carenest.backend.dto.request.AssignStaffEldersRequest;
import com.carenest.backend.dto.request.ShiftRequest;
import com.carenest.backend.dto.response.AssignedElderResponse;
import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.MonitoringShiftElder;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.ElderGuardianRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffElderAssignmentRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.impl.CareLocationStore;
import com.carenest.backend.service.impl.ElderServiceImpl;
import com.carenest.backend.service.impl.MonitoringShiftServiceImpl;
import com.carenest.backend.service.impl.StaffAttendanceServiceImpl;
import com.carenest.backend.service.impl.StaffServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class StaffAssignedEldersScopeTest {

    @Test
    void assignmentRejectsHouseholdAlreadyAssignedToTwoOtherStaff() {
        StaffRepository staffRepo = mock(StaffRepository.class);
        AdminRepository adminRepo = mock(AdminRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        StaffElderAssignmentRepository assignmentRepo = mock(StaffElderAssignmentRepository.class);

        StaffServiceImpl service = new StaffServiceImpl(staffRepo, adminRepo, encoder);
        ReflectionTestUtils.setField(service, "staffElderAssignments", assignmentRepo);

        String targetId = "10000000-0000-0000-0000-000000000011";
        String firstOtherId = "10000000-0000-0000-0000-000000000012";
        String secondOtherId = "10000000-0000-0000-0000-000000000013";
        String elderId = "e0000000-0000-0000-0000-000000000017";
        Staff target = new Staff();
        target.setId(targetId);
        target.setFullName("Staff mới");
        target.setAccountStatus(AccountStatus.ACTIVE);
        target.setMaxConcurrentElders(10);
        Staff firstOther = new Staff();
        firstOther.setId(firstOtherId);
        Staff secondOther = new Staff();
        secondOther.setId(secondOtherId);

        when(staffRepo.findById(targetId)).thenReturn(Optional.of(target));
        when(staffRepo.findAll()).thenReturn(List.of(target, firstOther, secondOther));
        when(assignmentRepo.findElderIdsByStaffId(firstOtherId)).thenReturn(List.of(elderId));
        when(assignmentRepo.findElderIdsByStaffId(secondOtherId)).thenReturn(List.of(elderId));

        assertThrows(ConflictException.class, () -> service.assignElders(
                null, targetId, new AssignStaffEldersRequest(List.of(elderId), null)));
    }

    @Test
    void staffListAndGetUseShiftAccessibleQueryAndBlockUnauthorizedElder() {
        ElderRepository elderRepo = mock(ElderRepository.class);
        ElderGuardianRepository guardianRepo = mock(ElderGuardianRepository.class);
        FamilyMemberRepository familyRepo = mock(FamilyMemberRepository.class);
        ManagerRepository managerRepo = mock(ManagerRepository.class);
        StaffRepository staffRepo = mock(StaffRepository.class);
        CameraRepository cameraRepo = mock(CameraRepository.class);
        SmartwatchRepository watchRepo = mock(SmartwatchRepository.class);
        VitalRecordRepository vitalRepo = mock(VitalRecordRepository.class);

        ElderServiceImpl service = new ElderServiceImpl(
                elderRepo, mock(CareLocationStore.class), guardianRepo, familyRepo, managerRepo, staffRepo,
                cameraRepo, watchRepo, vitalRepo, new ObjectMapper());

        String staffId = "10000000-0000-0000-0000-000000000011";
        String elderId = "e0000000-0000-0000-0000-000000000017";
        String otherElderId = "e0000000-0000-0000-0000-000000000099";
        CustomUserDetails staffActor = new CustomUserDetails(staffId, "0901234567", UserRole.STAFF, true, true, "hash");

        Elder elder = new Elder();
        elder.setId(elderId);
        elder.setFullName("Bùi Thị Lan");
        elder.setGender(Gender.FEMALE);
        elder.setProfileStatus(ElderProfileStatus.ACTIVE);

        List<ShiftStatus> openStatuses = List.of(ShiftStatus.ACTIVE, ShiftStatus.SCHEDULED);
        when(elderRepo.findAccessibleByStaff(eq(staffId), eq(openStatuses), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(elder)));
        when(elderRepo.existsAccessibleByStaff(elderId, staffId, openStatuses)).thenReturn(true);
        when(elderRepo.existsAccessibleByStaff(otherElderId, staffId, openStatuses)).thenReturn(false);
        when(elderRepo.findById(elderId)).thenReturn(Optional.of(elder));
        when(cameraRepo.findFirstByElder_Id(elderId)).thenReturn(Optional.empty());
        when(watchRepo.findByElder_Id(elderId)).thenReturn(Optional.empty());
        when(vitalRepo.findFirstByElder_IdOrderByMeasuredAtDesc(elderId)).thenReturn(Optional.empty());

        PageResponse<ElderResponse> page = service.list(staffActor, 0, 50);
        assertEquals(1, page.items().size());
        assertEquals(elderId, page.items().getFirst().id());
        verify(elderRepo).findAccessibleByStaff(eq(staffId), eq(openStatuses), any(Pageable.class));

        ElderResponse detail = service.get(staffActor, elderId);
        assertEquals(elderId, detail.id());

        assertThrows(ForbiddenException.class, () -> service.get(staffActor, otherElderId));
    }

    @Test
    void listMyAssignedEldersPrioritizesActiveShiftOverScheduledShift() {
        MonitoringShiftRepository shiftRepo = mock(MonitoringShiftRepository.class);
        StaffRepository staffRepo = mock(StaffRepository.class);
        ElderRepository elderRepo = mock(ElderRepository.class);

        MonitoringShiftServiceImpl service = new MonitoringShiftServiceImpl(shiftRepo, staffRepo, elderRepo);

        String staffId = "10000000-0000-0000-0000-000000000011";
        CustomUserDetails staffActor = new CustomUserDetails(staffId, "0901234567", UserRole.STAFF, true, true, "hash");

        Elder elder = new Elder();
        elder.setId("e0000000-0000-0000-0000-000000000017");
        elder.setFullName("Bà Bùi Thị Lan");
        elder.setProfileStatus(ElderProfileStatus.ACTIVE);

        MonitoringShift scheduledShift = new MonitoringShift();
        scheduledShift.setId("shift-scheduled");
        scheduledShift.setShiftDate(LocalDate.of(2026, 12, 17));
        scheduledShift.setWorkShift(WorkShift.MORNING);
        scheduledShift.setShiftStart(LocalTime.of(7, 0));
        scheduledShift.setShiftEnd(LocalTime.of(15, 0));
        scheduledShift.setShiftStatus(ShiftStatus.SCHEDULED);
        MonitoringShiftElder link1 = new MonitoringShiftElder();
        link1.setShift(scheduledShift);
        link1.setElder(elder);
        scheduledShift.getShiftElders().add(link1);

        MonitoringShift activeShift = new MonitoringShift();
        activeShift.setId("shift-active");
        activeShift.setShiftDate(LocalDate.of(2026, 12, 16));
        activeShift.setWorkShift(WorkShift.NIGHT);
        activeShift.setShiftStart(LocalTime.of(23, 0));
        activeShift.setShiftEnd(LocalTime.of(7, 0));
        activeShift.setShiftStatus(ShiftStatus.ACTIVE);
        MonitoringShiftElder link2 = new MonitoringShiftElder();
        link2.setShift(activeShift);
        link2.setElder(elder);
        activeShift.getShiftElders().add(link2);

        when(shiftRepo.findByStaff_IdAndShiftStatusIn(staffId, List.of(ShiftStatus.ACTIVE, ShiftStatus.SCHEDULED)))
                .thenReturn(List.of(scheduledShift, activeShift));

        List<AssignedElderResponse> result = service.listMyAssignedElders(staffActor);
        assertEquals(1, result.size());
        assertEquals("shift-active", result.getFirst().shiftId());
        assertEquals(ShiftStatus.ACTIVE, result.getFirst().shiftStatus());
    }

    @Test
    void assignEldersClearsStaleAssignedStaffAndEnforcesCapacityLimit() {
        StaffRepository staffRepo = mock(StaffRepository.class);
        AdminRepository adminRepo = mock(AdminRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        StaffElderAssignmentRepository assignmentRepo = mock(StaffElderAssignmentRepository.class);
        ElderRepository elderRepo = mock(ElderRepository.class);

        StaffServiceImpl service = new StaffServiceImpl(staffRepo, adminRepo, encoder);
        ReflectionTestUtils.setField(service, "staffElderAssignments", assignmentRepo);
        ReflectionTestUtils.setField(service, "elders", elderRepo);

        String staffId = "10000000-0000-0000-0000-000000000011";
        String elderKeepId = "e0000000-0000-0000-0000-000000000001";
        String elderRemoveId = "e0000000-0000-0000-0000-000000000002";

        Staff staff = new Staff();
        staff.setId(staffId);
        staff.setFullName("Đỗ Văn Huy");
        staff.setAccountStatus(AccountStatus.ACTIVE);
        staff.setMaxConcurrentElders(1);

        Elder keep = new Elder();
        keep.setId(elderKeepId);
        Elder removed = new Elder();
        removed.setId(elderRemoveId);
        removed.setAssignedStaff(staff);

        when(staffRepo.findById(staffId)).thenReturn(Optional.of(staff));
        when(elderRepo.findById(elderKeepId)).thenReturn(Optional.of(keep));
        when(elderRepo.findByAssignedStaff_Id(staffId)).thenReturn(List.of(removed));

        CustomUserDetails manager = new CustomUserDetails(
                "20000000-0000-0000-0000-000000000001", "0903000333", UserRole.MANAGER, true, true, "hash");

        // Over capacity (2 > maxConcurrentElders 1) must fail
        assertThrows(ConflictException.class, () -> service.assignElders(
                manager, staffId, new AssignStaffEldersRequest(List.of(elderKeepId, elderRemoveId), null)));

        // Reassigning only elderKeepId must clear stale assignedStaff on removed elder
        service.assignElders(manager, staffId, new AssignStaffEldersRequest(List.of(elderKeepId), null));
        assertNull(removed.getAssignedStaff());
        verify(elderRepo).save(removed);
    }

    @Test
    void createShiftBlocksStaffWithoutAssignedEldersOrWithUnassignedElder() {
        MonitoringShiftRepository shiftRepo = mock(MonitoringShiftRepository.class);
        StaffRepository staffRepo = mock(StaffRepository.class);
        ElderRepository elderRepo = mock(ElderRepository.class);
        StaffElderAssignmentRepository assignmentRepo = mock(StaffElderAssignmentRepository.class);

        MonitoringShiftServiceImpl service = new MonitoringShiftServiceImpl(shiftRepo, staffRepo, elderRepo);
        ReflectionTestUtils.setField(service, "staffElderAssignments", assignmentRepo);

        String staffId = "10000000-0000-0000-0000-000000000011";
        String assignedElderId = "e0000000-0000-0000-0000-000000000001";
        String unassignedElderId = "e0000000-0000-0000-0000-000000000002";

        Staff staff = new Staff();
        staff.setId(staffId);
        staff.setFullName("Đỗ Văn Huy");
        staff.setAccountStatus(AccountStatus.ACTIVE);
        staff.setMaxConcurrentElders(10);

        Elder assigned = new Elder();
        assigned.setId(assignedElderId);
        assigned.setFullName("Nguyễn Văn An");
        Elder unassigned = new Elder();
        unassigned.setId(unassignedElderId);
        unassigned.setFullName("Bà Bùi Thị Lan");

        when(staffRepo.findById(staffId)).thenReturn(Optional.of(staff));
        when(elderRepo.findById(assignedElderId)).thenReturn(Optional.of(assigned));
        when(elderRepo.findById(unassignedElderId)).thenReturn(Optional.of(unassigned));

        ShiftRequest req = new ShiftRequest(
                staffId, LocalDate.now().plusDays(1), WorkShift.AFTERNOON,
                LocalTime.of(15, 0), LocalTime.of(23, 0), List.of(unassignedElderId), ShiftStatus.SCHEDULED, null);

        // 0 assigned elders -> BadRequestException
        when(assignmentRepo.findElderIdsByStaffId(staffId)).thenReturn(List.of());
        assertThrows(BadRequestException.class, () -> service.create(req));

        // Picking an unassigned elder -> ConflictException
        when(assignmentRepo.findElderIdsByStaffId(staffId)).thenReturn(List.of(assignedElderId));
        assertThrows(ConflictException.class, () -> service.create(req));
    }

    @Test
    void detectWorkShiftClassifies23HourAsNightEvenWithMorningFallback() {
        WorkShift detected = ReflectionTestUtils.invokeMethod(
                StaffAttendanceServiceImpl.class, "detectWorkShift", LocalTime.of(23, 30), WorkShift.MORNING);
        assertEquals(WorkShift.NIGHT, detected);
    }
}
