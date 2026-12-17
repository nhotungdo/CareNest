package com.carenest.backend.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingDeque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

@Service
public class CameraStreamService {
    private static final long SNAPSHOT_TTL_SECONDS = 120L;
    private static final int MAX_SNAPSHOT_CHARS = 350_000;
    private static final int MAX_FRAME_BYTES = 1_500_000;
    private static final Path ALERT_SNAPSHOT_DIR = Paths.get("uploads", "alert-snapshots");

    private record SnapshotState(String imageBase64, String publisherPeerId, Instant updatedAt) {}

    public record SnapshotView(boolean active, String updatedAt, String imageBase64) {}

    public record BinaryFrame(byte[] bytes, long seq, Instant updatedAt) {}

    private final Map<String, SnapshotState> snapshots = new ConcurrentHashMap<>();
    private final Map<String, BinaryFrame> frames = new ConcurrentHashMap<>();
    private final Map<String, byte[]> alertSnapshots = new ConcurrentHashMap<>();
    private final Map<String, List<BlockingDeque<byte[]>>> mjpegSubscribers = new ConcurrentHashMap<>();
    private final AtomicLong seqGen = new AtomicLong(0);

    public void saveSnapshot(String serialNumber, String publisherPeerId, String imageBase64) {
        if (imageBase64 == null || imageBase64.isBlank() || imageBase64.length() > MAX_SNAPSHOT_CHARS) {
            return;
        }
        snapshots.put(normalizeSerial(serialNumber),
                new SnapshotState(imageBase64, publisherPeerId, Instant.now()));
    }

    public SnapshotView getSnapshot(String serialNumber) {
        SnapshotState state = snapshots.get(normalizeSerial(serialNumber));
        boolean active = state != null && state.updatedAt().isAfter(Instant.now().minusSeconds(SNAPSHOT_TTL_SECONDS));
        if (!active) {
            return new SnapshotView(false, state != null ? state.updatedAt().toString() : null, null);
        }
        return new SnapshotView(true, state.updatedAt().toString(), state.imageBase64());
    }

    public long saveFrame(String serialNumber, byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_FRAME_BYTES) {
            return -1L;
        }
        String key = normalizeSerial(serialNumber);
        long seq = seqGen.incrementAndGet();
        frames.put(key, new BinaryFrame(bytes, seq, Instant.now()));
        List<BlockingDeque<byte[]>> subs = mjpegSubscribers.get(key);
        if (subs != null) {
            for (BlockingDeque<byte[]> queue : subs) {
                queue.clear();
                queue.offerLast(bytes);
            }
        }
        return seq;
    }

    public BinaryFrame getFrame(String serialNumber) {
        BinaryFrame frame = frames.get(normalizeSerial(serialNumber));
        if (frame == null || frame.updatedAt().isBefore(Instant.now().minusSeconds(SNAPSHOT_TTL_SECONDS))) {
            return null;
        }
        return frame;
    }

    public BlockingDeque<byte[]> subscribeMjpeg(String serialNumber) {
        String key = normalizeSerial(serialNumber);
        BlockingDeque<byte[]> queue = new LinkedBlockingDeque<>(1);
        mjpegSubscribers.computeIfAbsent(key, k -> new CopyOnWriteArrayList<>()).add(queue);
        BinaryFrame current = getFrame(serialNumber);
        if (current != null) {
            queue.offerLast(current.bytes());
        }
        return queue;
    }

    public void unsubscribeMjpeg(String serialNumber, BlockingDeque<byte[]> queue) {
        List<BlockingDeque<byte[]>> subs = mjpegSubscribers.get(normalizeSerial(serialNumber));
        if (subs != null) {
            subs.remove(queue);
        }
    }

    public void saveAlertSnapshot(String alertId, byte[] jpegBytes) {
        String safeId = sanitizeAlertId(alertId);
        if (safeId.isEmpty() || jpegBytes == null || jpegBytes.length == 0 || jpegBytes.length > MAX_FRAME_BYTES) {
            return;
        }
        alertSnapshots.put(safeId, jpegBytes);
        try {
            Files.createDirectories(ALERT_SNAPSHOT_DIR);
            Files.write(ALERT_SNAPSHOT_DIR.resolve(safeId + ".jpg"), jpegBytes);
        } catch (IOException ignored) {
            // Vẫn giữ ảnh trong bộ nhớ nếu ghi đĩa gặp hạn chế
        }
    }

    public byte[] getAlertSnapshot(String alertId) {
        String safeId = sanitizeAlertId(alertId);
        if (safeId.isEmpty()) {
            return null;
        }
        byte[] cached = alertSnapshots.get(safeId);
        if (cached != null && cached.length > 0) {
            return cached;
        }
        Path file = ALERT_SNAPSHOT_DIR.resolve(safeId + ".jpg");
        if (Files.isRegularFile(file)) {
            try {
                byte[] loaded = Files.readAllBytes(file);
                if (loaded.length > 0) {
                    alertSnapshots.put(safeId, loaded);
                    return loaded;
                }
            } catch (IOException ignored) {
                return null;
            }
        }
        return null;
    }

    public void captureAlertSnapshotFromCamera(String alertId, String serialNumber) {
        if (alertId == null || serialNumber == null || serialNumber.isBlank()) {
            return;
        }
        BinaryFrame live = getFrame(serialNumber);
        if (live != null && live.bytes() != null && live.bytes().length > 0) {
            saveAlertSnapshot(alertId, live.bytes());
            return;
        }
        SnapshotView snap = getSnapshot(serialNumber);
        if (snap != null && snap.active() && snap.imageBase64() != null && !snap.imageBase64().isBlank()) {
            try {
                String raw = snap.imageBase64();
                int comma = raw.indexOf(',');
                String b64 = comma >= 0 ? raw.substring(comma + 1) : raw;
                byte[] decoded = Base64.getDecoder().decode(b64.trim());
                saveAlertSnapshot(alertId, decoded);
            } catch (IllegalArgumentException ignored) {
                // Bỏ qua nếu Base64 không hợp lệ
            }
        }
    }

    private static String sanitizeAlertId(String alertId) {
        return alertId == null ? "" : alertId.replaceAll("[^a-zA-Z0-9_-]", "");
    }

    private static String normalizeSerial(String serialNumber) {
        return serialNumber == null ? "" : serialNumber.trim().toUpperCase();
    }
}
