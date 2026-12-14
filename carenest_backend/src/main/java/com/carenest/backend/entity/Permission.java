package com.carenest.backend.entity;

import com.carenest.backend.enums.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "permissions", uniqueConstraints = {
        @UniqueConstraint(name = "uk_permissions_role_path", columnNames = {"role_code", "page_path"})
})
@Getter
@Setter
public class Permission {
    @Id
    @Column(name = "code", nullable = false, length = 60)
    private String code;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role_code", nullable = false, length = 30)
    private UserRole roleCode;

    @Column(name = "page_path", nullable = false, length = 120)
    private String pagePath;

    @Column(name = "page_title", nullable = false, length = 120)
    private String pageTitle;

    @Column(name = "description", nullable = false, length = 255)
    private String description;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;
}
