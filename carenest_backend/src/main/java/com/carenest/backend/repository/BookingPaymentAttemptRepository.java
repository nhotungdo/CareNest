package com.carenest.backend.repository;

import com.carenest.backend.entity.BookingPaymentAttempt;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.UserRole;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class BookingPaymentAttemptRepository {
    private static final String CATEGORY = "BOOKING_PAYMENT";

    private record AttemptMeta(
            BookingPaymentAttempt.Status attemptStatus,
            LocalDateTime expiresAt,
            LocalDateTime resolvedAt,
            String payerActorId,
            UserRole payerRole,
            String payerName,
            String payerDeviceId) {}

    private final JdbcTemplate jdbc;
    private final ServiceRequestRepository requests;

    public Optional<BookingPaymentAttempt> findFirstByRequest_IdOrderByCreatedAtDescIdDesc(String requestId) {
        List<BookingPaymentAttempt> rows = query("WHERE category = ? AND package_code = ? ORDER BY created_at DESC, id DESC LIMIT 1",
                CATEGORY, requestId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    public Optional<BookingPaymentAttempt> findByIdAndRequest_Id(String id, String requestId) {
        List<BookingPaymentAttempt> rows = query("WHERE category = ? AND id = ? AND package_code = ?",
                CATEGORY, id, requestId);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    public BookingPaymentAttempt save(BookingPaymentAttempt entity) {
        if (entity.getId() == null || entity.getId().isBlank()) {
            entity.setId(UUID.randomUUID().toString());
        }
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(LocalDateTime.now());
        }
        ServiceRequest sr = entity.getRequest();
        String requestId = sr != null ? sr.getId() : null;
        String familyId = sr != null && sr.getFamilyMember() != null ? sr.getFamilyMember().getId() : null;
        String elderId = sr != null && sr.getElder() != null ? sr.getElder().getId() : null;
        String elderName = sr != null && sr.getElder() != null ? sr.getElder().getFullName() : null;
        String title = sr != null && sr.getServiceName() != null ? "Thanh toán: " + sr.getServiceName() : "Thanh toán dịch vụ";
        String txStatus = switch (entity.getStatus()) {
            case SUCCEEDED -> "COMPLETED";
            case FAILED, EXPIRED -> "CANCELLED";
            default -> "PENDING";
        };
        String metaJson = JsonPayloadCodec.toJson(
                new AttemptMeta(entity.getStatus(), entity.getExpiresAt(), entity.getResolvedAt(),
                        entity.getPayerActorId(), entity.getPayerRole(),
                        entity.getPayerName(), entity.getPayerDeviceId()));
        String code = "BK-" + entity.getId().replace("-", "").substring(0, 12).toUpperCase();

        int updated = jdbc.update("""
                UPDATE financial_transactions
                SET gross_amount_vnd = ?, net_amount_vnd = ?, status = ?, note = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, entity.getAmountVnd(), entity.getAmountVnd(), txStatus, metaJson, entity.getId());
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO financial_transactions (
                        id, transaction_code, family_member_id, elder_id, elder_name,
                        category, direction, package_code, title,
                        gross_amount_vnd, net_amount_vnd, status, payment_method, note, created_at
                    ) VALUES (?, ?, ?, ?, ?, ?, 'INFLOW', ?, ?, ?, ?, ?, 'QR_TRANSFER', ?, ?)
                    """,
                    entity.getId(), code, familyId, elderId, elderName,
                    CATEGORY, requestId, title,
                    entity.getAmountVnd(), entity.getAmountVnd(), txStatus, metaJson,
                    Timestamp.valueOf(entity.getCreatedAt()));
        }
        return entity;
    }

    private List<BookingPaymentAttempt> query(String where, Object... args) {
        return jdbc.query(
                "SELECT id, package_code, gross_amount_vnd, status, note, created_at FROM financial_transactions " + where,
                (rs, rowNum) -> {
                    BookingPaymentAttempt a = new BookingPaymentAttempt();
                    a.setId(rs.getString("id"));
                    String reqId = rs.getString("package_code");
                    if (reqId != null) {
                        requests.findById(reqId).ifPresent(a::setRequest);
                    }
                    a.setAmountVnd(rs.getLong("gross_amount_vnd"));
                    Timestamp ts = rs.getTimestamp("created_at");
                    a.setCreatedAt(ts != null ? ts.toLocalDateTime() : LocalDateTime.now());
                    String note = rs.getString("note");
                    AttemptMeta meta = null;
                    if (note != null && note.startsWith("{")) {
                        try {
                            meta = JsonPayloadCodec.fromJson(note, AttemptMeta.class);
                        } catch (Exception ignored) {
                            // fallback below
                        }
                    }
                    String txStatus = rs.getString("status");
                    if (meta != null && meta.attemptStatus() != null) {
                        a.setStatus(meta.attemptStatus());
                        a.setExpiresAt(meta.expiresAt() != null ? meta.expiresAt() : a.getCreatedAt().plusMinutes(15));
                        a.setResolvedAt(meta.resolvedAt());
                        a.setPayerActorId(meta.payerActorId());
                        a.setPayerRole(meta.payerRole());
                        a.setPayerName(meta.payerName());
                        a.setPayerDeviceId(meta.payerDeviceId());
                    } else {
                        a.setStatus("COMPLETED".equals(txStatus)
                                ? BookingPaymentAttempt.Status.SUCCEEDED
                                : "CANCELLED".equals(txStatus)
                                        ? BookingPaymentAttempt.Status.FAILED
                                        : BookingPaymentAttempt.Status.PENDING);
                        a.setExpiresAt(a.getCreatedAt().plusMinutes(15));
                    }
                    return a;
                },
                args);
    }
}
