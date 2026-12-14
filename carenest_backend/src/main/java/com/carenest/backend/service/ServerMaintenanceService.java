package com.carenest.backend.service;

import com.carenest.backend.dto.request.CreateServerMaintenanceRequest;
import com.carenest.backend.dto.request.DatabaseBackupCreateRequest;
import com.carenest.backend.dto.response.DatabaseBackupResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.ServerHealthResponse;
import com.carenest.backend.dto.response.ServerMaintenanceResponse;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;

public interface ServerMaintenanceService {
    ServerMaintenanceResponse get(CustomUserDetails actor, String id);

    PageResponse<ServerMaintenanceResponse> list(CustomUserDetails actor, int page, int size);

    ServerMaintenanceResponse create(CustomUserDetails actor, CreateServerMaintenanceRequest request);

    ServerHealthResponse health(CustomUserDetails actor);

    List<DatabaseBackupResponse> listBackups(CustomUserDetails actor);

    DatabaseBackupResponse createBackup(CustomUserDetails actor, DatabaseBackupCreateRequest request);

    DatabaseBackupResponse restoreBackup(CustomUserDetails actor, String id);
}
