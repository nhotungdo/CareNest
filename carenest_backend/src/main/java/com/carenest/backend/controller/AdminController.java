package com.carenest.backend.controller;

import com.carenest.backend.dto.request.AdminAccountStatusRequest;
import com.carenest.backend.dto.request.AdminCreateAccountRequest;
import com.carenest.backend.dto.request.AdminUpdateAccountRequest;
import com.carenest.backend.dto.request.ApiKeyCreateRequest;
import com.carenest.backend.dto.request.ApiKeyRotateRequest;
import com.carenest.backend.dto.request.SystemUpdateCreateRequest;
import com.carenest.backend.dto.request.UpdateRolePermissionRequest;
import com.carenest.backend.dto.request.WebsiteSettingRequest;
import com.carenest.backend.dto.response.AdminAccountResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.ApiKeyResponse;
import com.carenest.backend.dto.response.ApiKeyRuntimeStatusResponse;
import com.carenest.backend.dto.response.ApiResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.RolePermissionMatrixResponse;
import com.carenest.backend.dto.response.SystemAuditLogResponse;
import com.carenest.backend.dto.response.SystemUpdateResponse;
import com.carenest.backend.dto.response.WebsiteSettingResponse;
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
import org.springframework.web.bind.annotation.DeleteMapping;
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
    @Operation(summary = "Update permissions and scope summary for a role")
    public ApiResponse<RolePermissionMatrixResponse> updateRolePermissions(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable UserRole role,
            @Valid @RequestBody UpdateRolePermissionRequest request) {
        return ApiResponse.ok(service.updateRolePermissions(actor, role, request));
    }

    @GetMapping("/api-keys")
    @Operation(summary = "List outbound API keys managed by Admin")
    public ApiResponse<List<ApiKeyResponse>> listApiKeys(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listApiKeys(actor));
    }

    @GetMapping("/api-keys/runtime-status")
    @Operation(summary = "Inspect effective runtime status of GEMINI_API_KEY and GOOGLE_CLOUD_API_KEY")
    public ApiResponse<List<ApiKeyRuntimeStatusResponse>> getApiKeyRuntimeStatuses(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.getApiKeyRuntimeStatuses(actor));
    }

    @PostMapping("/api-keys")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create or configure an API key (UC45)")
    public ApiResponse<ApiKeyResponse> createApiKey(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody ApiKeyCreateRequest request) {
        return ApiResponse.ok(service.createApiKey(actor, request));
    }

    @PostMapping("/api-keys/{id}/rotate")
    @Operation(summary = "Rotate / replace an existing API key without downtime")
    public ApiResponse<ApiKeyResponse> rotateApiKey(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id,
            @Valid @RequestBody ApiKeyRotateRequest request) {
        return ApiResponse.ok(service.rotateApiKey(actor, id, request));
    }

    @PostMapping("/api-keys/{id}/test")
    @Operation(summary = "Test connectivity to Gemini / Google Cloud with a managed API key")
    public ApiResponse<ApiKeyResponse> testApiKey(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.testApiKey(actor, id));
    }

    @PostMapping("/api-keys/runtime-test")
    @Operation(summary = "Test connectivity using currently active key (DB or .env fallback) for a provider")
    public ApiResponse<ApiKeyRuntimeStatusResponse> testRuntimeProviderKey(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam String provider) {
        return ApiResponse.ok(service.testRuntimeProviderKey(actor, provider));
    }

    @PatchMapping("/api-keys/{id}/revoke")
    @Operation(summary = "Revoke an active API key")
    public ApiResponse<ApiKeyResponse> revokeApiKey(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.revokeApiKey(actor, id));
    }

    @DeleteMapping("/api-keys/{id}")
    @Operation(summary = "Delete an API key")
    public ApiResponse<Void> deleteApiKey(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        service.deleteApiKey(actor, id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "List system audit logs across all operations")
    public ApiResponse<PageResponse<SystemAuditLogResponse>> listAuditLogs(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @RequestParam(required = false) String actorRole,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        return ApiResponse.ok(service.listAuditLogs(actor, actorRole, search, page, size));
    }

    @GetMapping("/website-settings")
    @Operation(summary = "Read persisted Website platform settings")
    public ApiResponse<WebsiteSettingResponse> getWebsiteSettings(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.getWebsiteSettings(actor));
    }

    @PutMapping("/website-settings")
    @Operation(summary = "Update Website platform settings in MySQL")
    public ApiResponse<WebsiteSettingResponse> updateWebsiteSettings(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody WebsiteSettingRequest request) {
        return ApiResponse.ok(service.updateWebsiteSettings(actor, request));
    }

    @GetMapping("/system-updates")
    @Operation(summary = "List system update releases & deployments")
    public ApiResponse<List<SystemUpdateResponse>> listSystemUpdates(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor) {
        return ApiResponse.ok(service.listSystemUpdates(actor));
    }

    @PostMapping("/system-updates")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new system update package")
    public ApiResponse<SystemUpdateResponse> createSystemUpdate(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @Valid @RequestBody SystemUpdateCreateRequest request) {
        return ApiResponse.ok(service.createSystemUpdate(actor, request));
    }

    @PostMapping("/system-updates/{id}/deploy")
    @Operation(summary = "Deploy a system update package")
    public ApiResponse<SystemUpdateResponse> deploySystemUpdate(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.deploySystemUpdate(actor, id));
    }

    @PostMapping("/system-updates/{id}/rollback")
    @Operation(summary = "Rollback a deployed system update package")
    public ApiResponse<SystemUpdateResponse> rollbackSystemUpdate(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.rollbackSystemUpdate(actor, id));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Read own account")
    public ApiResponse<AdminResponse> get(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails actor,
            @PathVariable @Pattern(regexp = UUID_REGEX) String id) {
        return ApiResponse.ok(service.get(actor, id));
    }
}
