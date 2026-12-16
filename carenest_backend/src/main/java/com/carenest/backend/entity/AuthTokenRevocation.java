package com.carenest.backend.entity;

import com.carenest.backend.enums.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "auth_token_revocations")
@IdClass(AuthTokenRevocationId.class)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AuthTokenRevocation {
    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "account_id", nullable = false, length = 36)
    private String accountId;

    @Id
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "account_role", nullable = false, length = 20)
    private UserRole accountRole;

    @Column(name = "revoked_before", nullable = false)
    private LocalDateTime revokedBefore;
}
