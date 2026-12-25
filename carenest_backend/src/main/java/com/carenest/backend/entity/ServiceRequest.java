package com.carenest.backend.entity;

import com.carenest.backend.enums.BookingPaymentMethod;
import com.carenest.backend.enums.ServiceRequestStatus;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "service_requests", indexes = {
        @Index(name = "idx_service_requests_status", columnList = "status")
})
@Getter
@Setter
public class ServiceRequest {
    @Id
    @GeneratedValue
    @UuidGenerator
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "elder_id", nullable = false, columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_elder"))
    private Elder elder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "smartwatch_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_watch"))
    private Smartwatch smartwatch;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "family_member_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_family"))
    private FamilyMember familyMember;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_manager"))
    private Manager manager;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "caregiver_id", columnDefinition = "CHAR(36)", foreignKey = @ForeignKey(name = "fk_service_requests_caregiver"))
    private Caregiver caregiver;

    @Column(name = "service_name", nullable = false, length = 120)
    private String serviceName;

    @Column(name = "elder_voice_transcript", columnDefinition = "TEXT")
    private String elderVoiceTranscript;

    @Column(name = "requested_time", nullable = false)
    private LocalDateTime requestedTime;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "catalog_service_id", columnDefinition = "CHAR(36)",
            foreignKey = @ForeignKey(name = "fk_service_request_catalog"))
    private CatalogService catalogService;

    @Column(name = "scheduled_end")
    private LocalDateTime scheduledEnd;

    @Column(name = "booked_price_vnd")
    private Long bookedPriceVnd;

    @Column(name = "platform_fee_vnd")
    private Long platformFeeVnd;

    @Column(name = "caregiver_payout_vnd")
    private Long caregiverPayoutVnd;

    @Column(name = "payout_settled_at")
    private LocalDateTime payoutSettledAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "payment_method", nullable = false, length = 20)
    private BookingPaymentMethod paymentMethod = BookingPaymentMethod.PAY_NOW;

    public enum MatchingState { NOT_STARTED, INVITING, RETRY_WAIT, NEEDS_MANAGER, CONFIRMED, MATCHING_FAILED }

    @Column(name = "service_address", columnDefinition = "TEXT")
    private String serviceAddress;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "matching_state", nullable = false, length = 24)
    private MatchingState matchingState = MatchingState.NOT_STARTED;

    @Column(name = "matching_round", nullable = false)
    private int matchingRound;

    @Column(name = "matching_failures", nullable = false)
    private int matchingFailures;

    @Column(name = "matching_reason", length = 100)
    private String matchingReason;

    private LocalDateTime bookingConfirmedAt;
    private int matchingStage;
    private LocalDateTime matchingNextAt;
    private LocalDateTime matchingWarningDueAt;
    private LocalDateTime matchingWarnedAt;
    private LocalDateTime matchingFailedAt;

    @Version
    @Column(name = "draft_version", nullable = false)
    private long draftVersion;

    @Column(name = "family_decided_at")
    private LocalDateTime familyDecidedAt;

    @Column(name = "family_rejection_reason", length = 500)
    private String familyRejectionReason;

    @Column(name = "watch_rejection_seen_at")
    private LocalDateTime watchRejectionSeenAt;

    @Column(name = "checked_in_at")
    private LocalDateTime checkedInAt;

    @Column(name = "check_in_category", length = 12)
    private String checkInCategory;

    @Column(name = "late_check_in_reason", length = 500)
    private String lateCheckInReason;

    @Column(name = "care_progress", length = 1000)
    private String careProgress;

    @Column(name = "checked_out_at")
    private LocalDateTime checkedOutAt;

    @Column(name = "check_out_category", length = 12)
    private String checkOutCategory;

    @Column(name = "early_check_out_reason", columnDefinition = "TEXT")
    private String earlyCheckOutReason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "care_report")
    private com.fasterxml.jackson.databind.JsonNode careReport;

    @Column(name = "assigned_at")
    private LocalDateTime assignedAt;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private ServiceRequestStatus status = ServiceRequestStatus.DRAFT_WAITING_FAMILY;

    @Column(name = "review_json", columnDefinition = "JSON")
    private String reviewJson;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public String familyCareProgress() {
        return status == ServiceRequestStatus.IN_PROGRESS || status == ServiceRequestStatus.COMPLETED
                ? careProgress : null;
    }

    public boolean isReviewable() {
        return status == ServiceRequestStatus.COMPLETED && caregiver != null
                && checkedOutAt != null && careReport != null && careReport.isObject();
    }

    public boolean isDirectPayment() {
        return paymentMethod == BookingPaymentMethod.PAY_LATER;
    }

    public boolean isPaymentReady() {
        return paidAt != null || paymentMethod == BookingPaymentMethod.PAY_LATER;
    }

    public String careStatusAt(LocalDateTime time) {
        if (status == ServiceRequestStatus.ASSIGNED && checkedInAt == null
                && scheduledEnd != null && !scheduledEnd.isAfter(time)) {
            return ServiceRequestStatus.NOT_PERFORMED.name();
        }
        if (status == ServiceRequestStatus.FAMILY_APPROVED && isPaymentReady() && caregiver == null
                && !requestedTime.isAfter(time)) {
            return "MATCHING_FAILED";
        }
        return status.name();
    }
}
