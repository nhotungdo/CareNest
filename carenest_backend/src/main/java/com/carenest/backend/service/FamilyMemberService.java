package com.carenest.backend.service;

import com.carenest.backend.dto.response.FamilyMemberResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface FamilyMemberService {
    FamilyMemberResponse get(CustomUserDetails actor, String id);
}
