package com.carenest.backend.repository;

import com.carenest.backend.entity.SystemAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SystemAuditLogRepository extends JpaRepository<SystemAuditLog, String> {
    Page<SystemAuditLog> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<SystemAuditLog> findByActorRoleOrderByCreatedAtDesc(String actorRole, Pageable pageable);
}
