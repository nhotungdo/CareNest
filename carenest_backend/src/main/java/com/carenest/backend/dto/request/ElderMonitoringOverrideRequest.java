package com.carenest.backend.dto.request;

import com.carenest.backend.dto.response.MonitoringPolicyDto.CriticalRange;
import com.carenest.backend.dto.response.MonitoringPolicyDto.QuietHours;
import com.carenest.backend.dto.response.MonitoringPolicyDto.WarningRange;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;

public record ElderMonitoringOverrideRequest(
        @Size(max = 60) String hospitalCode,
        @Size(max = 60) String patientGroup,
        @Size(max = 20) String measureMode,
        @Min(1) @Max(1440) Integer intervalMinutes,
        List<@Size(max = 10) String> milestones,
        @Min(5) @Max(120) Integer recheckDelaySec,
        @Min(1) @Max(20) Integer consecutiveCountToAlert,
        @Min(1) @Max(180) Integer consecutiveWindowMinutes,
        @Min(1) @Max(180) Integer alertCooldownMinutes,
        WarningRange warningRange,
        CriticalRange criticalRange,
        List<@Size(max = 10) String> digestTimes,
        QuietHours quietHours) {}
