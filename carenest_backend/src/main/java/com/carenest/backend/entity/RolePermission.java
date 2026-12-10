package com.carenest.backend.entity;

import com.carenest.backend.enums.UserRole;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "role_permissions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_role_permissions_code", columnNames = {"role_code"})
})
@Getter
@Setter
public class RolePermission {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role_code", nullable = false, length = 30)
    private UserRole roleCode;

    @Column(name = "display_name", nullable = false, length = 120)
    private String displayName;

    @Column(name = "portal", nullable = false, length = 40)
    private String portal;

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "allowed_permissions", nullable = false)
    private JsonNode allowedPermissions;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "restricted_permissions", nullable = false)
    private JsonNode restrictedPermissions;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_admin_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_role_permissions_admin"))
    private Admin updatedByAdmin;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
}
