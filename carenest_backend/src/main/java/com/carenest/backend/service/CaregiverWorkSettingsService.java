package com.carenest.backend.service;

import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import com.carenest.backend.security.CustomUserDetails;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface CaregiverWorkSettingsService {
    record SlotInput(@NotNull LocalDateTime startsAt, @NotNull LocalDateTime endsAt) {}
    record Slot(String id, LocalDateTime startsAt, LocalDateTime endsAt) {}
    record JobsInput(@NotNull List<@NotNull @Pattern(regexp = "[A-Z0-9_-]{1,40}") String> desiredJobs) {}
    record PreferredService(String code, String name, CaregiverSpecialtyGroup serviceGroup) {}
    record Jobs(List<String> desiredJobs, List<PreferredService> services) {}

    List<Slot> availability(CustomUserDetails actor, LocalDate from, LocalDate to);
    Slot save(CustomUserDetails actor, String slotId, SlotInput input);
    void delete(CustomUserDetails actor, String slotId);
    Jobs jobs(CustomUserDetails actor);
    Jobs saveJobs(CustomUserDetails actor, JobsInput input);
}
