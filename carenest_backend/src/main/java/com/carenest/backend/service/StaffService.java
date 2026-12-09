package com.carenest.backend.service;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface StaffService {
    StaffResponse get(CustomUserDetails actor, String id);

    PageResponse<StaffResponse> list(CustomUserDetails actor, int page, int size);
}
