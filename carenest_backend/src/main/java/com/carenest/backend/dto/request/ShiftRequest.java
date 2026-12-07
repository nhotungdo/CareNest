package com.carenest.backend.dto.request;

import com.carenest.backend.enums.ShiftStatus;
import com.carenest.backend.enums.WorkShift;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record ShiftRequest(
        @NotNull @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String staffId,
        @NotNull LocalDate shiftDate,
        @NotNull WorkShift workShift,
        @NotNull LocalTime shiftStart,
        @NotNull LocalTime shiftEnd,
        @NotEmpty List<@NotNull @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String> elderIds,
        ShiftStatus shiftStatus,
        @Size(max = 255) String note) {}
