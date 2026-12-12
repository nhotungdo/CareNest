package com.carenest.backend.repository;

import com.carenest.backend.entity.RolePermission;
import com.carenest.backend.enums.UserRole;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RolePermissionRepository extends JpaRepository<RolePermission, String> {
    Optional<RolePermission> findByRoleCode(UserRole roleCode);
}
