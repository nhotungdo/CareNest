package com.carenest.backend.entity;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.id.uuid.UuidValueGenerator;

/**
 * Generates sequential CareNest device UUIDs (d0000000-0000-0000-0000-000000000001, ...)
 * instead of unstructured random UUIDs.
 */
public class SequentialDeviceUuidGenerator implements UuidValueGenerator {
    private static final String PREFIX = "d0000000-0000-0000-0000-";
    private static final AtomicLong HIGH_WATER_MARK = new AtomicLong(0);

    public SequentialDeviceUuidGenerator() {}

    @Override
    public UUID generateUuid(SharedSessionContractImplementor session) {
        long dbMax = queryMaxSequence(session);
        long nextSeq = HIGH_WATER_MARK.updateAndGet(current -> Math.max(current, dbMax) + 1);
        String candidate = PREFIX + String.format("%012d", nextSeq);
        while (session != null && existsInInventory(session, candidate)) {
            nextSeq = HIGH_WATER_MARK.incrementAndGet();
            candidate = PREFIX + String.format("%012d", nextSeq);
        }
        return UUID.fromString(candidate);
    }

    private boolean existsInInventory(SharedSessionContractImplementor session, String id) {
        try {
            Boolean found = session.doReturningWork(connection -> {
                try (PreparedStatement ps = connection.prepareStatement(
                        "SELECT 1 FROM device_inventory WHERE id = ?")) {
                    ps.setString(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        return rs.next();
                    }
                }
            });
            return Boolean.TRUE.equals(found);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private long queryMaxSequence(SharedSessionContractImplementor session) {
        if (session == null) {
            return 0L;
        }
        try {
            Long max = session.doReturningWork(connection -> {
                String sql = "SELECT MAX(id) FROM device_inventory WHERE id LIKE ?";
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setString(1, PREFIX + "%");
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            return parseSuffix(rs.getString(1));
                        }
                    }
                }
                return 0L;
            });
            return max == null ? 0L : max;
        } catch (RuntimeException ignored) {
            return 0L;
        }
    }

    private static long parseSuffix(String id) {
        if (id == null || !id.startsWith(PREFIX) || id.length() != 36) {
            return 0L;
        }
        try {
            return Long.parseLong(id.substring(PREFIX.length()));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }
}
