package com.carenest.backend.service;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public interface JobHistoryService {
    record ReviewInput(@NotNull @Min(1) @Max(5) BigDecimal stars, @Size(max = 500) String comment) {}
    record Review(int stars, String comment, LocalDateTime reviewedAt, String reviewerName) {}
    record BookingReview(Review review) {}
    record Reviews(String caregiverName, BigDecimal average, long total, PageResponse<Review> reviews) {}
    record ManagedReview(String bookingId, String serviceName, String caregiverName, String caregiverPhone,
            int stars, String comment, LocalDateTime reviewedAt,
            LocalDateTime checkedInAt, String checkInCategory, String lateCheckInReason,
            LocalDateTime checkedOutAt, String checkOutCategory, LocalDateTime handledAt) {}
    record HistoryItem(String id, String serviceName, String status, LocalDateTime startsAt,
            LocalDateTime endsAt, LocalDateTime checkedInAt, LocalDateTime checkedOutAt,
            JsonNode careReport, String careProgress, Review review, String caregiverId, String caregiverName) {}

    PageResponse<HistoryItem> history(CustomUserDetails actor, int page, int size);
    BookingReview bookingReview(CustomUserDetails actor, String bookingId);
    Review rate(CustomUserDetails actor, String bookingId, ReviewInput input);
    Reviews reviews(CustomUserDetails actor, String caregiverId, int page, int size);
    PageResponse<ManagedReview> managedReviews(CustomUserDetails actor, boolean needsReview, int page, int size);
    void handleReview(CustomUserDetails actor, String bookingId);
}
