package com.carenest.backend.dto.response;

import com.carenest.backend.enums.UserRole;
import java.time.LocalDateTime;
import java.util.List;

public record RolePermissionMatrixResponse(
        UserRole role,
        String displayName,
        String portal,
        String summary,
        List<String> allowedPermissions,
        List<String> restrictedPermissions,
        boolean editable,
        LocalDateTime updatedAt,
        List<PagePermissionItemResponse> pageCatalog) {

    public RolePermissionMatrixResponse(
            UserRole role,
            String displayName,
            String portal,
            String summary,
            List<String> allowedPermissions,
            List<String> restrictedPermissions) {
        this(role, displayName, portal, summary, allowedPermissions, restrictedPermissions,
                role == UserRole.MANAGER || role == UserRole.STAFF, null, List.of());
    }
}
