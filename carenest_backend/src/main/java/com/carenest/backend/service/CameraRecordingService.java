package com.carenest.backend.service;

import com.carenest.backend.entity.Camera;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CameraRepository;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Lưu trữ và phát lại các đoạn video tự động ghi hình từ Camera (hỗ trợ cả Staff Web & Family Mobile).
 * Tự động giữ video trong 30 ngày; quá 30 ngày hệ thống tự xóa bản cũ để giải phóng bộ nhớ.
 */
@Service
@RequiredArgsConstructor
public class CameraRecordingService {
    private static final long RETENTION_DAYS = 30L;
    private static final long MAX_CLIP_BYTES = 10L * 1024L * 1024L;
    private static final Path ROOT_DIR = Paths.get("uploads", "camera-recordings");

    public record CameraRecordingView(
            String id,
            String serialNumber,
            String elderId,
            String mimeType,
            int durationSeconds,
            long sizeBytes,
            String triggerType,
            String recordedAt) {}

    public record StoredVideo(Resource resource, String mimeType, long sizeBytes) {}

    private final JdbcTemplate jdbc;
    private final CameraRepository cameras;

    @PostConstruct
    void initStorageAndSchema() {
        try {
            Files.createDirectories(ROOT_DIR);
        } catch (IOException ignored) {
            // Sẽ báo lỗi cụ thể khi ghi file nếu thư mục không tạo được
        }
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS camera_recordings (
                    id CHAR(36) NOT NULL PRIMARY KEY,
                    camera_id CHAR(36) NULL,
                    elder_id CHAR(36) NULL,
                    serial_number VARCHAR(80) NOT NULL,
                    file_path VARCHAR(500) NOT NULL,
                    mime_type VARCHAR(80) NOT NULL DEFAULT 'video/webm',
                    duration_seconds INT NOT NULL DEFAULT 15,
                    size_bytes BIGINT NOT NULL DEFAULT 0,
                    trigger_type VARCHAR(20) NOT NULL DEFAULT 'AUTO',
                    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    INDEX idx_cam_rec_serial_time (serial_number, recorded_at DESC),
                    INDEX idx_cam_rec_elder_time (elder_id, recorded_at DESC)
                )
                """);
    }

    public CameraRecordingView saveRecording(
            String serialNumber,
            byte[] videoBytes,
            String mimeType,
            int durationSeconds,
            String triggerType) {
        if (videoBytes == null || videoBytes.length == 0 || videoBytes.length > MAX_CLIP_BYTES) {
            throw new IllegalArgumentException("Video clip rỗng hoặc vượt quá giới hạn 10MB");
        }
        String normalizedSerial = normalizeSerial(serialNumber);
        String cleanMime = normalizeMime(mimeType);
        String ext = cleanMime.contains("mp4") ? ".mp4" : ".webm";
        String id = UUID.randomUUID().toString();
        String safeTrigger = "ALERT".equalsIgnoreCase(triggerType) ? "ALERT" : "AUTO";
        int safeDuration = Math.max(1, Math.min(durationSeconds, 300));

        Optional<Camera> camOpt = cameras.findFirstBySerialNumberIgnoreCase(normalizedSerial);
        String cameraId = camOpt.map(Camera::getId).orElse(null);
        String elderId = camOpt.map(c -> c.getElder() != null ? c.getElder().getId() : null).orElse(null);

        Path cameraDir = ROOT_DIR.resolve(normalizedSerial);
        Path targetFile = cameraDir.resolve(id + ext);
        try {
            Files.createDirectories(cameraDir);
            Files.write(targetFile, videoBytes);
        } catch (IOException ex) {
            throw new IllegalStateException("Không lưu được file video ghi hình: " + ex.getMessage(), ex);
        }

        Instant now = Instant.now();
        jdbc.update(
                """
                INSERT INTO camera_recordings
                    (id, camera_id, elder_id, serial_number, file_path, mime_type, duration_seconds, size_bytes, trigger_type, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id,
                cameraId,
                elderId,
                normalizedSerial,
                targetFile.toString(),
                cleanMime,
                safeDuration,
                (long) videoBytes.length,
                safeTrigger,
                Timestamp.from(now));

        pruneExpiredRecordings();
        return new CameraRecordingView(
                id,
                normalizedSerial,
                elderId,
                cleanMime,
                safeDuration,
                videoBytes.length,
                safeTrigger,
                now.toString());
    }

