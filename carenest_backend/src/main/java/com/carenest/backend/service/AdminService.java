package com.carenest.backend.service;

import com.carenest.backend.dto.response.AccountSummaryResponse;
import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.security.CustomUserDetails;

public interface AdminService {
    AdminResponse get(CustomUserDetails actor, String id);

    PageResponse<AccountSummaryResponse> listAccounts(
            CustomUserDetails actor, UserRole accountType, int page, int size);

    AccountSummaryResponse updateAccountStatus(
            CustomUserDetails actor, UserRole accountType, String id, AccountStatus status);
}
