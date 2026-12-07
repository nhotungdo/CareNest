package com.carenest.backend.repository;

import com.carenest.backend.entity.CaregiverProfile;
import com.carenest.backend.enums.UserRole;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CaregiverProfileRepository extends JpaRepository<CaregiverProfile, Long> {
    Optional<CaregiverProfile> findByUser_Id(Long userId);
    Page<CaregiverProfile> findByIsAvailableTrueAndUser_IsActiveTrueAndUser_Role(UserRole role, Pageable pageable);
}
