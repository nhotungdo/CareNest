package com.carenest.backend.repository;

import com.carenest.backend.entity.Permission;
import com.carenest.backend.enums.UserRole;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionRepository extends JpaRepository<Permission, String> {
    List<Permission> findByRoleCodeOrderBySortOrderAsc(UserRole roleCode);
    List<Permission> findAllByOrderByRoleCodeAscSortOrderAsc();
}
