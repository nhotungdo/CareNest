package com.carenest.backend.repository;

import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.enums.AlertStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmergencyAlertRepository extends JpaRepository<EmergencyAlert, Long> {
    Page<EmergencyAlert> findByUser_Id(Long userId, Pageable pageable);
    Page<EmergencyAlert> findByUser_IdAndStatus(Long userId, AlertStatus status, Pageable pageable);
}
