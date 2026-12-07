package com.carenest.backend.service;

import com.carenest.backend.dto.request.CreateFamilyLinkRequest;
import com.carenest.backend.dto.response.FamilyLinkResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface FamilyLinkService {
    PageResponse<FamilyLinkResponse> list(CustomUserDetails actor, int page, int size);

    FamilyLinkResponse create(CustomUserDetails actor, CreateFamilyLinkRequest request);

    void revoke(CustomUserDetails actor, Long id);
}
