package com.carenest.backend.service;

import com.carenest.backend.dto.response.AdminResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface AdminService {
    AdminResponse get(CustomUserDetails actor, String id);
}
