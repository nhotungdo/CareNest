package com.carenest.backend.repository;

import com.carenest.backend.entity.HealthRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HealthRecordRepository extends JpaRepository<HealthRecord, Long> {
    Page<HealthRecord> findByUser_IdOrderByRecordedAtDescIdDesc(Long userId, Pageable pageable);
}
