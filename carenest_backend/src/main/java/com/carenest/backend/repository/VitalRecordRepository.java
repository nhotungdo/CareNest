package com.carenest.backend.repository;

import com.carenest.backend.entity.VitalRecord;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VitalRecordRepository extends JpaRepository<VitalRecord, String> {
    Page<VitalRecord> findByElder_IdAndSmartwatch_Elder_IdOrderByMeasuredAtDesc(
            String elderId, String smartwatchElderId, Pageable page);
    Page<VitalRecord> findByElder_IdOrderByMeasuredAtDesc(String id, Pageable page);
    Page<VitalRecord> findByElder_IdAndMeasuredAtBetweenOrderByMeasuredAtDesc(
            String id, LocalDateTime from, LocalDateTime to, Pageable page);
    List<VitalRecord> findByElder_IdAndMeasuredAtBetweenOrderByMeasuredAtAsc(
            String id, LocalDateTime from, LocalDateTime to);
    java.util.Optional<VitalRecord> findFirstByElder_IdOrderByMeasuredAtDesc(String elderId);
}
