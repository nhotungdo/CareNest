package com.carenest.backend.controller;

import com.carenest.backend.dto.request.AdminAccountStatusRequest;
import com.carenest.backend.dto.request.AdminCreateAccountRequest;
import com.carenest.backend.dto.request.AdminUpdateAccountRequest;
import com.carenest.backend.dto.request.UpdateRolePermissionRequest;
import com.carenest.backend.dto.response.AdminAccountResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.RolePermissionMatrixResponse;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admins")
@Tag(name = "Admin")
@SecurityRequirement(name = "bearerAuth")
public class AdminController {
    private static final String UUID_REGEX = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    private final AdminService service;

    @GetMapping("/accounts")
    @Operation(summary = "List user accounts across all role tables")
    public ApiResponse<PageResponse<AdminAccountResponse>> listAccounts(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) UserRole accountType,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        UserRole effectiveRole = role != null ? role : accountType;
        return ApiResponse.ok(service.listAccounts(actor, effectiveRole, search, page, size));
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Provision a new account in the selected role table")
    public ApiResponse<AdminAccountResponse> createAccount(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody AdminCreateAccountRequest request) {
        return ApiResponse.ok(service.createAccount(actor, request));
    }

    @PutMapping("/accounts/{role}/{id}")
    @Operation(summary = "Update user account profile details")
    public ApiResponse<AdminAccountResponse> updateAccount(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable UserRole role,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody AdminUpdateAccountRequest request) {
        return ApiResponse.ok(service.updateAccount(actor, role, id, request));
    }

    @PatchMapping("/accounts/{role}/{id}/status")
    @Operation(summary = "Lock or unlock a user account")
    public ApiResponse<AdminAccountResponse> updateAccountStatus(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable UserRole role,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody AdminAccountStatusRequest request) {
        return ApiResponse.ok(service.updateAccountStatus(actor, role, id, request));
    }

    @GetMapping("/roles-permissions")
    @Operation(summary = "Read the role and permission matrix")
    public ApiResponse<List<RolePermissionMatrixResponse>> getRolesPermissions(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.getRolesPermissions(actor));
    }

    @PutMapping("/roles-permissions/{role}")
    @Operation(summary = "Update permissions and scope summary for a role (UC-43)")
    public ApiResponse<RolePermissionMatrixResponse> updateRolePermissions(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable UserRole role,
            @Valid @RequestBody UpdateRolePermissionRequest request) {
        return ApiResponse.ok(service.updateRolePermissions(actor, role, request));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read own account")
    public ApiResponse<AdminResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.get(actor, id));
    }
}
