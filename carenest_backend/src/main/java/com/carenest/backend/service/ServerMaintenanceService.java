package com.carenest.backend.service;

import com.carenest.backend.dto.request.CreateServerMaintenanceRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServerMaintenanceResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface ServerMaintenanceService {
    ServerMaintenanceResponse get(CustomUserDetails actor, String id);

    PageResponse<ServerMaintenanceResponse> list(CustomUserDetails actor, int page, int size);

    ServerMaintenanceResponse create(CustomUserDetails actor, CreateServerMaintenanceRequest request);
}
