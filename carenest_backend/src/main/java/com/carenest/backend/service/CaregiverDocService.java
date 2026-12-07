package com.carenest.backend.service;

import com.carenest.backend.dto.response.CaregiverDocResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface CaregiverDocService {
    CaregiverDocResponse get(CustomUserDetails actor, String id);
}
