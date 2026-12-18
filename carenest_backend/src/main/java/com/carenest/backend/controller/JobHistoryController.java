package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.JobHistoryService;
import com.carenest.backend.service.JobHistoryService.*;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class JobHistoryController {
    private final JobHistoryService jobs;

    @Operation(summary = "List care history", description = "Review data is available only to family members.")
    @GetMapping("/job-history")
    public ApiResponse<PageResponse<HistoryItem>> history(@AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(jobs.history(actor, page, size));
    }

    @GetMapping("/service-requests/{id}/booking/review")
    public ApiResponse<BookingReview> bookingReview(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id) {
        return ApiResponse.ok(jobs.bookingReview(actor, id));
    }

    @PostMapping("/service-requests/{id}/booking/review")
    public ApiResponse<Review> rate(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody ReviewInput input) {
        return ApiResponse.ok(jobs.rate(actor, id, input));
    }

    @Operation(summary = "List ratings for an approved caregiver", description = "Requires the FAMILY_MEMBER role.")
    @GetMapping("/caregiver-reviews/{id}")
    public ApiResponse<Reviews> reviews(@AuthenticationPrincipal CustomUserDetails actor, @PathVariable String id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(jobs.reviews(actor, id, page, size));
    }

    @GetMapping("/manager/caregiver-reviews")
    public ApiResponse<PageResponse<ManagedReview>> managedReviews(@AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(defaultValue = "false") boolean needsReview,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return ApiResponse.ok(jobs.managedReviews(actor, needsReview, page, size));
    }

    @PutMapping("/manager/caregiver-reviews/{id}/handled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void handleReview(@AuthenticationPrincipal CustomUserDetails actor, @PathVariable String id) {
        jobs.handleReview(actor, id);
    }
}
