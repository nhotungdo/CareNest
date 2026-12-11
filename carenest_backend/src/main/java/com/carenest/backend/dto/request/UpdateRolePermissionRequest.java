package com.carenest.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record UpdateRolePermissionRequest(
        @NotBlank @Size(max = 120) String displayName,
        @Size(max = 40) String portal,
        @NotBlank @Size(max = 1000) String summary,
        @NotNull @Size(min = 1, max = 30) List<@NotBlank @Size(max = 255) String> allowedPermissions,
        @NotNull @Size(max = 30) List<@NotBlank @Size(max = 255) String> restrictedPermissions) {}
