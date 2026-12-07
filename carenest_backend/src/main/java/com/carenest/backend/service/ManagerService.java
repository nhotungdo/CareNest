package com.carenest.backend.service;

import com.carenest.backend.dto.response.ManagerResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ManagerService {
    ManagerResponse get(CustomUserDetails actor, String id);
}
