package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Báo cáo tổng hợp vận hành & chất lượng dịch vụ liên phân hệ (UC-39).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/reports")
@Tag(name = "Operational Reports")
@SecurityRequirement(name = "bearerAuth")
public class OperationalReportController {
    private static final Pattern FEEDBACK_STAR_PATTERN =
            Pattern.compile("(\\d(?:\\.\\d+)?)\\s*/\\s*5\\s*sao", Pattern.CASE_INSENSITIVE);
    private final JdbcTemplate jdbc;

    @GetMapping("/operational")
    @Operation(summary = "Get cross-module operational and service quality report (UC-39)")
    public ApiResponse<Map<String, Object>> getOperationalReport(
            @RequestParam(required = false, defaultValue = "30") int days,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        int safeDays = Math.max(1, Math.min(days, 365));
        LocalDateTime end = to != null ? to : LocalDateTime.now().plusMinutes(1);
        LocalDateTime start = from != null ? from : end.minusDays(safeDays);
        Timestamp tsStart = Timestamp.valueOf(start);
        Timestamp tsEnd = Timestamp.valueOf(end);

        int totalElders = queryInt("SELECT COUNT(*) FROM elders");
        int totalAlerts = queryInt(
                "SELECT COUNT(*) FROM emergency_alerts WHERE created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);
        int resolvedAlerts = queryInt(
                "SELECT COUNT(*) FROM emergency_alerts WHERE alert_status = 'RESOLVED' AND created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);
        int openAlerts = queryInt(
                "SELECT COUNT(*) FROM emergency_alerts WHERE alert_status IN ('NEW', 'PROCESSING') AND created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);
        int cameraStrokeAlerts = queryInt(
                "SELECT COUNT(*) FROM emergency_alerts WHERE trigger_source = 'CAMERA_STROKE' AND created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);
        int watchVitalAlerts = queryInt(
                "SELECT COUNT(*) FROM emergency_alerts WHERE trigger_source = 'WATCH_VITAL_VIOLATION' AND created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);
        int watchSosAlerts = queryInt(
                "SELECT COUNT(*) FROM emergency_alerts WHERE trigger_source = 'WATCH_SOS' AND created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);

        int totalServices = queryInt(
                "SELECT COUNT(*) FROM service_requests WHERE created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);
        int completedServices = queryInt(
                "SELECT COUNT(*) FROM service_requests WHERE request_status = 'COMPLETED' AND created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);
        int cancelledServices = queryInt(
                "SELECT COUNT(*) FROM service_requests WHERE request_status = 'CANCELLED' AND created_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);

        int camerasOnline = queryInt("SELECT COUNT(*) FROM cameras WHERE status = 'ONLINE'");
        int camerasTotal = queryInt("SELECT COUNT(*) FROM cameras");
        int watchesConnected = queryInt("SELECT COUNT(*) FROM smartwatches WHERE is_connected = TRUE");
        int watchesTotal = queryInt("SELECT COUNT(*) FROM smartwatches");
        int totalRecordings = queryInt("SELECT COUNT(*) FROM camera_recordings");
        int totalVitals = queryInt(
                "SELECT COUNT(*) FROM vital_records WHERE measured_at BETWEEN ? AND ?",
                tsStart,
                tsEnd);

        int totalFeedbacks = queryInt("SELECT COUNT(*) FROM feedbacks");
        int totalJobReviews = queryInt("SELECT COUNT(*) FROM service_requests WHERE review_json IS NOT NULL");
        RatingStats ratingStats = computeRatingStats();
        int feedbackCount = Math.max(totalFeedbacks + totalJobReviews, ratingStats.ratedCount());
        double avgRating = ratingStats.average();

        List<Map<String, Object>> byElder = jdbc.queryForList(
                """
                SELECT e.id AS elderId,
                       e.full_name AS fullName,
                       (SELECT COUNT(*) FROM emergency_alerts a
                        WHERE a.elder_id = e.id AND a.created_at BETWEEN ? AND ?) AS alertCount,
                       (SELECT COUNT(*) FROM vital_records v
                        WHERE v.elder_id = e.id AND v.measured_at BETWEEN ? AND ?) AS vitalCount,
                       (SELECT COUNT(*) FROM service_requests s
                        WHERE s.elder_id = e.id AND s.created_at BETWEEN ? AND ?) AS serviceCount
                FROM elders e
                ORDER BY alertCount DESC, e.full_name ASC
                LIMIT 20
                """,
                tsStart,
                tsEnd,
                tsStart,
                tsEnd,
                tsStart,
                tsEnd);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("from", start.toString());
        report.put("to", end.toString());
        report.put("totalElders", totalElders);
        report.put("incidents", Map.of(
                "total", totalAlerts,
                "resolved", resolvedAlerts,
                "open", openAlerts,
                "cameraStroke", cameraStrokeAlerts,
                "watchVital", watchVitalAlerts,
                "watchSos", watchSosAlerts));
        report.put("services", Map.of(
                "total", totalServices,
                "completed", completedServices,
                "cancelled", cancelledServices,
                "feedbackCount", feedbackCount,
                "avgRating", avgRating));
        report.put("devices", Map.of(
                "camerasOnline", camerasOnline,
                "camerasTotal", camerasTotal,
                "watchesConnected", watchesConnected,
                "watchesTotal", watchesTotal,
                "recordingsCount", totalRecordings,
                "vitalsCount", totalVitals));
        report.put("elderBreakdown", byElder);
        return ApiResponse.ok(report);
    }

    private int queryInt(String sql, Object... args) {
        try {
            Integer val = jdbc.queryForObject(sql, Integer.class, args);
            return val != null ? val : 0;
        } catch (Exception ex) {
            return 0;
        }
    }

    private RatingStats computeRatingStats() {
        double sum = 0.0;
        int count = 0;
        try {
            List<String> contents = jdbc.queryForList("SELECT content FROM feedbacks", String.class);
            for (String content : contents) {
                if (content == null) {
                    continue;
                }
                Matcher m = FEEDBACK_STAR_PATTERN.matcher(content);
                if (m.find()) {
                    double val = Double.parseDouble(m.group(1));
                    if (val >= 1.0 && val <= 5.0) {
                        sum += val;
                        count++;
                    }
                }
            }
        } catch (Exception ignored) {
            // Keep resilient when table is absent in stripped test contexts
        }
        try {
            List<Integer> jobStars = jdbc.queryForList(
                    "SELECT CAST(JSON_UNQUOTE(JSON_EXTRACT(review_json, '$.stars')) AS SIGNED) FROM service_requests WHERE review_json IS NOT NULL",
                    Integer.class);
            for (Integer star : jobStars) {
                if (star != null && star >= 1 && star <= 5) {
                    sum += star;
                    count++;
                }
            }
        } catch (Exception ignored) {
            // Keep resilient when table is absent in stripped test contexts
        }
        double avg = count > 0 ? Math.round((sum / count) * 10.0) / 10.0 : 0.0;
        return new RatingStats(count, avg);
    }

    private record RatingStats(int ratedCount, double average) {}
}
