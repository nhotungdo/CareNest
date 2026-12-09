package com.carenest.backend.dto.request;

import com.carenest.backend.enums.WorkShift;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record CreateShiftHandoverRequest(
        @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String shiftId,
        @NotNull LocalDate shiftDate,
        @NotNull WorkShift workShift,
        @NotBlank @Size(max = 2000) String summaryNote,
        @Size(max = 2000) String urgentCasesNote,
        @Size(max = 2000) String deviceIssuesNote,
        @Size(max = 15) List<ChecklistItem> checklist) {

    public record ChecklistItem(
            @NotBlank @Size(max = 200) String label,
            boolean checked) {}
}
