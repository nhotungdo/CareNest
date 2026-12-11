package com.carenest.backend.repository;

import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmergencyAlertRepository extends JpaRepository<EmergencyAlert, String> {
    Page<EmergencyAlert> findByElder_IdOrderByCreatedAtDesc(String elderId, Pageable page);
    Page<EmergencyAlert> findByElder_IdAndAlertStatusOrderByCreatedAtDesc(
            String elderId, AlertStatus status, Pageable page);
    Page<EmergencyAlert> findByAssignedStaff_IdOrderByLastTriggeredAtDesc(String staffId, Pageable page);
    List<EmergencyAlert> findByAssignedStaff_Id(String staffId);
    Page<EmergencyAlert> findByAssignedStaff_IdAndAlertStatusOrderByLastTriggeredAtDesc(
            String staffId, AlertStatus status, Pageable page);
    Page<EmergencyAlert> findByElder_ManagedByManager_IdOrderByLastTriggeredAtDesc(String managerId, Pageable page);
    Page<EmergencyAlert> findByElder_ManagedByManager_IdAndAlertStatusOrderByLastTriggeredAtDesc(
            String managerId, AlertStatus status, Pageable page);
    Page<EmergencyAlert> findByAlertStatusOrderByLastTriggeredAtDesc(AlertStatus status, Pageable page);
    Page<EmergencyAlert> findByTriggerSourceOrderByLastTriggeredAtDesc(AlertTriggerSource source, Pageable page);
    Page<EmergencyAlert> findByAlertStatusAndTriggerSourceOrderByLastTriggeredAtDesc(
            AlertStatus status, AlertTriggerSource source, Pageable page);
    Page<EmergencyAlert> findAllByOrderByLastTriggeredAtDesc(Pageable page);
    List<EmergencyAlert> findByAlertStatusInOrderByLastTriggeredAtDesc(Collection<AlertStatus> statuses);
    List<EmergencyAlert> findByCreatedAtBetweenOrderByLastTriggeredAtDesc(LocalDateTime start, LocalDateTime end);

    Optional<EmergencyAlert> findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
            String elderId,
            AlertTriggerSource triggerSource,
            Collection<AlertStatus> statuses,
            LocalDateTime since);
}
