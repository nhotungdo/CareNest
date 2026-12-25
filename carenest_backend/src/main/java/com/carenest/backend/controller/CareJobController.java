package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CareJobService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/caregiver-work-settings/me/jobs/{id}/care")
@RequiredArgsConstructor
public class CareJobController {
    private final CareJobService jobs;

    @GetMapping
    public ApiResponse<CareJobService.Job> read(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id) {
        return ApiResponse.ok(jobs.read(actor, id));
    }

    @PutMapping("/check-in")
    @Operation(summary = "Check in to an assigned care job",
            description = "First check-in requires a fresh device location within 100 m of the confirmed booking point. "
                    + "Location verification failures return HTTP 409.")
    public ApiResponse<CareJobService.Job> checkIn(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody CareJobService.CheckIn input) {
        return ApiResponse.ok(jobs.checkIn(actor, id, input));
    }

    @PutMapping("/progress")
    public ApiResponse<CareJobService.Job> progress(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody CareJobService.Progress input) {
        return ApiResponse.ok(jobs.progress(actor, id, input));
    }

    @PutMapping("/check-out")
    public ApiResponse<CareJobService.Job> checkOut(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody CareJobService.Checkout input) {
        return ApiResponse.ok(jobs.checkout(actor, id, input));
    }

    @PutMapping("/confirm-payment")
    @Operation(summary = "Confirm full direct payment received for a pay-later job and deduct commission from caregiver wallet")
    public ApiResponse<CareJobService.Job> confirmPayment(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id) {
        return ApiResponse.ok(jobs.confirmPayment(actor, id));
    }
}
