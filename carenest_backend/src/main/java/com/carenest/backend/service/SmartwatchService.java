package com.carenest.backend.service;

import com.carenest.backend.dto.response.SmartwatchResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface SmartwatchService {
    SmartwatchResponse get(CustomUserDetails actor, String id);
}
