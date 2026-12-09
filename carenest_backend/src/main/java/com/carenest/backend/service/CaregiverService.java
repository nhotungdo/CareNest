package com.carenest.backend.service;

import com.carenest.backend.dto.request.CaregiverApprovalRequest;
import com.carenest.backend.dto.response.CaregiverResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.security.CustomUserDetails;

public interface CaregiverService {
    CaregiverResponse get(CustomUserDetails actor, String id);

    PageResponse<CaregiverResponse> list(
            CustomUserDetails actor, RecruitmentStatus recruitmentStatus, int page, int size);

    CaregiverResponse updateRecruitment(
            CustomUserDetails actor, String id, CaregiverApprovalRequest request);
}
