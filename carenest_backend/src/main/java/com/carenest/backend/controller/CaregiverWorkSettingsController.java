package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverWorkSettingsService;
import com.carenest.backend.service.AutomaticAssignmentService;
import jakarta.validation.constraints.NotNull;
import com.carenest.backend.service.CaregiverWorkSettingsService.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/caregiver-work-settings/me")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class CaregiverWorkSettingsController {
    private final CaregiverWorkSettingsService settings;
    private final AutomaticAssignmentService assignment;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.carenest.backend.service.CaregiverWalletService wallet;

    public record OfferResponse(@NotNull Boolean accept) {}

    @GetMapping("/jobs")
    public ApiResponse<AutomaticAssignmentService.CaregiverJobs> assignedJobs(
            @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(assignment.jobs(actor));
    }

    @GetMapping("/jobs/offers/{id}")
    public ApiResponse<AutomaticAssignmentService.CaregiverJob> jobOffer(
            @AuthenticationPrincipal CustomUserDetails actor, @PathVariable String id) {
        return ApiResponse.ok(assignment.jobOffer(actor, id));
    }

    @PutMapping("/jobs/offers/{id}/response")
    public ApiResponse<AutomaticAssignmentService.CaregiverJob> respondToJob(
            @AuthenticationPrincipal CustomUserDetails actor, @PathVariable String id,
            @Valid @RequestBody OfferResponse input) {
        return ApiResponse.ok(assignment.respondToJob(actor, id, input.accept()));
    }

    @GetMapping("/assignment-offers")
    public ApiResponse<List<AutomaticAssignmentService.Offer>> offers(@AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(assignment.inbox(actor));
    }

    @PutMapping("/assignment-offers/{id}/response")
    public ApiResponse<AutomaticAssignmentService.Offer> respond(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody OfferResponse input) {
        return ApiResponse.ok(assignment.respond(actor, id, input.accept()));
    }

    @GetMapping("/availability")
    public ApiResponse<List<Slot>> availability(@AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(settings.availability(actor, from, to));
    }

    @PostMapping("/availability")
    public ApiResponse<Slot> create(@AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody SlotInput input) {
        return ApiResponse.ok(settings.save(actor, null, input));
    }

    @PutMapping("/availability/{id}")
    public ApiResponse<Slot> update(@AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id, @Valid @RequestBody SlotInput input) {
        return ApiResponse.ok(settings.save(actor, id, input));
    }

    @DeleteMapping("/availability/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal CustomUserDetails actor, @PathVariable String id) {
        settings.delete(actor, id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/preferred-jobs")
    public ApiResponse<Jobs> jobs(@AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(settings.jobs(actor));
    }

    @PutMapping("/preferred-jobs")
    public ApiResponse<Jobs> saveJobs(@AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody JobsInput input) {
        return ApiResponse.ok(settings.saveJobs(actor, input));
    }

    @GetMapping("/wallet")
    public ApiResponse<com.carenest.backend.service.CaregiverWalletService.CaregiverWalletResponse> wallet(
            @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(wallet.getWallet(actor));
    }

    @PostMapping("/wallet/topup")
    public ApiResponse<com.carenest.backend.service.CaregiverWalletService.CaregiverWalletResponse> topUp(
            @AuthenticationPrincipal CustomUserDetails actor,
            @RequestBody com.carenest.backend.service.CaregiverWalletService.WalletTopUpRequest input) {
        return ApiResponse.ok(wallet.topUp(actor, input));
    }

    @PostMapping("/wallet/withdraw")
    public ApiResponse<com.carenest.backend.service.CaregiverWalletService.CaregiverWalletResponse> withdraw(
            @AuthenticationPrincipal CustomUserDetails actor,
            @RequestBody com.carenest.backend.service.CaregiverWalletService.WalletWithdrawRequest input) {
        return ApiResponse.ok(wallet.withdraw(actor, input));
    }
}
