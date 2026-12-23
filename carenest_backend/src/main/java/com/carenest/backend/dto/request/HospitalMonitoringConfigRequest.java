package com.carenest.backend.dto.request;

import com.carenest.backend.dto.response.MonitoringPolicyDto.CriticalRange;
import com.carenest.backend.dto.response.MonitoringPolicyDto.QuietHours;
import com.carenest.backend.dto.response.MonitoringPolicyDto.WarningRange;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record HospitalMonitoringConfigRequest(
        @NotBlank @Size(max = 160) String hospitalName,
        @Size(max = 60) String shortLabel,
        @Size(max = 30) String hotline,
        List<@Size(max = 80) String> wakeKeywords,
        List<@Size(max = 80) String> commonSosKeywords,
        @Size(max = 300) String sosAckSpeech,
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
