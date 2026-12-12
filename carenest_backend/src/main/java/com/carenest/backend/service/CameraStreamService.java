package com.carenest.backend.service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

@Service
public class CameraStreamService {
    private static final long SNAPSHOT_TTL_SECONDS = 30L;
    private static final int MAX_SNAPSHOT_CHARS = 350_000;
    private static final int MAX_FRAME_BYTES = 350_000;

    private record SnapshotState(String imageBase64, String publisherPeerId, Instant updatedAt) {}

    public record SnapshotView(boolean active, String updatedAt, String imageBase64) {}

    public record BinaryFrame(byte[] bytes, long seq, Instant updatedAt) {}

    private final Map<String, SnapshotState> snapshots = new ConcurrentHashMap<>();
    private final Map<String, BinaryFrame> frames = new ConcurrentHashMap<>();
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
        long seq = seqGen.incrementAndGet();
        frames.put(normalizeSerial(serialNumber), new BinaryFrame(bytes, seq, Instant.now()));
        return seq;
    }

    public BinaryFrame getFrame(String serialNumber) {
        BinaryFrame frame = frames.get(normalizeSerial(serialNumber));
        if (frame == null || frame.updatedAt().isBefore(Instant.now().minusSeconds(SNAPSHOT_TTL_SECONDS))) {
            return null;
        }
        return frame;
    }

    private static String normalizeSerial(String serialNumber) {
        return serialNumber == null ? "" : serialNumber.trim().toUpperCase();
    }
}
