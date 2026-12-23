package com.carenest.backend.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public final class MonitoringPolicyDto {
    private MonitoringPolicyDto() {}

    public record WarningRange(
            Integer minHr,
            Integer maxHr,
            Integer minSpo2) {}

    public record CriticalRange(
            Integer minHr,
            Integer maxHr,
            Integer minSpo2) {}

    public record QuietHours(
            boolean enabled,
            String start,
            String end) {}

    public record HospitalMonitoringConfig(
            String hospitalCode,
            String hospitalName,
            String shortLabel,
            String hotline,
            List<String> wakeKeywords,
            List<String> commonSosKeywords,
            String sosAckSpeech,
            String measureMode,
            int intervalMinutes,
            List<String> milestones,
            int recheckDelaySec,
            int consecutiveCountToAlert,
            int consecutiveWindowMinutes,
            int alertCooldownMinutes,
            WarningRange warningRange,
            CriticalRange criticalRange,
            List<String> digestTimes,
            QuietHours quietHours,
            LocalDateTime updatedAt) {}

    public record ElderMonitoringConfigResponse(
            String elderId,
            String elderName,
            String hospitalCode,
            String hospitalName,
            String shortLabel,
            String hotline,
            List<String> wakeKeywords,
            List<String> commonSosKeywords,
            List<String> effectiveSosKeywords,
            String sosAckSpeech,
            String measureMode,
            int intervalMinutes,
            List<String> milestones,
            int recheckDelaySec,
            int consecutiveCountToAlert,
            int consecutiveWindowMinutes,
            int alertCooldownMinutes,
            WarningRange warningRange,
            CriticalRange criticalRange,
            List<String> digestTimes,
            QuietHours quietHours,
            String patientGroup,
            boolean hasElderOverride,
            LocalDateTime updatedAt) {}

    public record VitalDigestResponse(
            String elderId,
            String elderName,
            String hospitalCode,
            LocalDateTime windowStart,
            LocalDateTime windowEnd,
            int sampleCount,
            Double avgHeartRate,
            Integer minHeartRate,
            Integer maxHeartRate,
            Double avgSpo2,
            Integer minSpo2,
            int mildAnomalyCount,
            int criticalAnomalyCount,
            Double previousDayAvgHeartRate,
            String summaryText,
            boolean suppressedByQuietHours,
            LocalDateTime generatedAt) {}
}
