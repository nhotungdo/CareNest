package com.carenest.backend.service;

import com.carenest.backend.dto.response.ServerMaintenanceResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ServerMaintenanceService {
    ServerMaintenanceResponse get(CustomUserDetails actor, String id);
}
