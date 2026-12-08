package com.carenest.backend.controller;

import com.carenest.backend.dto.request.UpdateAccountStatusRequest;
import com.carenest.backend.dto.response.AccountSummaryResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admins")
@Tag(name = "Admin")
@SecurityRequirement(name = "bearerAuth")
public class AdminController {
    private final AdminService service;

    @GetMapping("/accounts")
    @Operation(summary = "List user accounts across roles")
    public ApiResponse<PageResponse<AccountSummaryResponse>> listAccounts(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) UserRole accountType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ApiResponse.ok(service.listAccounts(actor, accountType, page, size));
    }

    @PatchMapping("/accounts/{accountType}/{id}/status")
    @Operation(summary = "Lock or unlock a non-admin account")
    public ApiResponse<AccountSummaryResponse> updateAccountStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable UserRole accountType,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id,
            @Valid @RequestBody UpdateAccountStatusRequest request) {
        return ApiResponse.ok(service.updateAccountStatus(actor, accountType, id, request.status()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read own account")
    public ApiResponse<AdminResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") String id) {
        return ApiResponse.ok(service.get(actor, id));
    }
}
