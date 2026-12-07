package com.carenest.backend.repository;

import com.carenest.backend.entity.FamilyLink;
import com.carenest.backend.enums.FamilyLinkStatus;
import com.carenest.backend.enums.UserRole;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FamilyLinkRepository extends JpaRepository<FamilyLink, Long> {
    Page<FamilyLink> findByElderlyUser_Id(Long userId, Pageable pageable);
    Page<FamilyLink> findByElderlyUser_IdOrRelativeUser_Id(Long elderlyId, Long relativeId, Pageable pageable);
    boolean existsByElderlyUser_IdAndElderlyUser_RoleAndRelativeUser_IdAndStatus(
            Long elderlyId, UserRole elderlyRole, Long relativeId, FamilyLinkStatus status);
}
