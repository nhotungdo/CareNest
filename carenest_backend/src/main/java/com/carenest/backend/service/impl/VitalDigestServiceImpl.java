package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.MonitoringPolicyDto.ElderMonitoringConfigResponse;
import com.carenest.backend.dto.response.MonitoringPolicyDto.VitalDigestResponse;
import com.carenest.backend.entity.Elder;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.SystemConfig;
import com.carenest.backend.entity.VitalRecord;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.repository.SystemConfigRepository;
import com.carenest.backend.repository.VitalRecordRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.AlertStreamService;
import com.carenest.backend.service.HospitalMonitoringConfigService;
import com.carenest.backend.service.VitalDigestService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class VitalDigestServiceImpl implements VitalDigestService {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter HOUR_LABEL = DateTimeFormatter.ofPattern("HH:mm");
    private static final String GROUP_DIGEST_SENT = "VITAL_DIGEST_SENT";

    private final ElderRepository elders;
    private final VitalRecordRepository vitalRecords;
    private final HospitalMonitoringConfigService configService;
    private final SystemConfigRepository systemConfigs;
    private final AlertStreamService streamService;
    private final UserDataAccess access;

    @Autowired(required = false)
    private JdbcTemplate jdbc;

    @Override
    @Transactional(readOnly = true)
    public VitalDigestResponse getDigest(
            CustomUserDetails actor, String elderId, LocalDateTime windowStart, LocalDateTime windowEnd) {
        access.requireElderAccess(actor, elderId);
        Elder elder = elders.findById(elderId).orElseThrow(() -> new ResourceNotFoundException("Elder not found"));
        ElderMonitoringConfigResponse config = configService.resolveElderConfigInternal(elderId);
        LocalDateTime end = windowEnd != null ? windowEnd : LocalDateTime.now(VN_ZONE);
        LocalDateTime start = windowStart != null ? windowStart : end.minusHours(6);
        boolean quiet = configService.isInQuietHours(config, end.toLocalTime());
        return computeDigest(elder, config, start, end, quiet);
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void runScheduledDigests() {
        LocalDateTime nowVn = LocalDateTime.now(VN_ZONE);
        String hhmm = nowVn.toLocalTime().format(HH_MM);
        LocalDate today = nowVn.toLocalDate();

        List<Elder> allElders = elders.findAll();
        for (Elder elder : allElders) {
            if (elder == null || elder.getId() == null) {
                continue;
            }
            try {
                ElderMonitoringConfigResponse config = configService.resolveElderConfigInternal(elder.getId());
                if (config.digestTimes() == null || !config.digestTimes().contains(hhmm)) {
                    continue;
                }
                String sentKey = elder.getId() + "|" + today + "|" + hhmm;
                if (systemConfigs.existsByConfigGroupAndConfigKey(GROUP_DIGEST_SENT, sentKey)) {
                    continue;
                }

                LocalDateTime windowStart = resolvePreviousDigestStart(config.digestTimes(), today, nowVn.toLocalTime());
                boolean quiet = configService.isInQuietHours(config, nowVn.toLocalTime());
                VitalDigestResponse digest = computeDigest(elder, config, windowStart, nowVn, quiet);

                if (digest.sampleCount() > 0) {
                    if (!quiet) {
                        persistDigestNotification(elder, digest);
                    }
                    streamService.broadcastCustomEvent("vital.digest", digest);
                }

                SystemConfig marker = new SystemConfig();
                marker.setConfigGroup(GROUP_DIGEST_SENT);
                marker.setConfigKey(sentKey);
                marker.setIsActive(true);
                marker.setPayloadJson("{\"sentAt\":\"" + nowVn + "\",\"suppressedByQuietHours\":" + quiet + "}");
                systemConfigs.save(marker);
            } catch (Exception ex) {
                log.debug("Digest skipped for elder {}: {}", elder.getId(), ex.getMessage());
            }
        }
    }

    VitalDigestResponse computeDigest(
            Elder elder,
            ElderMonitoringConfigResponse config,
            LocalDateTime start,
            LocalDateTime end,
            boolean suppressedByQuietHours) {
        List<VitalRecord> samples = vitalRecords
                .findByElder_IdAndMeasuredAtBetweenOrderByMeasuredAtAsc(elder.getId(), start, end);
        List<VitalRecord> prevDaySamples = vitalRecords
                .findByElder_IdAndMeasuredAtBetweenOrderByMeasuredAtAsc(
                        elder.getId(), start.minusDays(1), end.minusDays(1));

        if (samples.isEmpty()) {
            String emptyMsg = String.format(
                    "Báo cáo %s–%s (%s): Chưa ghi nhận mẫu sinh tồn mới trong khung giờ này.",
                    start.format(HOUR_LABEL), end.format(HOUR_LABEL), elder.getFullName());
            return new VitalDigestResponse(
                    elder.getId(), elder.getFullName(), config.hospitalCode(),
                    start, end, 0, null, null, null, null, null, 0, 0,
                    averageHr(prevDaySamples), emptyMsg, suppressedByQuietHours, LocalDateTime.now(VN_ZONE));
        }

        int minHr = Integer.MAX_VALUE;
        int maxHr = Integer.MIN_VALUE;
        long sumHr = 0;
        int minSpo2 = Integer.MAX_VALUE;
        long sumSpo2 = 0;
        int mildCount = 0;
        int criticalCount = 0;

        int critMinHr = config.criticalRange() != null && config.criticalRange().minHr() != null
                ? config.criticalRange().minHr() : 45;
        int critMaxHr = config.criticalRange() != null && config.criticalRange().maxHr() != null
                ? config.criticalRange().maxHr() : 130;
        int critMinSpo2 = config.criticalRange() != null && config.criticalRange().minSpo2() != null
                ? config.criticalRange().minSpo2() : 90;

        for (VitalRecord r : samples) {
            int hr = r.getHeartRate();
            int sp = r.getSpo2();
            minHr = Math.min(minHr, hr);
            maxHr = Math.max(maxHr, hr);
            sumHr += hr;
            minSpo2 = Math.min(minSpo2, sp);
            sumSpo2 += sp;
            if (Boolean.TRUE.equals(r.getIsViolated())) {
                if (hr < critMinHr || hr > critMaxHr || sp <= critMinSpo2) {
                    criticalCount++;
                } else {
                    mildCount++;
                }
            }
        }

        double avgHr = Math.round((sumHr * 10.0) / samples.size()) / 10.0;
        double avgSpo2 = Math.round((sumSpo2 * 10.0) / samples.size()) / 10.0;
        Double prevAvgHr = averageHr(prevDaySamples);

        StringBuilder summary = new StringBuilder();
        summary.append(String.format(
                Locale.US,
                "Báo cáo %s–%s (%s): Nhịp tim TB %.0f bpm (%d–%d), SpO2 TB %.0f%%.",
                start.format(HOUR_LABEL), end.format(HOUR_LABEL), elder.getFullName(),
                avgHr, minHr, maxHr, avgSpo2));
        if (prevAvgHr != null) {
            double delta = avgHr - prevAvgHr;
            if (Math.abs(delta) >= 5.0) {
                summary.append(String.format(
                        Locale.US,
                        " Xu hướng %+.0f bpm so với hôm qua.",
                        delta));
            }
        }
        if (criticalCount > 0) {
            summary.append(" Có ").append(criticalCount).append(" lần vượt ngưỡng Đỏ.");
        } else if (mildCount > 0) {
            summary.append(" ").append(mildCount).append(" lần dao động nhẹ, đã tổng hợp theo dõi.");
        } else {
            summary.append(" Tổng thể ổn định.");
        }

        return new VitalDigestResponse(
                elder.getId(),
                elder.getFullName(),
                config.hospitalCode(),
                start,
                end,
                samples.size(),
                avgHr,
                minHr,
                maxHr,
                avgSpo2,
                minSpo2,
                mildCount,
                criticalCount,
                prevAvgHr,
                summary.toString(),
                suppressedByQuietHours,
                LocalDateTime.now(VN_ZONE));
    }

    private void persistDigestNotification(Elder elder, VitalDigestResponse digest) {
        if (jdbc == null) {
            return;
        }
        FamilyMember guardian = elder.primaryGuardian();
        if (guardian == null || guardian.getId() == null) {
            return;
        }
        try {
            jdbc.update("""
                    INSERT INTO user_notifications
                    (id, family_member_id, elder_id, category, title, body, reference_code, amount_vnd, is_read, created_at)
                    VALUES (?, ?, ?, 'VITAL_DIGEST', ?, ?, ?, 0, FALSE, CURRENT_TIMESTAMP)
                    """,
                    UUID.randomUUID().toString(),
                    guardian.getId(),
                    elder.getId(),
                    "Tổng hợp sinh tồn · " + elder.getFullName(),
                    digest.summaryText(),
                    digest.hospitalCode());
        } catch (Exception ex) {
            log.debug("Could not persist user_notifications digest row: {}", ex.getMessage());
        }
    }

    private LocalDateTime resolvePreviousDigestStart(List<String> digestTimes, LocalDate today, LocalTime now) {
        LocalTime bestPrev = null;
        for (String raw : digestTimes) {
            try {
                LocalTime parsed = LocalTime.parse(raw, HH_MM);
                if (parsed.isBefore(now) && (bestPrev == null || parsed.isAfter(bestPrev))) {
                    bestPrev = parsed;
                }
            } catch (Exception ignored) {
            }
        }
        if (bestPrev != null) {
            return LocalDateTime.of(today, bestPrev);
        }
        return LocalDateTime.of(today, now).minusHours(6);
    }

    private Double averageHr(List<VitalRecord> list) {
        if (list == null || list.isEmpty()) {
            return null;
        }
        double sum = 0;
        for (VitalRecord r : list) {
            sum += r.getHeartRate();
        }
        return Math.round((sum * 10.0) / list.size()) / 10.0;
    }
}
