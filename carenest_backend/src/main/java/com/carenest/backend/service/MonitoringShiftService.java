package com.carenest.backend.service;

import com.carenest.backend.dto.request.AutoScheduleRequest;
import com.carenest.backend.dto.request.ShiftRequest;
import com.carenest.backend.dto.response.AssignedElderResponse;
import com.carenest.backend.dto.response.AutoScheduleResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ShiftResponse;
import com.carenest.backend.entity.Staff;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MonitoringShiftService {
    PageResponse<ShiftResponse> list(LocalDate date, WorkShift workShift, String staffId, int page, int size);
    ShiftResponse create(ShiftRequest request);
    ShiftResponse update(String id, ShiftRequest request);
    void delete(String id);
    List<AssignedElderResponse> listMyAssignedElders(CustomUserDetails actor);
    Optional<Staff> findResponsibleStaffForElder(String elderId);
    AutoScheduleResponse previewAutoSchedule(AutoScheduleRequest request);
    AutoScheduleResponse applyAutoSchedule(AutoScheduleRequest request);
}
