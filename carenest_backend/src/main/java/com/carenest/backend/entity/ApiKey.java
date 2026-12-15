package com.carenest.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "api_keys", indexes = {
        @Index(name = "idx_api_keys_status", columnList = "status"),
        @Index(name = "idx_api_keys_provider_status", columnList = "provider, status")
})
@Getter
@Setter
public class ApiKey {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "provider", nullable = false, length = 40)
    private String provider = "CUSTOM";

    @Column(name = "key_prefix", nullable = false, length = 24)
    private String keyPrefix;

    @Column(name = "key_mask", nullable = false, length = 40)
    private String keyMask;

    @Column(name = "key_hash", nullable = false, length = 128)
    private String keyHash;

    @Column(name = "secret_ciphertext", columnDefinition = "TEXT")
    private String secretCiphertext;

    @Column(name = "scope", nullable = false, length = 60)
    private String scope = "ALL";

    @Column(name = "status", nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "last_test_status", length = 30)
    private String lastTestStatus;

    @Column(name = "last_test_message", length = 255)
    private String lastTestMessage;

    @Column(name = "last_tested_at")
    private LocalDateTime lastTestedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_admin_id", columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_api_keys_admin"))
    private Admin createdByAdmin;

    @Column(name = "last_used_at")
    private LocalDateTime lastUsedAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;
}
