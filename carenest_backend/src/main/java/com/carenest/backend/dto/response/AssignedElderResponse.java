package com.carenest.backend.dto.response;

import com.carenest.backend.enums.ElderProfileStatus;
import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.WorkShift;
import java.time.LocalDate;
import java.time.LocalTime;

public record AssignedElderResponse(
        String elderId,
        String fullName,
        String homeAddress,
        String localEmergencyPhone,
        String medicalHistoryNotes,
        ElderProfileStatus profileStatus,
        String shiftId,
        LocalDate shiftDate,
        WorkShift workShift,
        LocalTime shiftStart,
        LocalTime shiftEnd,
        ShiftStatus shiftStatus) {}
