package com.carenest.backend.repository;

import com.carenest.backend.entity.EmergencyAlert;
import com.carenest.backend.enums.AlertStatus;
import com.carenest.backend.enums.AlertTriggerSource;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmergencyAlertRepository extends JpaRepository<EmergencyAlert, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM EmergencyAlert a WHERE a.id = :id")
    Optional<EmergencyAlert> findByIdForUpdate(@Param("id") String id);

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
    Page<EmergencyAlert> findByElder_IdInOrderByLastTriggeredAtDesc(
            Collection<String> elderIds, Pageable page);
    Page<EmergencyAlert> findByElder_IdInAndAlertStatusOrderByLastTriggeredAtDesc(
            Collection<String> elderIds, AlertStatus status, Pageable page);
    Page<EmergencyAlert> findByElder_IdInAndTriggerSourceOrderByLastTriggeredAtDesc(
            Collection<String> elderIds, AlertTriggerSource source, Pageable page);
    Page<EmergencyAlert> findByElder_IdInAndAlertStatusAndTriggerSourceOrderByLastTriggeredAtDesc(
            Collection<String> elderIds, AlertStatus status, AlertTriggerSource source, Pageable page);
    List<EmergencyAlert> findByAlertStatusInOrderByLastTriggeredAtDesc(Collection<AlertStatus> statuses);
    List<EmergencyAlert> findByCreatedAtBetweenOrderByLastTriggeredAtDesc(LocalDateTime start, LocalDateTime end);

    Optional<EmergencyAlert> findFirstByElder_IdAndTriggerSourceAndAlertStatusInAndLastTriggeredAtAfterOrderByLastTriggeredAtDesc(
            String elderId,
            AlertTriggerSource triggerSource,
            Collection<AlertStatus> statuses,
            LocalDateTime since);
}
