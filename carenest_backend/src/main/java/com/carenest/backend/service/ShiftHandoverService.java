package com.carenest.backend.service;

import com.carenest.backend.dto.request.AcknowledgeHandoverRequest;
import com.carenest.backend.dto.request.CreateShiftHandoverRequest;
import com.carenest.backend.dto.response.ShiftBriefingResponse;
import com.carenest.backend.dto.response.ShiftHandoverResponse;
import com.carenest.backend.enums.WorkShift;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDate;
import java.util.List;

public interface ShiftHandoverService {
    ShiftBriefingResponse getBriefing(CustomUserDetails actor, LocalDate date, WorkShift workShift);

    List<ShiftHandoverResponse> list(LocalDate date, WorkShift workShift);

    ShiftHandoverResponse create(CustomUserDetails actor, CreateShiftHandoverRequest request);

    ShiftHandoverResponse acknowledge(CustomUserDetails actor, String id, AcknowledgeHandoverRequest request);
}
