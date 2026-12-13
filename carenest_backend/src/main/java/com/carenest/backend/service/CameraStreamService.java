package com.carenest.backend.service;

import java.time.Instant;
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
    private static final int MAX_FRAME_BYTES = 350_000;

    private record SnapshotState(String imageBase64, String publisherPeerId, Instant updatedAt) {}

    public record SnapshotView(boolean active, String updatedAt, String imageBase64) {}

    public record BinaryFrame(byte[] bytes, long seq, Instant updatedAt) {}

    private final Map<String, SnapshotState> snapshots = new ConcurrentHashMap<>();
    private final Map<String, BinaryFrame> frames = new ConcurrentHashMap<>();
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

    private static String normalizeSerial(String serialNumber) {
        return serialNumber == null ? "" : serialNumber.trim().toUpperCase();
    }
}
