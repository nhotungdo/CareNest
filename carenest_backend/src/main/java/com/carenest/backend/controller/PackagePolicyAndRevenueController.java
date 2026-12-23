package com.carenest.backend.controller;

import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.PackagePolicyAndRevenueService;
import com.carenest.backend.service.PackagePolicyAndRevenueService.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1")
@Tag(name = "Package Policy & Revenue")
@SecurityRequirement(name = "bearerAuth")
public class PackagePolicyAndRevenueController {
    private final PackagePolicyAndRevenueService service;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.carenest.backend.service.CaregiverWalletService walletService;

    @GetMapping("/device-packages/policy")
    @Operation(summary = "Get service package policy config and depreciation schedule")
    public ApiResponse<PolicyResponse> getPolicy() {
        return ApiResponse.ok(service.getPolicy());
    }

    @PutMapping("/device-packages/policy")
    @Operation(summary = "Update service package policy and depreciation parameters (ADMIN)")
    public ApiResponse<PolicyResponse> updatePolicy(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestBody PolicyConfig config) {
        return ApiResponse.ok(service.updatePolicy(actor, config));
    }

    @PostMapping("/device-packages/depreciation-preview")
    @Operation(summary = "Calculate device depreciation, damage deduction, and net refund")
    public ApiResponse<DepreciationPreviewResponse> previewDepreciation(
            @RequestBody DepreciationPreviewRequest request) {
        return ApiResponse.ok(service.previewDepreciation(request));
    }

    @GetMapping("/transactions/my")
    @Operation(summary = "List transaction history for Family Member or Elder")
    public ApiResponse<List<FinancialTransactionView>> getMyTransactions(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.getMyTransactions(actor));
    }

    @GetMapping("/manager/revenue")
    @Operation(summary = "Get revenue summary and all transactions (MANAGER or ADMIN)")
    public ApiResponse<RevenueSummaryResponse> getManagerRevenue(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.getManagerRevenue(actor));
    }

    @PostMapping("/manager/revenue/transactions")
    @Operation(summary = "Create a manual or return-refund transaction (MANAGER or ADMIN)")
    public ApiResponse<FinancialTransactionView> createManagerTransaction(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestBody CreateTransactionRequest request) {
        return ApiResponse.ok(service.createManagerTransaction(actor, request));
    }

    @PatchMapping("/manager/revenue/transactions/{id}/status")
    @Operation(summary = "Update transaction status (MANAGER or ADMIN)")
    public ApiResponse<FinancialTransactionView> updateTransactionStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable String id,
            @RequestBody UpdateTransactionStatusRequest request) {
        return ApiResponse.ok(service.updateTransactionStatus(actor, id, request));
    }

    @GetMapping("/manager/revenue/caregiver-policy")
    @Operation(summary = "Get Caregiver commission % and minimum wallet deposit policy (MANAGER or ADMIN)")
    public ApiResponse<com.carenest.backend.service.CaregiverWalletService.CaregiverPolicyConfig> getCaregiverPolicy(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        if (actor == null || (actor.role() != com.carenest.backend.enums.UserRole.MANAGER
                && actor.role() != com.carenest.backend.enums.UserRole.ADMIN)) {
            throw new com.carenest.backend.exception.ForbiddenException();
        }
        return ApiResponse.ok(walletService.getPolicy());
    }

    @PutMapping("/manager/revenue/caregiver-policy")
    @Operation(summary = "Update Caregiver commission % and minimum wallet deposit policy (MANAGER or ADMIN)")
    public ApiResponse<com.carenest.backend.service.CaregiverWalletService.CaregiverPolicyConfig> updateCaregiverPolicy(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestBody com.carenest.backend.service.CaregiverWalletService.CaregiverPolicyUpdateRequest request) {
        return ApiResponse.ok(walletService.updatePolicy(actor, request));
    }

    @GetMapping("/manager/revenue/caregivers")
    @Operation(summary = "List revenue & wallet settlement breakdown per Caregiver (MANAGER or ADMIN)")
    public ApiResponse<List<com.carenest.backend.service.CaregiverWalletService.CaregiverRevenueItem>> listCaregiverRevenue(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(walletService.listCaregiverRevenue(actor));
    }
}
