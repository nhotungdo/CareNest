package com.carenest.backend.entity;

import com.carenest.backend.enums.UserRole;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
public class BookingPaymentAttempt {
    public enum Status { PENDING, SUCCEEDED, FAILED, EXPIRED }

    @Id @GeneratedValue @UuidGenerator @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, columnDefinition = "CHAR(36)")
    private ServiceRequest request;

    @Column(nullable = false)
    private long amountVnd;

    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private Status status;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    private LocalDateTime resolvedAt;

    private String payerActorId;
    private UserRole payerRole;
    private String payerName;
    private String payerDeviceId;
}
