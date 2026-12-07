package com.carenest.backend.repository;

import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.enums.AlertStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmergencyAlertRepository extends JpaRepository<EmergencyAlert, String> {
    Page<EmergencyAlert> findByElder_IdOrderByCreatedAtDesc(String elderId, Pageable page);
    Page<EmergencyAlert> findByElder_IdAndAlertStatusOrderByCreatedAtDesc(
            String elderId, AlertStatus status, Pageable page);
}
