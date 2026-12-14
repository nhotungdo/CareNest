package com.carenest.backend.dto.response;

import com.carenest.backend.enums.UserRole;
import java.util.List;

public record MyPermissionsResponse(
        UserRole role,
        List<String> allowedPermissions,
        List<PagePermissionItemResponse> pageCatalog) {}
