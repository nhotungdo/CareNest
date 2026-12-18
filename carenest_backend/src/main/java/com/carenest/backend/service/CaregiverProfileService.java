package com.carenest.backend.service;

import com.carenest.backend.dto.request.CaregiverProfileRequest;
import com.carenest.backend.dto.request.CaregiverWorkAreaRequest;
import com.carenest.backend.dto.request.CaregiverReviewRequest;
import com.carenest.backend.dto.response.CaregiverProfileResponse;
import com.carenest.backend.enums.CaregiverDocType;
import com.carenest.backend.security.CustomUserDetails;
import org.springframework.web.multipart.MultipartFile;

public interface CaregiverProfileService {
    CaregiverProfileResponse review(CustomUserDetails actor, String id, CaregiverReviewRequest request);
    org.springframework.data.domain.Page<CaregiverProfileResponse> pending(
            CustomUserDetails actor, org.springframework.data.domain.Pageable page);
    CaregiverProfileResponse read(CustomUserDetails actor, String id);
    CaregiverProfileResponse save(CustomUserDetails actor, CaregiverProfileRequest request);
    CaregiverProfileResponse updateWorkArea(CustomUserDetails actor, CaregiverWorkAreaRequest request);
    CaregiverProfileResponse upload(CustomUserDetails actor, CaregiverDocType type, MultipartFile file);
    CaregiverProfileResponse submit(CustomUserDetails actor, CaregiverProfileRequest request);
    byte[] download(CustomUserDetails actor, String id, CaregiverDocType type);
}
