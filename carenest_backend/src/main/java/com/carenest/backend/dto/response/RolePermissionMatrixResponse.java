package com.carenest.backend.dto.response;

import com.carenest.backend.enums.UserRole;
import java.util.List;

public record RolePermissionMatrixResponse(
        UserRole role,
        String displayName,
        String portal,
        String summary,
        List<String> allowedPermissions,
        List<String> restrictedPermissions) {}
