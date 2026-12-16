package com.carenest.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.carenest.backend.dto.response.AssignedElderResponse;
import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.MonitoringShift;
import com.carenest.backend.entity.MonitoringShiftElder;
import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.Gender;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.CameraRepository;
import com.carenest.backend.repository.ElderGuardianRepository;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.MonitoringShiftRepository;
import com.carenest.backend.repository.SmartwatchRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.impl.ElderServiceImpl;
import com.carenest.backend.service.impl.MonitoringShiftServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

class StaffAssignedEldersScopeTest {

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
                elderRepo, guardianRepo, familyRepo, managerRepo, staffRepo,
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
}
