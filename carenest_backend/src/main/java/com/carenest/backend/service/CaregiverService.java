package com.carenest.backend.service;

import com.carenest.backend.dto.response.CaregiverResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface CaregiverService {
    CaregiverResponse get(CustomUserDetails actor, String id);
}