    public List<CameraRecordingView> listRecordings(String serialNumber, int limit) {
        String normalizedSerial = normalizeSerial(serialNumber);
        int safeLimit = Math.max(1, Math.min(limit, 50));
        return jdbc.query(
                """
                SELECT id, serial_number, elder_id, mime_type, duration_seconds, size_bytes, trigger_type, recorded_at
                FROM camera_recordings
                WHERE serial_number = ?
                ORDER BY recorded_at DESC
                LIMIT ?
                """,
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("recorded_at");
                    return new CameraRecordingView(
                            rs.getString("id"),
                            rs.getString("serial_number"),
                            rs.getString("elder_id"),
                            rs.getString("mime_type"),
                            rs.getInt("duration_seconds"),
                            rs.getLong("size_bytes"),
                            rs.getString("trigger_type"),
                            ts != null ? ts.toInstant().toString() : Instant.now().toString());
                },
                normalizedSerial,
                safeLimit);
    }

    public StoredVideo loadVideo(String serialNumber, String recordingId) {
        String normalizedSerial = normalizeSerial(serialNumber);
        List<StoredVideoRow> rows = jdbc.query(
                """
                SELECT file_path, mime_type, size_bytes
                FROM camera_recordings
                WHERE id = ? AND serial_number = ?
                """,
                (rs, rowNum) -> new StoredVideoRow(
                        rs.getString("file_path"),
                        rs.getString("mime_type"),
                        rs.getLong("size_bytes")),
                recordingId,
                normalizedSerial);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("Không tìm thấy video ghi hình");
        }
        StoredVideoRow row = rows.get(0);
        Path file = Paths.get(row.filePath());
        if (!Files.exists(file)) {
            throw new ResourceNotFoundException("File video đã bị xóa hoặc không tồn tại");
        }
        return new StoredVideo(new FileSystemResource(file), row.mimeType(), row.sizeBytes());
    }

    /** Tự động xóa các video quá 30 ngày (chạy mỗi 6 giờ và ngay khi có video mới). */
    @Scheduled(fixedDelay = 6 * 60 * 60 * 1000L)
    public void pruneExpiredRecordings() {
        Timestamp cutoff = Timestamp.from(Instant.now().minus(RETENTION_DAYS, ChronoUnit.DAYS));
        List<StoredIdPath> expired = jdbc.query(
                """
                SELECT id, file_path
                FROM camera_recordings
                WHERE recorded_at < ?
                """,
                (rs, rowNum) -> new StoredIdPath(rs.getString("id"), rs.getString("file_path")),
                cutoff);
        for (StoredIdPath item : expired) {
            jdbc.update("DELETE FROM camera_recordings WHERE id = ?", item.id());
            try {
                Files.deleteIfExists(Paths.get(item.filePath()));
            } catch (IOException ignored) {
                // Bỏ qua nếu file đang bị khóa tạm thời
            }
        }
    }

    private static String normalizeSerial(String serialNumber) {
        return serialNumber == null ? "" : serialNumber.trim().toUpperCase(Locale.ROOT);
    }

    private static String normalizeMime(String mimeType) {
        if (mimeType == null || mimeType.isBlank()) {
            return "video/webm";
        }
        String base = mimeType.split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (base.equals("video/mp4") || base.equals("video/webm")) {
            return base;
        }
        return "video/webm";
    }

    private record StoredVideoRow(String filePath, String mimeType, long sizeBytes) {}

    private record StoredIdPath(String id, String filePath) {}
}
