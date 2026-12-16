package com.carenest.backend.service;

import com.carenest.backend.dto.request.AssignStaffEldersRequest;
import com.carenest.backend.dto.request.CreateStaffRequest;
import com.carenest.backend.dto.request.DutyStatusRequest;
import com.carenest.backend.dto.request.UpdateStaffRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffResponse;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;

public interface StaffService {
    PageResponse<StaffResponse> list(WorkShift workShift, Boolean onlineOnly, int page, int size);
    StaffResponse get(CustomUserDetails actor, String id);
    StaffResponse create(CustomUserDetails actor, CreateStaffRequest request);
    StaffResponse update(String id, UpdateStaffRequest request);
    StaffResponse updateDutyStatus(String id, DutyStatusRequest request);
    StaffResponse toggleAccountStatus(String id);
    List<String> getAssignedElderIds(CustomUserDetails actor, String staffId);
    StaffResponse assignElders(CustomUserDetails actor, String staffId, AssignStaffEldersRequest request);
}
