package com.carenest.backend.dto.response;

import com.carenest.backend.enums.UserRole;

public record PagePermissionItemResponse(
        String code,
        UserRole role,
        String pagePath,
        String pageTitle,
        String description,
        int sortOrder) {}
