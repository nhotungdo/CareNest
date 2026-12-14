package com.carenest.backend.service;

import com.carenest.backend.dto.request.ElderGuardianLinkRequest;
import com.carenest.backend.dto.request.ElderManagementRequest;
import com.carenest.backend.dto.request.ElderUpsertRequest;
import com.carenest.backend.dto.response.ElderResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ElderService {
    PageResponse<ElderResponse> list(CustomUserDetails actor, int page, int size);

    ElderResponse get(CustomUserDetails actor, String id);

    ElderResponse create(CustomUserDetails actor, ElderUpsertRequest request);

    ElderResponse updateByFamily(CustomUserDetails actor, String id, ElderUpsertRequest request);

    ElderResponse updateManagement(CustomUserDetails actor, String id, ElderManagementRequest request);

    ElderResponse addGuardian(CustomUserDetails actor, String elderId, ElderGuardianLinkRequest request);

    ElderResponse removeGuardian(CustomUserDetails actor, String elderId, String guardianId);
}
