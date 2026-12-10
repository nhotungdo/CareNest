package com.carenest.backend.service;

import com.carenest.backend.dto.request.AdminAccountStatusRequest;
import com.carenest.backend.dto.request.AdminCreateAccountRequest;
import com.carenest.backend.dto.request.AdminUpdateAccountRequest;
import com.carenest.backend.dto.request.UpdateRolePermissionRequest;
import com.carenest.backend.dto.response.AdminAccountResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.RolePermissionMatrixResponse;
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
}
