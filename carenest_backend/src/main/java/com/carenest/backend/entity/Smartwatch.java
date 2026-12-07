package com.carenest.backend.entity;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicInsert;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "smartwatches", uniqueConstraints = {
        @UniqueConstraint(name = "uk_smartwatches_elder", columnNames = {"elder_id"}),
        @UniqueConstraint(name = "uk_smartwatches_serial", columnNames = {"serial_number"})
})
@Getter
@Setter
@DynamicInsert
public class Smartwatch {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_smartwatches_elder"))
    private Elder elder;

    @Column(name = "serial_number", nullable = false, length = 80)
    private String serialNumber;

    @Column(name = "battery_percent", nullable = false)
    private Integer batteryPercent = 100;

    @Column(name = "is_connected", nullable = false)
    private Boolean isConnected = true;

    @Column(name = "min_heart_rate_setup", nullable = false)
    private Integer minHeartRateSetup = 50;

    @Column(name = "max_heart_rate_setup", nullable = false)
    private Integer maxHeartRateSetup = 110;

    @Column(name = "min_spo2_setup", nullable = false)
    private Integer minSpo2Setup = 94;

    @Column(name = "companion_role_title", length = 80)
    private String companionRoleTitle = "Con cháu trong nhà";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "companion_questions")
    private JsonNode companionQuestions;

    @Column(name = "last_conversation_note", columnDefinition = "TEXT")
    private String lastConversationNote;

    @Column(name = "last_sync_at")
    private LocalDateTime lastSyncAt;
}
