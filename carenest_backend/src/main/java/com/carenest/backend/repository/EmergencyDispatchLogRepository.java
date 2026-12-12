package com.carenest.backend.repository;

import com.carenest.backend.entity.EmergencyDispatchLog;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmergencyDispatchLogRepository extends JpaRepository<EmergencyDispatchLog, String> {
    List<EmergencyDispatchLog> findByAlert_IdOrderByDispatchedAtDesc(String alertId);
    List<EmergencyDispatchLog> findByDispatchedAtBetweenOrderByDispatchedAtDesc(LocalDateTime start, LocalDateTime end);
    boolean existsByStaff_Id(String staffId);
}
