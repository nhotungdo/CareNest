package com.carenest.backend.service;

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
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.RolePermissionMatrixResponse;
import com.carenest.backend.dto.response.SystemAuditLogResponse;
import com.carenest.backend.dto.response.SystemUpdateResponse;
import com.carenest.backend.dto.response.WebsiteSettingResponse;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;

public interface AdminService {
    AdminResponse get(CustomUserDetails actor, String id);

    PageResponse<AdminAccountResponse> listAccounts(
            CustomUserDetails actor, UserRole role, String search, int page, int size);

    AdminAccountResponse createAccount(CustomUserDetails actor, AdminCreateAccountRequest request);

    AdminAccountResponse updateAccount(
            CustomUserDetails actor, UserRole targetRole, String id, AdminUpdateAccountRequest request);

    AdminAccountResponse updateAccountStatus(
            CustomUserDetails actor, UserRole targetRole, String id, AdminAccountStatusRequest request);

    List<RolePermissionMatrixResponse> getRolesPermissions(CustomUserDetails actor);

    RolePermissionMatrixResponse updateRolePermissions(
            CustomUserDetails actor, UserRole role, UpdateRolePermissionRequest request);

    List<ApiKeyResponse> listApiKeys(CustomUserDetails actor);

    List<ApiKeyRuntimeStatusResponse> getApiKeyRuntimeStatuses(CustomUserDetails actor);

    ApiKeyResponse createApiKey(CustomUserDetails actor, ApiKeyCreateRequest request);

    ApiKeyResponse rotateApiKey(CustomUserDetails actor, String id, ApiKeyRotateRequest request);

    ApiKeyResponse testApiKey(CustomUserDetails actor, String id);

    ApiKeyRuntimeStatusResponse testRuntimeProviderKey(CustomUserDetails actor, String provider);

    ApiKeyResponse revokeApiKey(CustomUserDetails actor, String id);

    void deleteApiKey(CustomUserDetails actor, String id);

    PageResponse<SystemAuditLogResponse> listAuditLogs(
            CustomUserDetails actor, String actorRole, String search, int page, int size);

    WebsiteSettingResponse getWebsiteSettings(CustomUserDetails actor);

    WebsiteSettingResponse updateWebsiteSettings(CustomUserDetails actor, WebsiteSettingRequest request);

    List<SystemUpdateResponse> listSystemUpdates(CustomUserDetails actor);

    SystemUpdateResponse createSystemUpdate(CustomUserDetails actor, SystemUpdateCreateRequest request);

    SystemUpdateResponse deploySystemUpdate(CustomUserDetails actor, String id);

    SystemUpdateResponse rollbackSystemUpdate(CustomUserDetails actor, String id);
}
