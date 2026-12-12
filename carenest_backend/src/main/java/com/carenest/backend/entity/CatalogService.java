package com.carenest.backend.entity;

import com.carenest.backend.enums.CaregiverDesiredJob;
import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "service_catalog")
@Getter
@Setter
public class CatalogService {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 36)
    private String id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "service_group", nullable = false, length = 30)
    private CaregiverSpecialtyGroup serviceGroup;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "price_vnd", nullable = false)
    private long priceVnd;

    @Column(name = "required_skill", nullable = false, length = 120)
    private String requiredSkill;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "preferred_job", length = 30)
    private CaregiverDesiredJob preferredJob;

    @Column(nullable = false)
    private boolean active;
}
