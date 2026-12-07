package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.ServerMaintenanceResponse;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.ServerMaintenanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ServerMaintenanceServiceImpl implements ServerMaintenanceService {
    @Override
    public ServerMaintenanceResponse get(CustomUserDetails actor, String id) {
        throw new NotImplementedException();
    }
}
